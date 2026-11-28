package com.conzo.fieldcapture

import android.app.Application
import android.util.Log
import com.conzo.fieldcapture.jobs.CaptureSyncScheduler
import com.conzo.fieldcapture.jobs.JobStore
import com.conzo.fieldcapture.wearable.DatInitialization
import com.meta.wearable.dat.core.Wearables
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FieldCaptureApplication : Application() {
    internal val sync by lazy { CaptureSyncScheduler(this) }
    internal val jobs by lazy { JobStore.open(this) { sync.enqueue(it) } }
    internal val datInitialization = DatInitialization {
        Log.i("FieldCaptureDAT", "Initializing process DAT SDK.")
        Wearables.initialize(this).fold(onSuccess = { null }, onFailure = { error, _ -> error.description })
    }

    override fun onCreate() {
        super.onCreate()
        if (!sync.isConfigured) return
        val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        applicationScope.launch {
            try {
                sync.scheduleRecovery()
                jobs.recoverableCaptureIds().forEach { sync.enqueue(it) }
            } catch (failure: Exception) {
                Log.w("FieldCaptureSync", "Could not recover outbox scheduling", failure)
            }
        }
    }
}
