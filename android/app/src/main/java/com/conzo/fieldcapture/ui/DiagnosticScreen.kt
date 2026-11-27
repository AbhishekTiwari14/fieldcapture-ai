package com.conzo.fieldcapture.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.conzo.fieldcapture.DiagnosticViewModel
import com.conzo.fieldcapture.wearable.CameraFrame
import com.conzo.fieldcapture.wearable.CameraIntent
import com.conzo.fieldcapture.wearable.DatPermission

@Composable
internal fun DiagnosticScreen(
    model: DiagnosticViewModel,
    requestNearby: () -> Unit,
    requestCamera: () -> Unit,
    requestDat: () -> Unit,
    registerDat: () -> Unit,
    openSettings: () -> Unit,
) {
    val state by model.dat.status.collectAsStateWithLifecycle()
    val captureMessage by model.captureMessage.collectAsStateWithLifecycle()
    val capture by model.capture.collectAsStateWithLifecycle()
    var showCapture by remember { mutableStateOf(false) }
    val mock = model.mock
    val mockState = mock?.state?.collectAsStateWithLifecycle()?.value
    MaterialTheme {
        Scaffold { padding ->
            Column(
                Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("FieldCapture", style = MaterialTheme.typography.titleLarge)
                Text("Registration: ${state.registration}  ·  Devices: ${state.discovered}")
                Text("Device: ${state.device}")
                Text("Nearby: ${grant(state.nearbyGranted)}  ·  Phone camera: ${grant(state.handsetCameraGranted)}")
                Text("DAT camera: ${state.permission}")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (!state.nearbyGranted) TextButton(requestNearby) { Text("Allow nearby devices") }
                    if (state.canRegister) TextButton(registerDat) { Text("Register") }
                    if (state.registration == "REGISTERED" && state.hasActiveDevice &&
                        state.permission != DatPermission.GRANTED
                    ) {
                        TextButton(requestDat, enabled = state.permission != DatPermission.CHECKING) {
                            Text("Request DAT camera")
                        }
                    }
                    if (mockState?.enabled == true && !state.handsetCameraGranted) {
                        TextButton(requestCamera) { Text("Allow phone camera") }
                    }
                    if (!state.nearbyGranted || (mockState?.enabled == true && !state.handsetCameraGranted)) {
                        TextButton(openSettings) { Text("Android settings") }
                    }
                }
                Preview(model, state.canCapture)
                Text("Session: ${state.session}  ·  Stream: ${state.stream}")
                Text("Frames: ${state.freshness}  ·  Control: ${state.intent}")
                Text(state.message)
                if (state.recovery.isNotEmpty() && state.recovery != state.message) Text(state.recovery)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    when (state.intent) {
                        CameraIntent.STOPPED -> Button(
                            model.dat::startOrResume,
                            enabled = state.canStart && (mockState?.enabled != true || mockState.rearCamera),
                        ) { Text("Start") }
                        CameraIntent.ACTIVE -> Button(model.dat::pause) { Text("Pause") }
                        CameraIntent.PAUSED -> Button(model.dat::startOrResume, enabled = state.canStart) {
                            Text("Resume")
                        }
                    }
                    TextButton(model.dat::stop, enabled = state.intent != CameraIntent.STOPPED) { Text("Stop") }
                    if (state.retryNeeded) {
                        Button(model.dat::retry, enabled = state.canStart && state.session == "None") {
                            Text("Retry")
                        }
                    }
                    Button(model::capture, enabled = state.canCapture) { Text("Capture frame") }
                }
                if (captureMessage.isNotEmpty()) Text(captureMessage)
                if (capture != null) TextButton({ showCapture = true }) { Text("View last capture") }
                if (mock != null && mockState != null) {
                    Text("MockDeviceKit", style = MaterialTheme.typography.titleMedium)
                    if (!mockState.enabled) {
                        Button(
                            mock::enable,
                            enabled = state.initialized && state.intent == CameraIntent.STOPPED && state.session == "None",
                        ) { Text("Enable mock") }
                    } else {
                        if (mockState.message.isNotEmpty()) Text(mockState.message)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!mockState.paired) Button(mock::pair) { Text("Pair mock glasses") }
                            if (mockState.paired) {
                                Button(mock::togglePower) {
                                    Text(if (mockState.powered) "Power off" else "Power on")
                                }
                                if (!mockState.rearCamera) TextButton(
                                    mock::selectRearCamera,
                                    enabled = state.handsetCameraGranted,
                                ) { Text("Use rear camera") }
                            }
                            TextButton(mock::configureCameraDenial) { Text("Deny DAT camera") }
                            TextButton(mock::configureCameraGrant) { Text("Grant next DAT request") }
                        }
                    }
                }
            }
        }
        if (showCapture) {
            capture?.let { still ->
                AlertDialog(
                    onDismissRequest = { showCapture = false },
                    confirmButton = { TextButton({ showCapture = false }) { Text("Close") } },
                    title = { Text("Last captured frame") },
                    text = {
                        FrameImage(still, "Captured DAT camera frame", Modifier.fillMaxWidth().height(300.dp))
                    },
                )
            }
        }
    }
}

private fun grant(granted: Boolean) = if (granted) "Granted" else "Required"

@Composable
private fun Preview(model: DiagnosticViewModel, live: Boolean) {
    val frame by model.dat.preview.collectAsStateWithLifecycle()
    Box(
        Modifier.fillMaxWidth().height(192.dp).background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        val current = frame
        if (current == null || !live) {
            Text("No current frame", color = Color.White)
        } else {
            FrameImage(current, "Live DAT camera preview", Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun FrameImage(frame: CameraFrame, description: String, modifier: Modifier) {
    Image(frame.bitmap.asImageBitmap(), description, modifier, contentScale = ContentScale.Fit)
}
