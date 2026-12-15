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

import android.content.Context
import me.kavishdevar.librepods.LibrePodsApplication
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.devices.AirPodsModel
import me.kavishdevar.librepods.core.devices.Battery
import me.kavishdevar.librepods.core.devices.BatteryComponent
import me.kavishdevar.librepods.core.devices.BatterySource
import me.kavishdevar.librepods.core.devices.BatteryStatus
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.database.widget.WidgetConfigEntity

/** Sample content for the widget picker preview and the configuration screen. */
object DeviceWidgetPreviewData {
    private val sampleMac = MacAddress("00:00:00:00:00:00")

    fun sampleDevice(): WidgetDeviceInfo = WidgetDeviceInfo(
        macAddress = sampleMac,
        name = "AirPods Pro",
        model = AirPodsModel.AIRPODS_PRO_3,
        connectionState = ConnectionState.CONNECTED,
        battery = setOf(
            Battery(BatteryComponent.LEFT, 91, BatteryStatus.NOT_CHARGING, BatterySource.AACP, 0L),
            Battery(BatteryComponent.RIGHT, 91, BatteryStatus.NOT_CHARGING, BatterySource.AACP, 0L),
            Battery(BatteryComponent.CASE, 15, BatteryStatus.CHARGING, BatterySource.AACP, 0L),
        ),
        listeningModes = listOf(ListeningMode.TRANSPARENCY, ListeningMode.ADAPTIVE, ListeningMode.NOISE_CANCELLATION),
        currentMode = ListeningMode.TRANSPARENCY,
        conversationAwareness = true,
    )

    fun create(
        context: Context,
        config: WidgetConfigEntity = WidgetConfigEntity(appWidgetId = 0, macAddress = sampleMac),
        device: WidgetDeviceInfo = sampleDevice(),
    ): DeviceWidgetData {
        val app = context.applicationContext as LibrePodsApplication
        return DeviceWidgetData(
            appWidgetId = config.appWidgetId,
            config = config,
            appSettings = app.appDataRepository.settings.value,
            content = WidgetContentState.Ready(device),
        )
    }
}
