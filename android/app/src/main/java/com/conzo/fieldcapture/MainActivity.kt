package com.conzo.fieldcapture

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.viewModels
import com.conzo.fieldcapture.ui.JobScreen
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.types.Permission

class MainActivity : ComponentActivity() {
    private val model: JobViewModel by viewModels()
    private val exportJob = registerForActivityResult(CreateDocument("application/json")) { uri ->
        model.finishExport(uri)
    }
    private val nearbyPermission = registerForActivityResult(RequestPermission()) {
        refreshAndroidPermissions()
    }
    private val cameraPermission = registerForActivityResult(RequestPermission()) {
        refreshAndroidPermissions()
    }
    private val microphonePermission = registerForActivityResult(RequestPermission()) {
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
            JobScreen(
                model = model,
                requestNearby = { nearbyPermission.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                requestCamera = { cameraPermission.launch(Manifest.permission.CAMERA) },
                startVoice = {
                    model.startVoice()
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                        microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                requestDat = { datPermission.launch(Permission.CAMERA) },
                registerDat = { model.dat.register(this) },
                openSettings = {
                    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                },
                export = { id ->
                    model.prepareExport(id)
                    exportJob.launch("fieldcapture-$id.json")
                },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        refreshAndroidPermissions()
        model.dat.setForeground(true)
        model.voice.setForeground(true)
    }

    override fun onPause() {
        model.voice.setForeground(false)
        model.dat.setForeground(false)
        super.onPause()
    }

    private fun refreshAndroidPermissions() {
        model.voice.setMicPermission(checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
        model.dat.androidPermissions(
            nearby = checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED,
            camera = checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
}
