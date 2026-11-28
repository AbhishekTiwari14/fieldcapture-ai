package com.conzo.fieldcapture.wearable

/** Wearables belongs to the process. A recreated camera controller only reattaches its observers. */
internal class DatInitialization(private val initializeSdk: () -> String?) {
    private var initialized = false

    @Synchronized
    fun ensureInitialized(): String? {
        if (initialized) return null
        val error = initializeSdk()
        if (error == null) initialized = true
        return error
    }
}
