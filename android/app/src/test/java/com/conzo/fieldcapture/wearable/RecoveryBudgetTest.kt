package com.conzo.fieldcapture.wearable

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryBudgetTest {
    private val budget = RecoveryBudget(listOf(1_000, 2_000, 4_000))

    @Test
    fun overlappingFailureSignalsShareOneRetryTicket() {
        budget.failed(10_000)
        budget.failed(10_500)
        assertEquals(11_000L, budget.retryAt)
        assertFalse(budget.takeRetry(10_999))
        assertTrue(budget.takeRetry(11_000))
        assertFalse(budget.takeRetry(11_000))
        assertEquals(1, budget.attempts)
    }

    @Test
    fun retriesBackOffThenRequireExplicitResetAfterExhaustion() {
        budget.failed(100)
        assertTrue(budget.takeRetry(1_100))
        budget.failed(2_000)
        assertTrue(budget.takeRetry(4_000))
        budget.failed(5_000)
        assertTrue(budget.takeRetry(9_000))
        budget.failed(10_000)
        assertTrue(budget.exhausted)
        assertEquals(3, budget.attempts)
        assertNull(budget.retryAt)
        assertFalse(budget.takeRetry(50_000))
        budget.reset()
        budget.failed(50_000)
        assertFalse(budget.exhausted)
        assertEquals(51_000L, budget.retryAt)
    }

    @Test
    fun stoppingOrRecoveringCancelsPendingRetry() {
        budget.failed(100)
        budget.reset()
        assertFalse(budget.takeRetry(10_000))
        assertEquals(0, budget.attempts)
    }
}
