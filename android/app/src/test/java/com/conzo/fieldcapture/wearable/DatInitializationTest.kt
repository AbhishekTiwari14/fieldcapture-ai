package com.conzo.fieldcapture.wearable

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DatInitializationTest {
    @Test fun retriesFailureAndSharesSuccessAcrossControllerRestarts() {
        var calls = 0
        val process = DatInitialization { if (++calls == 1) "SDK unavailable" else null }
        assertEquals("SDK unavailable", process.ensureInitialized())
        assertNull(process.ensureInitialized())
        assertNull(process.ensureInitialized())
        assertNull(process.ensureInitialized())
        assertEquals(2, calls)
    }
}
