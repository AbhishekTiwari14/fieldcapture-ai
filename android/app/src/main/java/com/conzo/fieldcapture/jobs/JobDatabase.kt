package com.conzo.fieldcapture.jobs

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "jobs")
internal data class JobRow(
    @PrimaryKey val id: String,
    val schemaVersion: String,
    val title: String,
    val createdAt: String,
    val updatedAt: String,
    val draftLineItemsJson: String = "[]",
    val status: JobStatus = JobStatus.ACTIVE,
) {
    fun summary() = JobSummary(id, title, createdAt, updatedAt)
}

@Entity(
    tableName = "captures",
    foreignKeys = [
        ForeignKey(JobRow::class, ["id"], ["jobId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("jobId")],
)
internal data class CaptureRow(
    @PrimaryKey val id: String,
    val jobId: String,
    val capturedAt: String,
    val imagePath: String?,
    val payloadJson: String,
)

@Entity(
    tableName = "outbox",
    foreignKeys = [
        ForeignKey(CaptureRow::class, ["id"], ["captureId"], onDelete = ForeignKey.CASCADE),
    ],
)
internal data class OutboxRow(
    @PrimaryKey val captureId: String,
    val status: SyncStatus = SyncStatus.PENDING,
    val attempts: Int = 0,
    val retryAt: String? = null,
    val leaseExpiresAt: String? = null,
    val lastError: String? = null,
)

internal data class CapturePayload(val payloadJson: String, val status: SyncStatus, val lastError: String?)

@Dao
internal interface JobDao {
    @Insert suspend fun insertJob(job: JobRow)
    @Insert suspend fun insertCapture(capture: CaptureRow)
    @Insert suspend fun enqueue(item: OutboxRow)

    @Query("SELECT * FROM jobs ORDER BY updatedAt DESC, id")
    suspend fun jobs(): List<JobRow>

    @Query("SELECT * FROM jobs WHERE id = :id")
    suspend fun job(id: String): JobRow?

    @Query("UPDATE jobs SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun rename(id: String, title: String, updatedAt: String): Int

    @Query("UPDATE jobs SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touch(id: String, updatedAt: String)

    @Query("DELETE FROM jobs WHERE id = :id")
    suspend fun delete(id: String): Int

    @Query(
        """
        SELECT captures.payloadJson, outbox.status, outbox.lastError
        FROM captures JOIN outbox ON captures.id = outbox.captureId
        WHERE jobId = :jobId ORDER BY capturedAt, id
        """,
    )
    suspend fun captures(jobId: String): List<CapturePayload>

    @Query("""
        SELECT captures.payloadJson, outbox.status, outbox.lastError
        FROM captures JOIN outbox ON captures.id = outbox.captureId
        WHERE jobId = :jobId ORDER BY capturedAt, id
    """)
    fun observeCaptures(jobId: String): Flow<List<CapturePayload>>

    @Query("SELECT * FROM captures WHERE id = :id")
    suspend fun captureRow(id: String): CaptureRow?

    @Query("SELECT * FROM outbox WHERE captureId = :id")
    suspend fun outbox(id: String): OutboxRow?

    @Update suspend fun updateOutbox(row: OutboxRow)

    @Query("""
        SELECT captures.payloadJson, outbox.status, outbox.lastError
        FROM captures JOIN outbox ON captures.id = outbox.captureId
        WHERE outbox.status != 'FAILED' ORDER BY capturedAt, id
    """)
    suspend fun recoverableCaptures(): List<CapturePayload>

    @Query("SELECT payloadJson FROM captures WHERE jobId = :jobId AND id = :captureId")
    suspend fun capturePayload(jobId: String, captureId: String): String?

    @Query("UPDATE captures SET payloadJson = :json WHERE jobId = :jobId AND id = :captureId")
    suspend fun updateCapturePayload(jobId: String, captureId: String, json: String)

    @Query("SELECT imagePath FROM captures WHERE imagePath IS NOT NULL")
    suspend fun imagePaths(): List<String>

    @Query("SELECT imagePath FROM captures WHERE jobId = :jobId AND imagePath IS NOT NULL")
    suspend fun imagePaths(jobId: String): List<String>
}

@Database(entities = [JobRow::class, CaptureRow::class, OutboxRow::class], version = 1)
internal abstract class JobDatabase : RoomDatabase() {
    abstract fun jobs(): JobDao
}
