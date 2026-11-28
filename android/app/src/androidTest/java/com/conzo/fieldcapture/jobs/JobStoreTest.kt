package com.conzo.fieldcapture.jobs

import android.database.sqlite.SQLiteException
import android.graphics.Bitmap
import android.graphics.Color
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.conzo.fieldcapture.wearable.CameraFrame
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class JobStoreTest {
    @Test
    fun outboxRecoversExpiredLeaseAndAcknowledgementSurvivesReopen() = runBlocking {
        val job = store.create("Outbox lease fixture")
        val note = Observation.Note("Cabinet soft.", originalTranscript = "note cabinet soft")
        val saved = store.saveNote(job.id, note)
        val pending = store.list().single()
        assertEquals(1, pending.observationCount)
        assertEquals(1, pending.pendingCount)
        val start = Instant.parse("2026-11-28T00:00:00Z")
        val abandoned = checkNotNull(store.claimUpload(saved.id, start))
        assertEquals(1, store.list().single().uploadingCount)
        reopen()
        assertEquals(listOf(saved.id), store.recoverableCaptureIds())
        assertNull(store.claimUpload(saved.id, start.plusSeconds(89)))
        val current = checkNotNull(store.claimUpload(saved.id, start.plusSeconds(90)))
        store.finishUpload(saved.id, abandoned)
        assertEquals(SyncStatus.UPLOADING, store.syncEntry(saved.id)?.outbox?.status)
        store.finishUpload(saved.id, current)
        store.updateExtraction(job.id, saved.id) {
            it.copy(processing = ProcessingStatus.FAILED, extractionError = "provider_not_configured")
        }
        reopen()
        val restored = checkNotNull(store.load(job.id)).captures.single()
        assertEquals(SyncStatus.RECEIVED, restored.sync)
        assertEquals(ProcessingStatus.FAILED, restored.processing)
        assertEquals(note, restored.observation)
        assertEquals(JobSync(1, 0), store.load(job.id)?.sync)
        val synchronized = store.list().single()
        assertEquals(1, synchronized.observationCount)
        assertEquals(0, synchronized.pendingCount + synchronized.uploadingCount + synchronized.failedCount)
        assertTrue(store.recoverableCaptureIds().isEmpty())
        assertFalse(store.resetFailedUpload(saved.id))
    }

    @Test
    fun transientFailuresAreBoundedAndManualRetryKeepsTheSameEvidence() = runBlocking {
        val job = store.create("Outbox retry fixture")
        val image = store.saveImage(job.id, Observation.Nameplate(), fixtureFrame(), timestamp(), ImageSource.MOCK)
        repeat(MAX_SYNC_FAILURES) { attempt ->
            val lease = checkNotNull(store.claimUpload(image.id, Instant.now()))
            assertEquals(attempt + 1 < MAX_SYNC_FAILURES, store.finishUpload(image.id, lease, SyncFailure("http_503", true)))
        }
        reopen()
        assertEquals(SyncStatus.FAILED, store.syncEntry(image.id)?.outbox?.status)
        assertTrue(store.resetFailedUpload(image.id))
        val recovered = checkNotNull(store.syncEntry(image.id))
        assertEquals(0, recovered.outbox.attempts)
        assertEquals(SyncStatus.PENDING, recovered.outbox.status)
        assertEquals(image.evidence, recovered.capture.evidence)
        assertNotNull(store.preview(checkNotNull(image.evidence)))
        val lease = checkNotNull(store.claimUpload(image.id, Instant.now()))
        assertFalse(store.finishUpload(image.id, lease, SyncFailure("http_409", false)))
        assertEquals(SyncStatus.FAILED, store.syncEntry(image.id)?.outbox?.status)
    }

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val fixtureId = UUID.randomUUID().toString()
    private val databaseName = "test-$fixtureId.db"
    private val fixtureDir = File(context.cacheDir, fixtureId)
    private val evidenceDir = File(fixtureDir, "evidence")
    private lateinit var database: JobDatabase
    private lateinit var store: JobStore

    @Before
    fun open() {
        assertTrue(fixtureDir.mkdir())
        reopen()
    }

    @After
    fun cleanup() {
        database.close()
        context.deleteDatabase(databaseName)
        fixtureDir.deleteRecursively()
    }

    @Test
    fun jobImagesAndNotesSurviveReopenAndDeleteCascades() = runBlocking {
        val job = store.create("Persistence fixture")
        val plate = store.saveImage(job.id, Observation.Nameplate(), fixtureFrame(), timestamp(), ImageSource.MOCK)
        val damage = store.saveImage(
            job.id, Observation.Damage("Fixture room", "Wall"), fixtureFrame(), timestamp(), ImageSource.MOCK,
        )
        val note = store.saveNote(job.id, Observation.Note("Fixture note", originalTranscript = "note Fixture note"))
        store.rename(job.id, "Renamed fixture")
        reopen()

        assertEquals(job.id, store.list().single().id)
        val restored = checkNotNull(store.load(job.id))
        assertEquals("Renamed fixture", restored.title)
        assertEquals(setOf(plate, damage, note), restored.captures.toSet())
        assertEquals(JobSync(3, 3), restored.sync)
        assertTrue(restored.captures.all { it.processing == ProcessingStatus.PENDING && it.sync == SyncStatus.PENDING })
        assertEquals(restored, jobJson.decodeFromString<JobRecord>(store.export(job.id)))

        val evidence = checkNotNull(plate.evidence)
        val bytes = File(fixtureDir, evidence.path).readBytes()
        assertEquals(bytes.size.toLong(), evidence.sizeBytes)
        assertEquals(MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }, evidence.sha256)
        assertEquals(Color.BLUE, store.preview(evidence)?.getPixel(0, 0))
        store.delete(job.id)
        assertNull(store.load(job.id))
        assertTrue(store.list().isEmpty())
        assertTrue(evidenceDir.listFiles().orEmpty().isEmpty())
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM outbox").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
    }

    @Test
    fun qualityMetadataPersistsAndRetakeNeverCreatesAnOutboxRow() = runBlocking {
        val job = store.create("Quality contract fixture")
        val quality = CaptureQuality(
            status = QualityStatus.PASSED, assessmentVersion = "fixture",
            metrics = QualityMetrics(120.0, 90.0, null),
            checks = listOf(CaptureQualityCheck("laplacian_variance", 120.0, "MINIMUM", 45.0, "PASS")),
        )
        val rejected = runCatching {
            store.saveImage(job.id, Observation.Nameplate(), fixtureFrame(), timestamp(), ImageSource.MOCK,
                quality.copy(status = QualityStatus.RETAKE))
        }
        assertTrue(rejected.exceptionOrNull() is IllegalArgumentException)
        assertEquals(JobSync(0, 0), store.load(job.id)?.sync)
        assertTrue(evidenceDir.listFiles().orEmpty().isEmpty())
        store.saveImage(job.id, Observation.Nameplate(), fixtureFrame(), timestamp(), ImageSource.MOCK, quality)
        reopen()
        val restored = jobJson.decodeFromString<JobRecord>(store.export(job.id))
        assertEquals(quality, restored.captures.single().quality)
        assertEquals(JobSync(1, 1), restored.sync)
    }

    @Test
    fun missingEvidenceKeepsTheRecordAndStartupRemovesOrphans() = runBlocking {
        val job = store.create("Reconciliation fixture")
        val capture = store.saveImage(job.id, Observation.Nameplate(), fixtureFrame(), timestamp(), ImageSource.MOCK)
        val original = checkNotNull(capture.evidence)
        assertTrue(File(fixtureDir, original.path).delete())
        val orphan = File(evidenceDir, "${UUID.randomUUID()}.png")
        val unfinished = File(evidenceDir, "${UUID.randomUUID()}.png.tmp")
        orphan.writeText("orphan fixture")
        unfinished.writeText("unfinished fixture")
        reopen()

        val restored = checkNotNull(store.load(job.id)).captures.single()
        assertEquals(capture.id, restored.id)
        assertEquals(EvidenceAvailability.MISSING, restored.evidence?.availability)
        assertNull(store.preview(original))
        assertFalse(orphan.exists())
        assertFalse(unfinished.exists())
    }

    @Test
    fun failedImageWriteAndOutboxInsertDoNotAcceptACapture() = runBlocking {
        val job = store.create("Rollback fixture")
        evidenceDir.writeText("Blocks creation of the evidence directory")
        val frame = fixtureFrame()
        val observation = Observation.Nameplate()
        val written = runCatching { store.saveImage(job.id, observation, frame, timestamp(), ImageSource.MOCK) }
        assertTrue(written.exceptionOrNull() is IOException)
        assertTrue(evidenceDir.delete())
        assertTrue(checkNotNull(store.load(job.id)).captures.isEmpty())

        database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_enqueue BEFORE INSERT ON outbox BEGIN SELECT RAISE(ABORT, 'fixture failure'); END",
        )
        val queued = runCatching { store.saveImage(job.id, observation, frame, timestamp(), ImageSource.MOCK) }
        assertTrue(queued.exceptionOrNull() is SQLiteException)
        assertTrue(checkNotNull(store.load(job.id)).captures.isEmpty())
        assertTrue(evidenceDir.listFiles().orEmpty().isEmpty())
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM captures").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
        database.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_enqueue")
        assertNotNull(store.saveNote(job.id, Observation.Note("Accepted after fixture failure")))
        assertEquals(JobSync(1, 1), store.load(job.id)?.sync)
    }

    private fun reopen() {
        if (::database.isInitialized) database.close()
        database = Room.databaseBuilder(context, JobDatabase::class.java, databaseName).build()
        store = JobStore(database, evidenceDir)
    }

    // Synthetic bitmap used only by the isolated persistence tests.
    private fun fixtureFrame() = CameraFrame(
        Bitmap.createBitmap(4, 3, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }, 42, 0,
    )
}
