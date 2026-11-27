package com.conzo.fieldcapture.wearable

import android.content.Context
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import com.meta.wearable.dat.mockdevice.MockDeviceKit
import com.meta.wearable.dat.mockdevice.api.GlassesModel
import com.meta.wearable.dat.mockdevice.api.MockDeviceKitConfig
import com.meta.wearable.dat.mockdevice.api.MockGlasses
import com.meta.wearable.dat.mockdevice.api.camera.CameraFacing
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal data class MockStatus(
    val enabled: Boolean = false,
    val paired: Boolean = false,
    val powered: Boolean = false,
    val rearCamera: Boolean = false,
    val message: String = "",
)

internal class MockControls(context: Context, private val dat: DatCamera) {
    private val kit by lazy { MockDeviceKit.getInstance(context) }
    private var glasses: MockGlasses? = null
    private val _state = MutableStateFlow(MockStatus())
    val state = _state.asStateFlow()

    fun enable() = perform {
        if (_state.value.enabled || !dat.status.value.initialized ||
            dat.status.value.intent != CameraIntent.STOPPED || dat.status.value.session != "None"
        ) return@perform
        kit.enable(MockDeviceKitConfig(initiallyRegistered = false))
        kit.simulateRegistrationOutcome(true)
        dat.useMockHandsetCamera(true)
        _state.update { it.copy(enabled = true, message = "Mock enabled. Register with DAT.") }
    }

    fun pair() = perform {
        if (!_state.value.enabled || glasses != null) return@perform
        kit.pairGlasses(GlassesModel.RAYBAN_META).fold(
            onSuccess = {
                glasses = it
                _state.update { state -> state.copy(paired = true, message = "Mock glasses paired.") }
            },
            onFailure = { error, _ -> message(error.description) },
        )
    }

    fun togglePower() = perform {
        val device = glasses ?: return@perform
        val powerOn = !_state.value.powered
        if (powerOn) {
            device.powerOn()
            device.unfold()
            device.don()
        } else {
            device.powerOff()
        }
        _state.update { it.copy(powered = powerOn) }
    }

    fun selectRearCamera() = perform {
        val device = glasses ?: return@perform
        if (!dat.status.value.handsetCameraGranted) {
            message("Android camera permission required for the mock feed.")
            return@perform
        }
        device.services.camera.setCameraFeed(CameraFacing.BACK)
        _state.update { it.copy(rearCamera = true, message = "Mock feed uses the phone rear camera.") }
    }

    fun configureCameraDenial() = perform {
        if (!_state.value.enabled) return@perform
        kit.permissions.set(Permission.CAMERA, PermissionStatus.Denied)
        kit.permissions.setRequestResult(Permission.CAMERA, PermissionStatus.Denied)
        dat.refreshDatPermission()
        message("The next DAT camera request will be denied.")
    }

    fun configureCameraGrant() = perform {
        if (!_state.value.enabled) return@perform
        kit.permissions.setRequestResult(Permission.CAMERA, PermissionStatus.Granted)
        message("The next DAT camera request will be granted.")
    }

    fun close() = perform {
        if (_state.value.enabled) kit.disable()
    }

    private fun perform(action: () -> Unit) {
        try {
            action()
        } catch (error: Exception) {
            message(error.message ?: "MockDeviceKit operation failed.")
        }
    }

    private fun message(text: String) = _state.update { it.copy(message = text) }
}
