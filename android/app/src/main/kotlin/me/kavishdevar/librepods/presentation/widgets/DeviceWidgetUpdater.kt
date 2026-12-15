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
import android.os.Build
import android.util.Log
import androidx.core.content.edit
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

private const val TAG = "DeviceWidgetUpdater"

/**
 * Pushes device state changes to the device widgets.
 *
 * Requests are debounced, because a single user action (or a burst of BLE adverts) usually
 * changes several values in quick succession.
 */
object DeviceWidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val requests = MutableSharedFlow<Context>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private val _refreshTicks = MutableStateFlow(0L)

    /** Incremented on every update, so running widget sessions know to reload their data. */
    val refreshTicks: StateFlow<Long> = _refreshTicks.asStateFlow()

    init {
        scope.launch {
            requests.debounce(250.milliseconds).collect { context ->
                _refreshTicks.update { it + 1 }
                try {
                    DeviceWidget().updateAll(context)
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to update device widgets", e)
                }
            }
        }
    }

    fun requestUpdate(context: Context) {
        requests.tryEmit(context.applicationContext)
    }

    /**
     * Publishes a generated preview for the launcher's widget picker (Android 15+). The platform
     * rate-limits this call, so it only runs once per app version.
     */
    fun publishPickerPreview(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val appContext = context.applicationContext

        scope.launch {
            try {
                val prefs = appContext.getSharedPreferences("device_widget", Context.MODE_PRIVATE)
                val versionCode = appContext.packageManager
                    .getPackageInfo(appContext.packageName, 0)
                    .longVersionCode
                if (prefs.getLong("preview_version", -1L) == versionCode) return@launch

                val result = GlanceAppWidgetManager(appContext).setWidgetPreviews(NoiseControlWidget::class)
                if (result == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS) {
                    prefs.edit { putLong("preview_version", versionCode) }
                } else {
                    Log.i(TAG, "Widget picker preview not published (result $result)")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to publish widget picker preview", e)
            }
        }
    }
}
