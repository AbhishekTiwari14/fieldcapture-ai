package com.conzo.fieldcapture

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.viewModels
import androidx.lifecycle.AndroidViewModel
import com.conzo.fieldcapture.ui.DiagnosticScreen
import com.conzo.fieldcapture.wearable.DatCamera
import com.conzo.fieldcapture.wearable.CameraFrame
import com.conzo.fieldcapture.wearable.MockControls
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.types.Permission
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class MainActivity : ComponentActivity() {
    private val model: DiagnosticViewModel by viewModels()
    private val nearbyPermission = registerForActivityResult(RequestPermission()) {
        refreshAndroidPermissions()
    }
    private val cameraPermission = registerForActivityResult(RequestPermission()) {
        refreshAndroidPermissions()
    }
    private val datPermission = registerForActivityResult(Wearables.RequestPermissionContract()) {
        it.fold(
            onSuccess = model.dat::onDatPermissionResult,
            onFailure = { error, _ -> model.dat.onDatPermissionError(error.description) },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            DiagnosticScreen(
                model = model,
                requestNearby = { nearbyPermission.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                requestCamera = { cameraPermission.launch(Manifest.permission.CAMERA) },
                requestDat = { datPermission.launch(Permission.CAMERA) },
                registerDat = { model.dat.register(this) },
                openSettings = {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        refreshAndroidPermissions()
        model.dat.setForeground(true)
    }

    override fun onPause() {
        model.dat.setForeground(false)
        super.onPause()
    }

    private fun refreshAndroidPermissions() {
        model.dat.androidPermissions(
            nearby = checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED,
            camera = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
}

internal class DiagnosticViewModel(application: Application) : AndroidViewModel(application) {
    val dat = DatCamera(application)
    val mock = if (BuildConfig.DEBUG) MockControls(application, dat) else null
    private var captureCount = 0
    private val _capture = MutableStateFlow<CameraFrame?>(null)
    val capture = _capture.asStateFlow()
    private val _captureMessage = MutableStateFlow("")
    val captureMessage = _captureMessage.asStateFlow()

    fun capture() {
        val frame = dat.latestValidFrame()
        _captureMessage.value = if (frame == null) {
            "Capture unavailable. Wait for a fresh frame."
        } else {
            captureCount++
            _capture.value = frame
            "Captured #$captureCount · ${frame.bitmap.width}×${frame.bitmap.height} · PTS ${frame.presentationTimeUs} µs"
        }
    }

    override fun onCleared() {
        try {
            dat.close()
        } finally {
            mock?.close()
        }
    }
}
