package com.conzo.fieldcapture

import android.app.Application
import android.util.Log
import com.conzo.fieldcapture.jobs.JobStore
import com.conzo.fieldcapture.wearable.DatInitialization
import com.meta.wearable.dat.core.Wearables

class FieldCaptureApplication : Application() {
    internal val jobs by lazy { JobStore.open(this) }
    internal val datInitialization = DatInitialization {
        Log.i("FieldCaptureDAT", "Initializing process DAT SDK.")
        Wearables.initialize(this).fold(onSuccess = { null }, onFailure = { error, _ -> error.description })
    }
}
