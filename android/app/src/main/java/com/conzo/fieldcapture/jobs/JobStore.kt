package com.conzo.fieldcapture.jobs

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.system.Os
import android.system.OsConstants
import androidx.room.Room
import androidx.room.withTransaction
import com.conzo.fieldcapture.wearable.CameraFrame
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.format.DateTimeFormatterBuilder
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private val timestampFormat = DateTimeFormatterBuilder().appendInstant(3).toFormatter()
internal fun timestamp(instant: Instant = Instant.now()): String = timestampFormat.format(instant)

internal class JobStore(
    private val database: JobDatabase,
    private val evidenceDir: File,
    private val scheduleSync: (String) -> Unit = {},
) {
    private val dao = database.jobs()
    private val mutex = Mutex()
    private var reconciled = false

    suspend fun list(): List<JobSummary> = access { dao.jobs() }

    fun observeJobs() = dao.observeJobs()

    suspend fun create(title: String): JobSummary = access {
        val now = timestamp()
        val job = JobRow(uuid(), JOB_SCHEMA_VERSION, title.trim().also { require(it.isNotEmpty()) }, now, now)
        dao.insertJob(job)
        job.summary()
    }

    suspend fun load(id: String): JobRecord? = access { readJob(id) }

    suspend fun rename(id: String, title: String) = access {
        require(title.isNotBlank())
        check(dao.rename(id, title.trim(), timestamp()) == 1) { "Job no longer exists." }
    }

    suspend fun delete(id: String): Unit = access {
        val paths = database.withTransaction {
            val images = dao.imagePaths(id)
            dao.delete(id)
            images
        }
        // A process death here can only leave orphans. Startup removes them.
        for (path in paths) {
            val file = imageFile(path)
            if (file.exists() && !file.delete()) reconciled = false
        }
    }

    suspend fun saveNote(jobId: String, note: Observation.Note): CaptureRecord = access {
        require(note.text.isNotBlank())
        append(jobId, CaptureRecord(uuid(), timestamp(), note, evidence = null, quality = null))
    }

    suspend fun saveImage(
        jobId: String,
        observation: Observation,
        frame: CameraFrame,
        capturedAt: String,
        source: ImageSource,
        quality: CaptureQuality = CaptureQuality(),
    ): CaptureRecord = access {
        require(observation is Observation.Nameplate || observation is Observation.Damage)
        if (observation is Observation.Damage) {
            require(observation.room.isNotBlank() && observation.surface.isNotBlank())
        }
        require(quality.status != QualityStatus.RETAKE)
        check(dao.job(jobId) != null) { "Job no longer exists." }
        val id = uuid()
        val path = "evidence/$id.png"
        val file = imageFile(path)
        val evidence = writeImage(file, path, frame, source)
        val record = CaptureRecord(id, capturedAt, observation, evidence, quality)
        try {
            append(jobId, record)
        } catch (error: Exception) {
            // Check the committed database on the next access before deleting anything.
            reconciled = false
            throw error
        }
    }

    suspend fun preview(evidence: ImageEvidence, thumbnail: Boolean = false): Bitmap? = access {
        val file = imageFile(evidence.path)
        if (!isAvailable(file, evidence)) return@access null
        val options = if (thumbnail) BitmapFactory.Options().apply {
            val longestEdge = maxOf(evidence.width, evidence.height)
            inSampleSize = Integer.highestOneBit((longestEdge / 240).coerceAtLeast(1))
        } else null
        BitmapFactory.decodeFile(file.path, options)
    }

    suspend fun imageForExtraction(evidence: ImageEvidence): ByteArray = access {
        val file = imageFile(evidence.path)
        require(evidence.sizeBytes in 1..MAX_EXTRACTION_IMAGE_BYTES.toLong())
        if (!isAvailable(file, evidence)) throw IOException("Saved image is unavailable.")
        val png = file.readBytes()
        val checksum = MessageDigest.getInstance("SHA-256").digest(png)
            .joinToString("") { "%02x".format(it) }
        if (checksum != evidence.sha256) throw IOException("Saved image hash does not match.")
        png
    }

    suspend fun updateExtraction(jobId: String, captureId: String, update: (CaptureRecord) -> CaptureRecord): CaptureRecord? =
        access {
            database.withTransaction {
                val json = dao.capturePayload(jobId, captureId) ?: return@withTransaction null
                val original = jobJson.decodeFromString<CaptureRecord>(json)
                val revised = update(original)
                dao.updateCapturePayload(jobId, captureId, jobJson.encodeToString(revised))
                revised
            }
        }

    suspend fun export(id: String): String = access {
        val record = checkNotNull(readJob(id)) { "Job no longer exists." }
        jobJson.encodeToString(record)
    }

    fun observeCaptureChanges(jobId: String) = dao.observeCaptures(jobId).map { Unit }

    suspend fun syncEntry(captureId: String): SyncEntry? = access {
        val row = dao.captureRow(captureId) ?: return@access null
        val outbox = dao.outbox(captureId) ?: return@access null
        SyncEntry(row.jobId, jobJson.decodeFromString<CaptureRecord>(row.payloadJson), outbox)
    }

    suspend fun recoverableCaptureIds(): List<String> = access {
        dao.recoverableCaptures().mapNotNull { row ->
            val capture = jobJson.decodeFromString<CaptureRecord>(row.payloadJson)
            capture.id.takeIf { row.status != SyncStatus.RECEIVED || capture.processing.isQueuedForExtraction() }
        }
    }

    suspend fun claimUpload(captureId: String, now: Instant): String? = access {
        val row = dao.outbox(captureId) ?: return@access null
        if (row.status != SyncStatus.PENDING &&
            (row.status != SyncStatus.UPLOADING || row.leaseExpiresAt?.let { Instant.parse(it) > now } == true)
        ) return@access null
        val lease = timestamp(now.plusSeconds(90))
        dao.updateOutbox(row.copy(status = SyncStatus.UPLOADING, leaseExpiresAt = lease, lastError = null))
        lease
    }

    suspend fun finishUpload(captureId: String, lease: String, failure: SyncFailure? = null): Boolean = access {
        val row = dao.outbox(captureId) ?: return@access false
        if (row.status != SyncStatus.UPLOADING || row.leaseExpiresAt != lease) return@access false
        if (failure == null) {
            dao.updateOutbox(row.copy(status = SyncStatus.RECEIVED, leaseExpiresAt = null, lastError = null))
            return@access false
        }
        val attempts = row.attempts + 1
        val retry = failure.retryable && attempts < MAX_SYNC_FAILURES
        dao.updateOutbox(row.copy(status = if (retry) SyncStatus.PENDING else SyncStatus.FAILED,
            attempts = attempts, leaseExpiresAt = null, lastError = failure.code))
        retry
    }

    suspend fun releaseUpload(captureId: String, lease: String) = access {
        val row = dao.outbox(captureId) ?: return@access
        if (row.status == SyncStatus.UPLOADING && row.leaseExpiresAt == lease) {
            dao.updateOutbox(row.copy(status = SyncStatus.PENDING, leaseExpiresAt = null))
        }
    }

    suspend fun resetFailedUpload(captureId: String): Boolean = access {
        val row = dao.outbox(captureId) ?: return@access false
        if (row.status != SyncStatus.FAILED) return@access false
        dao.updateOutbox(OutboxRow(captureId))
        true
    }

    private suspend fun readJob(id: String): JobRecord? = database.withTransaction {
        val job = dao.job(id) ?: return@withTransaction null
        val captures = dao.captures(id).map { row ->
            val capture = jobJson.decodeFromString<CaptureRecord>(row.payloadJson)
            val evidence = capture.evidence?.let {
                if (isAvailable(imageFile(it.path), it)) it
                else it.copy(availability = EvidenceAvailability.MISSING)
            }
            capture.copy(evidence = evidence, sync = row.status, syncError = row.lastError)
        }
        JobRecord(
            job.schemaVersion, job.id, job.title, job.createdAt, job.updatedAt, captures,
            JobSync(captures.size, captures.count { it.sync != SyncStatus.RECEIVED }),
            combineDraftItems(jobJson.decodeFromString<List<DraftLineItem>>(job.draftLineItemsJson) +
                captures.flatMap { it.extraction?.draftLineItems.orEmpty() }), job.status,
        )
    }

    private suspend fun append(jobId: String, capture: CaptureRecord): CaptureRecord {
        database.withTransaction {
            dao.insertCapture(
                CaptureRow(capture.id, jobId, capture.capturedAt, capture.evidence?.path, jobJson.encodeToString(capture)),
            )
            dao.enqueue(OutboxRow(capture.id))
            dao.touch(jobId, timestamp())
        }
        try {
            scheduleSync(capture.id)
        } catch (failure: Exception) {
            // Room is already committed. The startup and periodic scans recover this handoff.
            android.util.Log.w("FieldCaptureSync", "Could not enqueue accepted capture", failure)
        }
        return capture
    }

    private fun writeImage(
        file: File,
        path: String,
        frame: CameraFrame,
        source: ImageSource,
    ): ImageEvidence {
        val temp = File(evidenceDir, "${file.name}.tmp")
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            ensureEvidenceDirectory()
            FileOutputStream(temp).use { output ->
                val stream = DigestOutputStream(output, digest)
                if (!frame.bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                    throw IOException("Could not encode the DAT frame.")
                }
                stream.flush()
                output.fd.sync()
            }
            Os.rename(temp.path, file.path)
            syncDirectory(evidenceDir)
        } catch (error: Exception) {
            reconciled = false
            throw error
        } finally {
            temp.delete()
        }
        return ImageEvidence(
            path, digest.digest().joinToString("") { "%02x".format(it) }, file.length(),
            frame.bitmap.width, frame.bitmap.height, source, frame.presentationTimeUs,
        )
    }

    private fun ensureEvidenceDirectory() {
        if (!evidenceDir.isDirectory) {
            if (!evidenceDir.mkdir()) throw IOException("Could not create the evidence directory.")
            syncDirectory(checkNotNull(evidenceDir.parentFile))
        }
    }

    private suspend fun <T> access(action: suspend () -> T): T = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!reconciled) {
                val referenced = dao.imagePaths().toHashSet()
                evidenceDir.listFiles()?.forEach { file ->
                    if (file.isFile && file.name.matches(evidenceFileName) && "evidence/${file.name}" !in referenced) {
                        file.delete()
                    }
                }
                reconciled = true
            }
            action()
        }
    }

    private fun imageFile(path: String): File {
        val name = path.removePrefix("evidence/")
        require(name.matches(evidenceFileName) && name.endsWith(".png"))
        return File(evidenceDir, name)
    }

    private fun isAvailable(file: File, evidence: ImageEvidence) =
        file.isFile && file.length() > 0 && file.length() == evidence.sizeBytes

    private fun syncDirectory(directory: File) {
        val fd = Os.open(directory.path, OsConstants.O_RDONLY, 0)
        try {
            Os.fsync(fd)
        } finally {
            Os.close(fd)
        }
    }

    private fun uuid() = UUID.randomUUID().toString()

    companion object {
        private val evidenceFileName = Regex("[0-9a-f-]{36}\\.png(\\.tmp)?")

        fun open(context: Context, scheduleSync: (String) -> Unit) = JobStore(
            Room.databaseBuilder(context, JobDatabase::class.java, "fieldcapture-jobs.db").build(),
            File(context.filesDir, "evidence"),
            scheduleSync,
        )
    }
}
