package com.conzo.fieldcapture.wearable

/** One ticket per interruption, consumed only after teardown. */
internal class RecoveryBudget(private val delaysMs: List<Long>) {
    init {
        require(delaysMs.isNotEmpty() && delaysMs.all { it >= 0 })
    }

    var attempts: Int = 0
        private set
    val limit: Int get() = delaysMs.size
    var retryAt: Long? = null
        private set
    var exhausted = false
        private set

    fun failed(now: Long) {
        if (retryAt != null || exhausted) return
        val delay = delaysMs.getOrNull(attempts)
        if (delay == null) exhausted = true else retryAt = now + delay
    }

    fun takeRetry(now: Long): Boolean {
        val due = retryAt ?: return false
        if (now < due) return false
        retryAt = null
        attempts++
        return true
    }

    fun reset() {
        attempts = 0
        retryAt = null
        exhausted = false
    }
}
