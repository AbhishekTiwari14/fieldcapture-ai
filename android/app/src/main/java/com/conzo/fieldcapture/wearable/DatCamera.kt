package com.conzo.fieldcapture.wearable

import android.app.Activity
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.annotation.MainThread
import com.meta.wearable.dat.camera.Camera
import com.meta.wearable.dat.camera.addCamera
import com.meta.wearable.dat.camera.types.StreamConfiguration
import com.meta.wearable.dat.camera.types.StreamError
import com.meta.wearable.dat.camera.types.StreamState
import com.meta.wearable.dat.camera.types.VideoQuality
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.selectors.AutoDeviceSelector
import com.meta.wearable.dat.core.session.DeviceSession
import com.meta.wearable.dat.core.session.DeviceSessionState
import com.meta.wearable.dat.core.types.DeviceIdentifier
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import com.meta.wearable.dat.core.types.RegistrationState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal data class CameraFrame(
    val bitmap: Bitmap,
    val presentationTimeUs: Long,
    val arrivedAtMs: Long,
    val generation: Long = 0,
)

internal enum class CameraIntent { STOPPED, ACTIVE, PAUSED }
internal enum class DatPermission { UNKNOWN, CHECKING, GRANTED, DENIED, ERROR }

internal data class DatStatus(
    val initialized: Boolean = false,
    val registration: String = "Not initialized",
    val discovered: Int = 0,
    val device: String = "No active device",
    val hasActiveDevice: Boolean = false,
    val nearbyGranted: Boolean = false,
    val handsetCameraGranted: Boolean = false,
    val permission: DatPermission = DatPermission.UNKNOWN,
    val intent: CameraIntent = CameraIntent.STOPPED,
    val session: String = "None",
    val stream: String = "None",
    val freshness: FrameFreshness = FrameFreshness.INACTIVE,
    val canStart: Boolean = false,
    val canCapture: Boolean = false,
    val retryNeeded: Boolean = false,
    val recovery: String = "",
    val message: String = "Allow Nearby devices to initialize DAT.",
) {
    val canRegister: Boolean get() = initialized && nearbyGranted &&
        registration !in setOf("REGISTERING", "REGISTERED", "UNREGISTERING")
}

/** One main-thread owner for DAT handles. The decoder runs on a separate worker. */
@MainThread
internal class DatCamera(
    private val datInitialization: DatInitialization,
    private val staleAfterMs: Long = 3_000,
    private val now: () -> Long = SystemClock::elapsedRealtime,
) {
    private companion object {
        const val TAG = "FieldCaptureDAT"
        const val POLL_MS = 125L
        const val START_TIMEOUT_MS = 8_000L
        const val STOP_WARNING_MS = 5_000L
        const val STABLE_FEED_MS = 3_000L
    }

    private class Session(val handle: DeviceSession, val createdAt: Long) {
        var errors: Job? = null
        var lastError: String? = null
        var stoppingAt: Long? = null
    }

    private class Feed(val camera: Camera, var waitingSince: Long) {
        val stream = camera.stream
        var worker: Job? = null
        var wasRunning = false
        var error: String? = null
        var failure: String? = null
        var lastPresentationTimeUs: Long? = null
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val watch = FrameWatch(staleAfterMs)
    private val recovery = RecoveryBudget(listOf(1_000, 2_000, 4_000))
    private val selector by lazy { AutoDeviceSelector() }
    private val _status = MutableStateFlow(DatStatus())
    val status = _status.asStateFlow()
    private val _preview = MutableStateFlow<CameraFrame?>(null)
    val preview = _preview.asStateFlow()

    private var activeDevice: DeviceIdentifier? = null
    private var lastRegistration: RegistrationState? = null
    private var permissionJob: Job? = null
    private var foreground = false
    private var mockUsesHandsetCamera = false
    private var session: Session? = null
    private var feed: Feed? = null
    private var healthySince: Long? = null
    private var interruption = ""
    private var stopRequested = false
    private var pauseRequested = false
    private var manualRetry = false
    private var captureGeneration = 0L

    init {
        scope.launch {
            while (true) {
                reconcile()
                if (foreground || session != null) {
                    withTimeoutOrNull(POLL_MS) { wake.receive() }
                } else {
                    wake.receive()
                }
            }
        }
    }

    fun androidPermissions(nearby: Boolean, camera: Boolean) {
        _status.update { it.copy(nearbyGranted = nearby, handsetCameraGranted = camera) }
        if (nearby && !_status.value.initialized) initialize()
        signal()
    }

    private fun initialize() {
        val error = datInitialization.ensureInitialized()
        if (error != null) {
            message("DAT initialization failed: $error")
            return
        }
        _status.update { it.copy(initialized = true, message = "DAT initialized.") }
        scope.launch {
            selector.activeDeviceFlow().collect {
                activeDevice = it
                if (it != null && _status.value.permission != DatPermission.GRANTED) refreshDatPermission()
                signal()
            }
        }
        scope.launch {
            Wearables.devices.collect { devices ->
                _status.update { it.copy(discovered = devices.size) }
                signal()
            }
        }
        scope.launch {
            Wearables.registrationState.collect { registration ->
                lastRegistration = registration
                _status.update { it.copy(registration = registration.name) }
                refreshDatPermission()
            }
        }
        scope.launch {
            Wearables.registrationErrorStream.collect { message(it.description) }
        }
    }

    fun register(activity: Activity) {
        if (_status.value.canRegister) Wearables.startRegistration(activity)
    }

    fun setForeground(value: Boolean) {
        foreground = value
        if (!value) {
            stopRequested = true
            invalidatePreview()
            if (_status.value.intent == CameraIntent.ACTIVE) {
                Log.i(TAG, "Activity backgrounded; releasing DAT camera")
            }
        } else {
            if (_status.value.intent == CameraIntent.ACTIVE) message("Returning to the DAT camera.")
            refreshDatPermission()
        }
        signal()
    }

    fun useMockHandsetCamera(enabled: Boolean) {
        mockUsesHandsetCamera = enabled
        signal()
    }

    fun refreshDatPermission() {
        permissionJob?.cancel()
        if (lastRegistration != RegistrationState.REGISTERED || activeDevice == null) {
            datPermission(DatPermission.UNKNOWN)
            return
        }
        datPermission(DatPermission.CHECKING)
        permissionJob = scope.launch {
            Wearables.checkPermissionStatus(Permission.CAMERA).fold(
                onSuccess = { permissionResult(it) },
                onFailure = { error, _ -> permissionError(error.description) },
            )
        }
    }

    fun onDatPermissionResult(result: PermissionStatus) {
        permissionJob?.cancel()
        permissionResult(result)
        message(if (result == PermissionStatus.Granted) "DAT camera permission granted."
            else "DAT camera permission denied.")
    }

    fun onDatPermissionError(reason: String) {
        permissionJob?.cancel()
        permissionError(reason)
    }

    private fun permissionResult(result: PermissionStatus) {
        datPermission(if (result == PermissionStatus.Granted) DatPermission.GRANTED else DatPermission.DENIED)
    }

    private fun permissionError(reason: String) {
        datPermission(DatPermission.ERROR)
        message("DAT camera permission: $reason")
    }

    private fun datPermission(value: DatPermission) {
        _status.update { it.copy(permission = value) }
        if (value != DatPermission.GRANTED) invalidatePreview()
        signal()
    }

    fun startOrResume() {
        val state = _status.value
        if (state.intent == CameraIntent.ACTIVE || !state.canStart) return
        recovery.reset()
        manualRetry = false
        interruption = ""
        _status.update { it.copy(intent = CameraIntent.ACTIVE, message = "Starting camera.") }
        signal()
    }

    fun pause() {
        if (_status.value.intent != CameraIntent.ACTIVE) return
        pauseRequested = true
        _status.update { it.copy(intent = CameraIntent.PAUSED, message = "Paused by user.") }
        invalidatePreview()
        signal()
    }

    fun stop() {
        stopRequested = true
        recovery.reset()
        manualRetry = false
        interruption = ""
        _status.update { it.copy(intent = CameraIntent.STOPPED, message = "Stopped by user.") }
        invalidatePreview()
        signal()
    }

    fun retry() {
        if (!manualRetry || _status.value.intent != CameraIntent.ACTIVE || !ready()) return
        recovery.reset()
        manualRetry = false
        stopRequested = true
        interruption = "Manual retry requested."
        message(interruption)
        signal()
    }

    /** Returns null when paused, disconnected, or beyond the age limit, even between UI updates. */
    fun latestValidFrame(): CameraFrame? {
        val current = session ?: return null
        val currentFeed = feed ?: return null
        if (!foreground || stopRequested || pauseRequested || manualRetry || !permissionsReady() ||
            _status.value.intent != CameraIntent.ACTIVE || current.stoppingAt != null ||
            current.handle.state.value != DeviceSessionState.STARTED ||
            currentFeed.stream.state.value != StreamState.STREAMING || currentFeed.failure != null
        ) return null
        return _preview.value?.takeIf { watch.canCapture(it.arrivedAtMs, now()) }
    }

    fun isCaptureFrameValid(frame: CameraFrame): Boolean =
        latestValidFrame()?.generation == frame.generation && watch.canCapture(frame.arrivedAtMs, now())

    private fun permissionsReady(): Boolean = _status.value.let {
        it.initialized && it.nearbyGranted && lastRegistration == RegistrationState.REGISTERED &&
            it.permission == DatPermission.GRANTED &&
            (!mockUsesHandsetCamera || it.handsetCameraGranted)
    }

    private fun ready() = foreground && permissionsReady() && activeDevice != null

    private suspend fun reconcile() {
        val time = now()
        val current = session
        val intent = _status.value.intent
        when {
            stopRequested || !foreground || !permissionsReady() || intent == CameraIntent.STOPPED -> {
                stopRequested = false
                pauseRequested = false
                stopSession()
            }
            pauseRequested || intent == CameraIntent.PAUSED -> {
                pauseRequested = false
                stopFeed()
            }
            current?.stoppingAt != null -> Unit
            manualRetry -> Unit
            current != null -> monitor(current, time)
            recovery.retryAt != null -> if (recovery.takeRetry(time)) {
                if (ready()) beginSession(time) else failed("No active DAT device.")
            }
            ready() -> beginSession(time)
            else -> failed("No active DAT device.")
        }
        if (current?.handle?.state?.value == DeviceSessionState.STOPPED &&
            (current.stoppingAt != null || intent == CameraIntent.PAUSED)
        ) {
            stopFeed()
            current.errors?.cancel()
            session = null
        }
        publish()
    }

    private fun beginSession(time: Long) {
        Wearables.createSession(selector).fold(
            onSuccess = { handle ->
                val current = Session(handle, time)
                session = current
                current.errors = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    handle.errors.collect {
                        current.lastError = it.description
                        signal()
                    }
                }
                Log.i(TAG, "Starting DAT session (recovery attempt ${recovery.attempts})")
                handle.start()
            },
            onFailure = { error, _ -> failed(error.description) },
        )
    }

    private suspend fun monitor(current: Session, time: Long) {
        val sessionState = current.handle.state.value
        if (sessionState == DeviceSessionState.PAUSED) {
            feed?.waitingSince = time
            invalidatePreview()
            return
        }
        if (sessionState == DeviceSessionState.STOPPED || sessionState == DeviceSessionState.STOPPING) {
            recover(current.lastError ?: "DAT session ended.")
            return
        }
        if (sessionState != DeviceSessionState.STARTED) {
            if (time - current.createdAt >= START_TIMEOUT_MS) {
                recover(current.lastError ?: "DAT session start timed out.")
            }
            return
        }

        val currentFeed = feed
        if (currentFeed == null) {
            beginFeed(current.handle, time)
            return
        }
        val streamState = currentFeed.stream.state.value
        when {
            currentFeed.failure != null -> recover(requireNotNull(currentFeed.failure))
            streamState == StreamState.PAUSED -> {
                currentFeed.waitingSince = time
                invalidatePreview()
            }
            streamState == StreamState.CLOSED ||
                (currentFeed.wasRunning && streamState == StreamState.STOPPED) ->
                recover(currentFeed.error ?: "DAT stream ended.")
            streamState == StreamState.STREAMING -> {
                currentFeed.wasRunning = true
                if (watch.status(time) == FrameFreshness.INACTIVE) watch.start(time)
                when {
                    watch.status(time) == FrameFreshness.STALE ->
                        recover("Frames stale: SDK stream is STREAMING with no new frames.")
                    latestValidFrame() != null -> markHealthy(time)
                    else -> {
                        healthySince = null
                        val lastDecodedAt = _preview.value?.arrivedAtMs ?: currentFeed.waitingSince
                        if (time - lastDecodedAt >= START_TIMEOUT_MS) {
                            recover("DAT frames arrived without decodable camera output.")
                        }
                    }
                }
            }
            time - currentFeed.waitingSince >= START_TIMEOUT_MS ->
                recover(currentFeed.error ?: "DAT stream start timed out.")
        }
    }

    private fun markHealthy(time: Long) {
        val since = healthySince ?: time.also {
            healthySince = it
            if (interruption.isEmpty()) {
                message("Live DAT camera.")
            } else if (!interruption.startsWith("Recovered")) {
                interruption = "Recovered: fresh frames from a new session."
                message(interruption)
            }
        }
        if (time - since >= STABLE_FEED_MS) recovery.reset()
    }

    private suspend fun beginFeed(handle: DeviceSession, time: Long) {
        val result = handle.addCamera(
            StreamConfiguration(videoQuality = VideoQuality.MEDIUM, frameRate = 15, compressVideo = true),
        )
        val camera = result.getOrNull()
        if (camera == null) {
            recover(result.errorOrNull()?.description ?: "Could not attach DAT camera.")
            return
        }
        val current = Feed(camera, time)
        feed = current
        current.worker = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            val frames = Channel<HevcFrame>(40)
            launch(start = CoroutineStart.UNDISPATCHED) {
                current.stream.errorStream.collect {
                    current.error = it.description
                    if (it == StreamError.PERMISSIONS_DENIED) datPermission(DatPermission.DENIED)
                    if (it == StreamError.CRITICAL_STREAM_ERROR) current.failure = it.description
                    signal()
                }
            }
            launch(Dispatchers.Default) {
                try {
                    decode(frames) { frame ->
                        withContext(Dispatchers.Main.immediate) {
                            if (feed === current && watch.canCapture(frame.arrivedAtMs, now()) &&
                                (_preview.value?.arrivedAtMs ?: Long.MIN_VALUE) <= frame.arrivedAtMs
                            ) {
                                if (_preview.value == null) {
                                    Log.i(TAG, "First decoded DAT frame: ${frame.bitmap.width}x${frame.bitmap.height}")
                                }
                                _preview.value = frame.copy(generation = captureGeneration)
                            }
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w(TAG, "Camera decoder failed", error)
                    withContext(Dispatchers.Main.immediate) {
                        current.failure = "Camera decoder failed: ${error.message}"
                        signal()
                    }
                }
            }
            current.stream.videoStream.collect { frame ->
                val arrived = now()
                if (!frame.isCompressed || !frame.buffer.hasRemaining() ||
                    frame.width <= 0 || frame.height <= 0
                ) return@collect
                if (!frame.isCodecConfig) {
                    if (current.lastPresentationTimeUs == frame.presentationTimeUs) return@collect
                    current.lastPresentationTimeUs = frame.presentationTimeUs
                    if (foreground && !pauseRequested && _status.value.intent == CameraIntent.ACTIVE &&
                        handle.state.value == DeviceSessionState.STARTED &&
                        current.stream.state.value == StreamState.STREAMING
                    ) {
                        if (watch.status(arrived) == FrameFreshness.INACTIVE) watch.start(arrived)
                        watch.arrived(arrived)
                    }
                }
                val bytes = ByteArray(frame.buffer.remaining())
                frame.buffer.duplicate().get(bytes)
                if (!frames.trySend(HevcFrame(
                        bytes, frame.width, frame.height, frame.presentationTimeUs, arrived,
                        frame.isCodecConfig,
                    )).isSuccess
                ) {
                    current.failure = "DAT camera decoder fell behind."
                    signal()
                }
            }
        }
        current.stream.start().onFailure { error, _ ->
            current.failure = error.description
            if (error == StreamError.PERMISSIONS_DENIED) datPermission(DatPermission.DENIED)
        }
    }

    private suspend fun decode(frames: Channel<HevcFrame>, emit: suspend (CameraFrame) -> Unit) {
        val first = frames.receive()
        HevcFrames(first.width, first.height).use { decoder ->
            decoder.enqueue(first, emit)
            while (true) {
                decoder.drain(emit)
                withTimeoutOrNull(15) { frames.receive() }?.let { decoder.enqueue(it, emit) }
            }
        }
    }

    private suspend fun recover(reason: String) {
        failed(reason)
        stopSession()
    }

    private fun failed(reason: String) {
        Log.i(TAG, reason)
        interruption = reason
        recovery.failed(now())
        manualRetry = recovery.exhausted
        message(reason)
    }

    private suspend fun stopFeed() {
        invalidatePreview()
        val current = feed ?: return
        feed = null
        current.worker?.cancel()
        current.camera.close()
        current.worker?.join()
    }

    private suspend fun stopSession() {
        val current = session
        stopFeed()
        if (current == null || current.stoppingAt != null) return
        current.stoppingAt = now()
        if (current.handle.state.value != DeviceSessionState.STOPPED) current.handle.stop()
        signal()
    }

    private fun invalidatePreview() {
        captureGeneration++
        watch.stop()
        _preview.value = null
        healthySince = null
    }

    private fun publish() {
        val current = session
        val time = now()
        val available = ready()
        val capturable = latestValidFrame() != null
        val freshness = watch.status(time)
        val device = activeDevice?.let { Wearables.devicesMetadata[it]?.value }
        val retryText = when {
            current?.stoppingAt?.let { time - it >= STOP_WARNING_MS } == true ->
                "Waiting for DAT to release the previous session."
            manualRetry -> "$interruption Automatic recovery exhausted. Restore the device and use Retry."
            recovery.retryAt != null ->
                "$interruption Retry ${recovery.attempts + 1}/${recovery.limit} scheduled."
            interruption.startsWith("Recovered") -> interruption
            recovery.attempts > 0 -> "$interruption Attempt ${recovery.attempts}/${recovery.limit}."
            else -> interruption
        }
        _status.update {
            it.copy(
                device = device?.let { metadata -> "${metadata.name} (${metadata.linkState})" }
                    ?: if (activeDevice == null) "No active device" else "Active device selected",
                hasActiveDevice = activeDevice != null,
                session = current?.handle?.state?.value?.name ?: "None",
                stream = feed?.stream?.state?.value?.name ?: "None",
                freshness = when {
                    interruption.startsWith("Frames stale") && feed == null &&
                        it.intent == CameraIntent.ACTIVE && foreground && permissionsReady() ->
                        FrameFreshness.STALE
                    freshness == FrameFreshness.FRESH && !capturable ->
                        if (_preview.value == null) FrameFreshness.WAITING else FrameFreshness.STALE
                    else -> freshness
                },
                canStart = available && current?.stoppingAt == null,
                canCapture = capturable,
                retryNeeded = manualRetry && it.intent == CameraIntent.ACTIVE,
                recovery = retryText,
                message = if (!foreground && it.intent == CameraIntent.ACTIVE) {
                    "Background: camera released. Return to resume."
                } else it.message,
            )
        }
    }

    private fun message(text: String) = _status.update { it.copy(message = text) }
    private fun signal() { wake.trySend(Unit) }

    fun close() {
        scope.cancel()
        invalidatePreview()
        try {
            feed?.camera?.close()
        } finally {
            session?.handle?.stop()
        }
    }
}
