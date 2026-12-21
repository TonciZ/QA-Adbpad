package jp.kaleidot725.adbpad.domain.repository

import com.malinskiy.adam.request.device.ListDevicesRequest
import jp.kaleidot725.adbpad.domain.model.device.Device
import jp.kaleidot725.adbpad.domain.model.device.DeviceState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DeviceRepositoryImpl(
    private val deviceSettingsRepository: DeviceSettingsRepository,
    private val adbClientProvider: AdbClientProvider,
    private val settingRepository: SettingRepository,
) : DeviceRepository {
    private val selectionLock = Mutex()
    private var selection: DeviceSelection? = null
    private val selectedDevice = MutableStateFlow<Device?>(null)

    private suspend fun currentSelection(): DeviceSelection =
        selection ?: DeviceSelection(settingRepository.getSelectedDeviceSerial()).also { selection = it }

    override suspend fun commandSerial(): String? =
        selectionLock.withLock {
            currentSelection().serial ?: selectedDevice.value?.serial
        }

    override suspend fun selectDevice(device: Device?): Boolean =
        selectionLock.withLock {
            selection = DeviceSelection(device?.serial)
            selectedDevice.value = device
            settingRepository.updateSelectedDeviceSerial(device?.serial)
        }

    override suspend fun remapSelection(
        previous: String,
        replacement: String?,
    ): Boolean =
        selectionLock.withLock {
            val current = currentSelection()
            if (current.serial != previous) return@withLock true
            if (!settingRepository.updateSelectedDeviceSerial(replacement)) return@withLock false
            if (replacement != null) {
                selection = DeviceSelection(replacement)
                selectedDevice.value = null
            }
            true
        }

    override fun getSelectedDeviceFlow(): Flow<Device?> = selectedDevice.asStateFlow()

    override suspend fun updateDevices(): List<Device> {
        val rawDevices = adbClientProvider.client().execute(request = ListDevicesRequest())
        val devices =
            rawDevices.map { rawDevice ->
                val tempDevice = Device(rawDevice.serial, "", rawDevice.state.convert())
                val deviceSettings = deviceSettingsRepository.getDeviceSettings(tempDevice)
                tempDevice.copy(name = deviceSettings.customName.orEmpty())
            }
        selectionLock.withLock {
            selectedDevice.value = currentSelection().resolve(devices)
        }
        return devices
    }

    private fun com.malinskiy.adam.request.device.DeviceState.convert(): DeviceState =
        when (this) {
            com.malinskiy.adam.request.device.DeviceState.OFFLINE -> DeviceState.OFFLINE
            com.malinskiy.adam.request.device.DeviceState.BOOTLOADER -> DeviceState.BOOTLOADER
            com.malinskiy.adam.request.device.DeviceState.DEVICE -> DeviceState.DEVICE
            com.malinskiy.adam.request.device.DeviceState.HOST -> DeviceState.HOST
            com.malinskiy.adam.request.device.DeviceState.RECOVERY -> DeviceState.RECOVERY
            com.malinskiy.adam.request.device.DeviceState.RESCUE -> DeviceState.RESCUE
            com.malinskiy.adam.request.device.DeviceState.SIDELOAD -> DeviceState.SIDELOAD
            com.malinskiy.adam.request.device.DeviceState.UNAUTHORIZED -> DeviceState.UNAUTHORIZED
            com.malinskiy.adam.request.device.DeviceState.AUTHORIZING -> DeviceState.AUTHORIZING
            com.malinskiy.adam.request.device.DeviceState.CONNECTING -> DeviceState.CONNECTING
            com.malinskiy.adam.request.device.DeviceState.UNKNOWN -> DeviceState.UNKNOWN
        }
}

internal class DeviceSelection(
    serial: String?,
) {
    var serial: String? = serial
        private set

    fun resolve(devices: List<Device>): Device? {
        if (serial != null) return devices.find { it.serial == serial }
        val ready = devices.firstOrNull { it.state == DeviceState.DEVICE }
        serial = ready?.serial
        return ready ?: devices.firstOrNull()
    }
}
