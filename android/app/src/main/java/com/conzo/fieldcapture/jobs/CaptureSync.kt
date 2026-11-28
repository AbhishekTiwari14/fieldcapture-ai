package com.conzo.fieldcapture.jobs

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.conzo.fieldcapture.BuildConfig
import com.conzo.fieldcapture.FieldCaptureApplication
import java.io.IOException
import java.time.Instant
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

internal const val MAX_SYNC_FAILURES = 4
private const val CAPTURE_ID = "capture_id"
private const val NETWORK_BACKOFF_SECONDS = 10L
private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

internal data class SyncEntry(val jobId: String, val capture: CaptureRecord, val outbox: OutboxRow)

internal data class SyncFailure(val code: String, val retryable: Boolean)

internal fun ProcessingStatus.isQueuedForExtraction() = this == ProcessingStatus.PENDING || this == ProcessingStatus.PROCESSING

internal fun classifySyncFailure(failure: Exception): SyncFailure = when (failure) {
    is ExtractionHttpException -> SyncFailure("http_${failure.status}",
        failure.status == 408 || failure.status == 429 || failure.status in 500..599)
    is IOException -> SyncFailure("backend_unreachable", true)
    else -> SyncFailure("invalid_server_result", false)
}

internal class CaptureSyncScheduler(context: Context) {
    private val manager by lazy { WorkManager.getInstance(context) }
    val isConfigured get() = BuildConfig.EXTRACTION_URL.isNotBlank()

    fun enqueue(captureId: String, manual: Boolean = false) {
        if (!isConfigured) return
        val request = OneTimeWorkRequestBuilder<CaptureSyncWorker>()
            .setInputData(workDataOf(CAPTURE_ID to captureId))
            .setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, NETWORK_BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        val policy = if (manual) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP
        manager.enqueueUniqueWork("capture-sync-$captureId", policy, request)
    }

    fun scheduleRecovery() {
        if (!isConfigured) return
        manager.enqueueUniquePeriodicWork("recover-capture-outbox", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<OutboxRecoveryWorker>(15, TimeUnit.MINUTES).setConstraints(online).build())
    }
}

internal class OutboxRecoveryWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val app = applicationContext as FieldCaptureApplication
        return try {
            app.jobs.recoverableCaptureIds().forEach { app.sync.enqueue(it) }
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

internal class CaptureSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    private val store = (applicationContext as FieldCaptureApplication).jobs
    private val api = ExtractionClient(BuildConfig.EXTRACTION_URL)

    override suspend fun doWork(): Result {
        val id = inputData.getString(CAPTURE_ID) ?: return Result.success()
        if (BuildConfig.EXTRACTION_URL.isBlank()) return Result.success()
        return try {
            var current = store.syncEntry(id) ?: return Result.success()
            if (current.outbox.status == SyncStatus.FAILED) return Result.success()
            if (current.outbox.status != SyncStatus.RECEIVED) {
                val lease = store.claimUpload(id, Instant.now()) ?: return Result.retry()
                if (upload(current, lease)) return Result.retry()
                current = store.syncEntry(id) ?: return Result.success()
                if (current.outbox.status != SyncStatus.RECEIVED) return Result.success()
            }
            if (current.capture.processing.isQueuedForExtraction() && extract(current)) Result.retry()
            else Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            Result.retry()
        } finally {
            api.close()
        }
    }

    private suspend fun upload(entry: SyncEntry, lease: String): Boolean {
        val capture = entry.capture
        try {
            val png = try {
                capture.evidence?.let { store.imageForExtraction(it) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return store.finishUpload(capture.id, lease, SyncFailure("local_evidence_unavailable", false))
            }
            val lines = if (capture.observation is Observation.Nameplate && png != null && capture.ocrLines.isEmpty()) {
                api.readOcr(png)
            } else capture.ocrLines
            val prepared = store.updateExtraction(entry.jobId, capture.id) { it.copy(ocrLines = lines) } ?: return false
            try {
                api.upload(entry.jobId, prepared, png)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                return store.finishUpload(capture.id, lease, classifySyncFailure(failure))
            }
            return store.finishUpload(capture.id, lease)
        } finally {
            withContext(NonCancellable) { store.releaseUpload(capture.id, lease) }
        }
    }

    private suspend fun extract(entry: SyncEntry): Boolean {
        val capture = entry.capture
        store.updateExtraction(entry.jobId, capture.id) {
            it.copy(processing = ProcessingStatus.PROCESSING, extractionError = null)
        } ?: return false
        try {
            val result = api.requestExtraction(entry.jobId, capture.id)
            require(result.captureId == capture.id)
            return when (result.processing) {
                ProcessingStatus.COMPLETE, ProcessingStatus.NEEDS_REVIEW -> {
                    store.updateExtraction(entry.jobId, capture.id) { result.applyTo(it) }
                    false
                }
                ProcessingStatus.FAILED -> extractionFailure(entry, SyncFailure(result.error ?: "extraction_failed", result.retryable))
                ProcessingStatus.PROCESSING, ProcessingStatus.PENDING ->
                    extractionFailure(entry, SyncFailure("extraction_waiting", true))
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            return extractionFailure(entry, classifySyncFailure(failure))
        }
    }

    private suspend fun extractionFailure(entry: SyncEntry, failure: SyncFailure): Boolean {
        val updated = store.updateExtraction(entry.jobId, entry.capture.id) {
            val attempts = it.extractionAttempts + 1
            val retry = failure.retryable && attempts < MAX_SYNC_FAILURES
            it.copy(processing = if (retry) ProcessingStatus.PENDING else ProcessingStatus.FAILED,
                extractionAttempts = attempts, extractionError = failure.code)
        }
        return updated?.processing == ProcessingStatus.PENDING
    }
}
