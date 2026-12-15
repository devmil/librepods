/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package me.kavishdevar.librepods.presentation.widgets

import android.annotation.SuppressLint
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import me.kavishdevar.librepods.LibrePodsApplication
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.billing.BillingManager
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.bluetooth.aacp.types.ControlCommandIdentifier
import me.kavishdevar.librepods.core.devices.AirPodsModel
import me.kavishdevar.librepods.core.devices.AirPodsSpecs
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.core.devices.BaseCapability
import me.kavishdevar.librepods.core.devices.Battery
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.core.devices.Device
import me.kavishdevar.librepods.database.app.AppSettingsEntity
import me.kavishdevar.librepods.database.widget.WidgetConfigEntity
import me.kavishdevar.librepods.services.LibrePodsService

enum class ListeningMode(
    /** Value of [ControlCommandIdentifier.LISTENING_MODE]. */
    val value: Int,
    @StringRes val label: Int,
    @DrawableRes val icon: Int,
) {
    OFF(1, R.string.off, R.drawable.ic_listening_mode_off),
    TRANSPARENCY(3, R.string.transparency, R.drawable.ic_transparency),
    ADAPTIVE(4, R.string.adaptive, R.drawable.ic_adaptive),
    NOISE_CANCELLATION(2, R.string.noise_cancellation, R.drawable.ic_noise_cancellation);

    companion object {
        fun fromValue(value: Int?): ListeningMode? = entries.firstOrNull { it.value == value }
    }
}

/** Everything the widget shows about one device, captured at render time. */
data class WidgetDeviceInfo(
    val macAddress: MacAddress,
    val name: String,
    val model: AirPodsModel,
    val connectionState: ConnectionState,
    val battery: Set<Battery>,
    /** Listening modes the device offers, in display order. Empty if the device has none. */
    val listeningModes: List<ListeningMode>,
    val currentMode: ListeningMode?,
    /** `null` when Conversation Awareness isn't available (unsupported or not unlocked). */
    val conversationAwareness: Boolean?,
) {
    val isConnected: Boolean get() = connectionState == ConnectionState.CONNECTED
}

sealed interface WidgetContentState {
    /** The LibrePods service isn't running, so there is no live device state. */
    data class ServiceNotRunning(val deviceName: String?) : WidgetContentState

    /** No (supported) device could be found for this widget. */
    data object NoDevice : WidgetContentState

    data class Ready(val device: WidgetDeviceInfo) : WidgetContentState
}

data class DeviceWidgetData(
    val appWidgetId: Int,
    val config: WidgetConfigEntity,
    val appSettings: AppSettingsEntity,
    val content: WidgetContentState,
)

object DeviceWidgetDataLoader {
    suspend fun load(context: Context, appWidgetId: Int): DeviceWidgetData {
        val app = context.applicationContext as LibrePodsApplication
        val storedConfig = app.widgetConfigRepository.getWidgetConfig(appWidgetId)
        val appSettings = app.appDataRepository.settings.value
        val devices = LibrePodsService.instance.value?.devices?.value

        val content = when {
            devices == null -> {
                val cachedName = storedConfig?.let { config ->
                    runCatching { app.appleRepository.load(config.macAddress)?.metadata?.name }.getOrNull()
                }?.takeIf { it.isNotBlank() }
                WidgetContentState.ServiceNotRunning(cachedName)
            }

            else -> {
                val device = storedConfig?.macAddress?.let { devices[it] } ?: pickFallbackDevice(devices)
                (device as? AppleDevice)?.let { WidgetContentState.Ready(it.toWidgetInfo()) }
                    ?: WidgetContentState.NoDevice
            }
        }

        val config = storedConfig ?: WidgetConfigEntity(
            appWidgetId = appWidgetId,
            macAddress = (content as? WidgetContentState.Ready)?.device?.macAddress ?: MacAddress("00:00:00:00:00:00")
        )

        return DeviceWidgetData(
            appWidgetId = appWidgetId,
            config = config,
            appSettings = appSettings,
            content = content,
        )
    }

    /** Used by widgets that were placed without (or before) choosing a device. */
    private fun pickFallbackDevice(devices: Map<MacAddress, Device<*, *, *>>): Device<*, *, *>? {
        val apple = devices.values.filterIsInstance<AppleDevice>()
        return apple.firstOrNull { it.connectionState.value == ConnectionState.CONNECTED }
            ?: apple.firstOrNull { it.connectionState.value == ConnectionState.AVAILABLE }
            ?: apple.firstOrNull { it.state.value.battery.isNotEmpty() }
            ?: apple.firstOrNull()
    }

    @SuppressLint("MissingPermission")
    fun AppleDevice.toWidgetInfo(): WidgetDeviceInfo {
        val state = state.value
        val metadata = metadata.value
        val capabilities = AirPodsSpecs.getSpec(metadata.model).baseCapabilities

        val modes = buildList {
            if (BaseCapability.LISTENING_MODE !in capabilities) return@buildList
            if (state.controlStates[ControlCommandIdentifier.ALLOW_OFF_OPTION]?.getOrNull(0)?.toInt() == 1) add(ListeningMode.OFF)
            add(ListeningMode.TRANSPARENCY)
            if (BaseCapability.ADAPTIVE_AUDIO in capabilities) add(ListeningMode.ADAPTIVE)
            add(ListeningMode.NOISE_CANCELLATION)
        }

        val currentMode = ListeningMode.fromValue(
            state.controlStates[ControlCommandIdentifier.LISTENING_MODE]?.getOrNull(0)?.toInt()
        )

        val isPremium = runCatching { BillingManager.provider.isPremium.value }.getOrDefault(false)
        val conversationAwareness = if (BaseCapability.CONVERSATION_AWARENESS in capabilities && isPremium) {
            state.controlStates[ControlCommandIdentifier.CONVERSATION_DETECT_CONFIG]?.getOrNull(0)?.toInt() == 1
        } else null

        return WidgetDeviceInfo(
            macAddress = macAddress,
            name = metadata.name.ifBlank { bluetoothDevice.name ?: macAddress.value },
            model = metadata.model,
            connectionState = connectionState.value,
            battery = state.battery,
            listeningModes = modes,
            currentMode = currentMode,
            conversationAwareness = conversationAwareness,
        )
    }
}
