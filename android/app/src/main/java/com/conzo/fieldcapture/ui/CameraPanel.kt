package com.conzo.fieldcapture.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.conzo.fieldcapture.JobViewModel
import com.conzo.fieldcapture.wearable.CameraIntent
import com.conzo.fieldcapture.wearable.DatPermission
import com.conzo.fieldcapture.wearable.DatStatus
import com.conzo.fieldcapture.wearable.FrameFreshness
import com.conzo.fieldcapture.wearable.MockStatus

@Composable
internal fun CameraPreview(
    model: JobViewModel,
    state: DatStatus,
    mock: MockStatus?,
    height: Dp,
    openSetup: () -> Unit,
) {
    val frame by model.dat.preview.collectAsStateWithLifecycle()
    val ready = state.canStart && (mock?.enabled != true || mock.rearCamera)
    val (status, tone) = when {
        state.canCapture -> "Live" to Tone.ACTIVE
        state.retryNeeded -> "Camera interrupted" to Tone.ERROR
        state.intent == CameraIntent.PAUSED -> "Paused" to Tone.NEUTRAL
        state.freshness == FrameFreshness.STALE -> "Waiting for a new frame" to Tone.WARNING
        state.intent == CameraIntent.ACTIVE -> "Connecting" to Tone.WARNING
        ready -> "Ready to start" to Tone.NEUTRAL
        else -> "Setup required" to Tone.WARNING
    }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("Camera preview", style = MaterialTheme.typography.titleMedium)
                }
                StatusTag(status, tone)
            }
            Box(
                Modifier.fillMaxWidth().height(height).background(Color(0xFF152521)),
                contentAlignment = Alignment.Center,
            ) {
                val current = frame
                if (state.canCapture && current != null) {
                    Image(current.bitmap.asImageBitmap(), "Live DAT camera preview",
                        Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                } else {
                    Column(
                        Modifier.widthIn(max = 270.dp).padding(18.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                        verticalArrangement = Arrangement.spacedBy(7.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            when {
                                state.retryNeeded -> "Camera connection lost"
                                state.intent == CameraIntent.ACTIVE -> "Waiting for a fresh view"
                                state.intent == CameraIntent.PAUSED -> "Preview paused"
                                ready -> "Camera ready"
                                else -> "Connect a camera"
                            },
                            style = MaterialTheme.typography.titleLarge, color = Color(0xFFF2F7F4), textAlign = TextAlign.Center,
                        )
                        Text(
                            when {
                                state.retryNeeded -> "Reconnect the device, then retry."
                                state.intent == CameraIntent.ACTIVE -> "Capture is available when fresh frames arrive."
                                state.intent == CameraIntent.PAUSED -> "Resume to capture again."
                                ready -> "Start the preview when you are ready to inspect."
                                else -> "Pair a device and allow camera access."
                            },
                            style = MaterialTheme.typography.bodyMedium, color = Color(0xFFCEE0D8), textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                when {
                    state.retryNeeded -> {
                        TextButton(model.dat::retry, enabled = state.canStart && state.session == "None") { Text("Retry camera") }
                        TextButton(openSetup) { Text("Camera setup") }
                    }
                    state.intent == CameraIntent.ACTIVE -> TextButton(model.dat::pause) { Text("Pause camera") }
                    state.intent == CameraIntent.PAUSED -> TextButton(model.dat::startOrResume, enabled = state.canStart) { Text("Resume camera") }
                    ready -> TextButton(model.dat::startOrResume) { Text("Start camera") }
                    else -> TextButton(openSetup) { Text("Camera setup") }
                }
                if (state.intent != CameraIntent.STOPPED) TextButton(model.dat::stop) { Text("Stop camera") }
            }
        }
    }
}

@Composable
internal fun CameraSetup(
    model: JobViewModel,
    state: DatStatus,
    mockState: MockStatus?,
    requestNearby: () -> Unit,
    requestCamera: () -> Unit,
    requestDat: () -> Unit,
    registerDat: () -> Unit,
    openSettings: () -> Unit,
) {
    Text(if (state.hasActiveDevice) "A camera device is connected." else "No camera device is connected.",
        style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!state.nearbyGranted) OutlinedButton(requestNearby) { Text("Allow nearby devices") }
        if (state.canRegister) OutlinedButton(registerDat) { Text("Register") }
        if (state.registration == "REGISTERED" && state.hasActiveDevice && state.permission != DatPermission.GRANTED) {
            OutlinedButton(requestDat, enabled = state.permission != DatPermission.CHECKING) { Text("Request DAT camera") }
        }
        if (mockState?.enabled == true && !state.handsetCameraGranted) {
            OutlinedButton(requestCamera) { Text("Allow phone camera") }
        }
        if (!state.nearbyGranted || (mockState?.enabled == true && !state.handsetCameraGranted)) {
            TextButton(openSettings) { Text("Android settings") }
        }
    }
    val mock = model.mock
    if (mock != null && mockState != null) {
        Disclosure("MockDeviceKit", if (mockState.enabled) "Simulation enabled" else "Phone camera simulation") {
            if (!mockState.enabled) {
                Button(mock::enable,
                    enabled = state.initialized && state.intent == CameraIntent.STOPPED && state.session == "None") { Text("Enable mock") }
            } else {
                if (mockState.message.isNotBlank()) Text(mockState.message)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!mockState.paired) OutlinedButton(mock::pair) { Text("Pair mock glasses") }
                    if (mockState.paired) {
                        OutlinedButton(mock::togglePower) { Text(if (mockState.powered) "Power off" else "Power on") }
                        if (!mockState.rearCamera) OutlinedButton(mock::selectRearCamera,
                            enabled = state.handsetCameraGranted) { Text("Use rear camera") }
                    }
                    TextButton(mock::configureCameraDenial) { Text("Deny DAT camera") }
                    TextButton(mock::configureCameraGrant) { Text("Grant next DAT request") }
                }
            }
        }
    }
    Disclosure("SDK status") {
        Text("Registration: ${state.registration} · Devices: ${state.discovered}")
        Text(state.device)
        Text("Nearby: ${grant(state.nearbyGranted)} · Phone camera: ${grant(state.handsetCameraGranted)}")
        Text("DAT camera: ${state.permission}")
        Text("Session: ${state.session} · Stream: ${state.stream}")
        Text("Frames: ${state.freshness} · Control: ${state.intent}")
        if (state.message.isNotEmpty()) Text(state.message)
        if (state.recovery.isNotEmpty() && state.recovery != state.message) Text(state.recovery)
    }
}

private fun grant(granted: Boolean) = if (granted) "Granted" else "Required"

