package com.conzo.fieldcapture

import android.app.Application
import com.conzo.fieldcapture.jobs.JobStore

class FieldCaptureApplication : Application() {
    internal val jobs by lazy { JobStore.open(this) }
}
