package com.conzo.fieldcapture.jobs

import java.io.IOException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureSyncTest {
    @Test fun networkAndTransientHttpErrorsCanRetry() {
        assertTrue(classifySyncFailure(IOException()).retryable)
        for (status in listOf(408, 429, 500, 503)) {
            assertTrue(classifySyncFailure(ExtractionHttpException(status)).retryable)
        }
    }

    @Test fun validationConflictAndMalformedAcknowledgementFailPermanently() {
        for (status in listOf(400, 401, 403, 404, 409, 413, 422)) {
            assertFalse(classifySyncFailure(ExtractionHttpException(status)).retryable)
        }
        assertFalse(classifySyncFailure(IllegalArgumentException()).retryable)
        assertFalse(ProcessingStatus.FAILED.isQueuedForExtraction())
    }
}
