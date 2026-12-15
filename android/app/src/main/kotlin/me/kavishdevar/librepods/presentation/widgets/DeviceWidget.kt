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

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.Switch
import androidx.glance.appwidget.SwitchDefaults
import androidx.glance.appwidget.action.actionStartService
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.core.devices.AirPodsSpecs
import me.kavishdevar.librepods.core.devices.Battery
import me.kavishdevar.librepods.core.devices.BatteryComponent
import me.kavishdevar.librepods.core.devices.BatteryStatus
import me.kavishdevar.librepods.core.devices.DeviceComponent
import me.kavishdevar.librepods.data.app.IconStyle
import me.kavishdevar.librepods.data.app.LibrePodsIntents
import me.kavishdevar.librepods.database.widget.WidgetButtonContent
import me.kavishdevar.librepods.database.widget.WidgetConfigEntity
import me.kavishdevar.librepods.presentation.activities.MainActivity
import me.kavishdevar.librepods.presentation.icons.AppleIcons
import me.kavishdevar.librepods.presentation.icons.IconSet
import me.kavishdevar.librepods.presentation.icons.MaterialIcons
import me.kavishdevar.librepods.services.LibrePodsService
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/**
 * Per-device widget with battery, listening mode, Conversation Awareness and a disconnect button,
 * following the design discussed in https://github.com/librepods-org/librepods/issues/673.
 *
 * The layout adapts to the widget size: a one-row widget shows a condensed single-line header
 * (name and battery) above the listening mode buttons, larger widgets use the full header and add
 * Conversation Awareness and the disconnect button as space allows. When the device is
 * disconnected, the connect button is shown next to the header if it doesn't fit below it.
 */
class DeviceWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        val initial = DeviceWidgetDataLoader.load(context, appWidgetId)

        provideContent {
            val refresh by DeviceWidgetUpdater.refreshTicks.collectAsState()
            var data by remember { mutableStateOf(initial) }

            LaunchedEffect(refresh) {
                data = DeviceWidgetDataLoader.load(context, appWidgetId)
            }

            val size = LocalSize.current
            LaunchedEffect(size) {
                Log.d(TAG, "widget $appWidgetId rendered for ${size.width} x ${size.height}")
            }

            DeviceWidgetContent(data)
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideContent {
            DeviceWidgetContent(DeviceWidgetPreviewData.create(context))
        }
    }
}

private const val TAG = "DeviceWidget"

private object Dimens {
    val PaddingH = 14.dp
    val PaddingV = 12.dp
    val PaddingVCompact = 8.dp
    /** Widgets lower than this use the reduced vertical padding. */
    val CompactThreshold = 110.dp
    val HeaderHeight = 44.dp
    val HeaderGap = 10.dp
    val CompactHeaderHeight = 18.dp
    val CompactHeaderGap = 4.dp
    val ModesMinHeight = 40.dp
    val CompactModesMinHeight = 24.dp
    val ModesMaxHeight = 52.dp
    val ModesGap = 3.dp
    val ToggleHeight = 40.dp
    val ToggleGap = 4.dp
    val ActionHeight = 34.dp
    val ActionGap = 6.dp
    val BatteryIcon = 16.dp
    val CompactBatteryIcon = 14.dp
    val MinLabelButtonWidth = 60.dp
    val MinLabelButtonHeight = 36.dp
}

private enum class HeaderStyle { None, Compact, Full }

/** Which rows fit into the current widget size. */
private data class WidgetLayout(
    val header: HeaderStyle,
    val showModes: Boolean,
    val modesHeight: Dp,
    val showToggle: Boolean,
    val showAction: Boolean,
    /** The action button sits next to the header instead of below it. */
    val actionInline: Boolean,
)

private fun verticalPadding(size: DpSize): Dp =
    if (size.height < Dimens.CompactThreshold) Dimens.PaddingVCompact else Dimens.PaddingV

private fun planLayout(
    size: DpSize,
    hasModes: Boolean,
    wantsToggle: Boolean,
    wantsAction: Boolean,
): WidgetLayout {
    val available = size.height - verticalPadding(size) * 2

    if (!hasModes) {
        val stacked = available >= Dimens.HeaderHeight + Dimens.ActionGap + Dimens.ActionHeight
        val header = if (stacked || available >= Dimens.HeaderHeight) HeaderStyle.Full else HeaderStyle.Compact
        return WidgetLayout(
            header = header,
            showModes = false,
            modesHeight = 0.dp,
            showToggle = false,
            showAction = wantsAction,
            actionInline = wantsAction && !stacked,
        )
    }

    val header = when {
        available >= Dimens.HeaderHeight + Dimens.HeaderGap + Dimens.ModesMinHeight -> HeaderStyle.Full
        available >= Dimens.CompactHeaderHeight + Dimens.CompactHeaderGap + Dimens.CompactModesMinHeight -> HeaderStyle.Compact
        else -> HeaderStyle.None
    }
    var rest = available - when (header) {
        HeaderStyle.Full -> Dimens.HeaderHeight + Dimens.HeaderGap
        HeaderStyle.Compact -> Dimens.CompactHeaderHeight + Dimens.CompactHeaderGap
        HeaderStyle.None -> 0.dp
    }

    val full = header == HeaderStyle.Full
    val showToggle = full && wantsToggle && rest - Dimens.ModesMinHeight >= Dimens.ToggleHeight + Dimens.ToggleGap
    if (showToggle) rest -= Dimens.ToggleHeight + Dimens.ToggleGap

    val showAction = full && wantsAction && rest - Dimens.ModesMinHeight >= Dimens.ActionHeight + Dimens.ActionGap
    if (showAction) rest -= Dimens.ActionHeight + Dimens.ActionGap

    // Leftover space goes to the buttons (fills the remaining height in small widgets).
    val modesHeight = if (full) rest.coerceAtMost(Dimens.ModesMaxHeight) else rest.coerceAtLeast(24.dp)

    return WidgetLayout(header, true, modesHeight, showToggle, showAction, actionInline = false)
}

@Composable
fun DeviceWidgetContent(data: DeviceWidgetData) {
    val context = LocalContext.current
    val colors = remember(data.config, data.appSettings) {
        resolveWidgetColors(context, data.config, data.appSettings)
    }

    val openApp = actionStartActivity(
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    )

    val radiusModifier = if (data.config.cornerRadius == WidgetConfigEntity.SYSTEM_CORNER_RADIUS) {
        GlanceModifier.cornerRadius(android.R.dimen.system_app_widget_background_radius)
    } else {
        GlanceModifier.cornerRadius(data.config.cornerRadius.dp)
    }

    val size = LocalSize.current

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .then(radiusModifier)
            .background(colors.background)
            .clickable(openApp)
            .padding(horizontal = Dimens.PaddingH, vertical = verticalPadding(size)),
        contentAlignment = Alignment.CenterStart
    ) {
        when (val content = data.content) {
            is WidgetContentState.Ready -> ReadyContent(data, content.device, colors)
            is WidgetContentState.ServiceNotRunning -> MessageContent(
                title = content.deviceName ?: context.getString(R.string.app_name),
                message = context.getString(R.string.widget_service_not_running),
                colors = colors
            )
            WidgetContentState.NoDevice -> MessageContent(
                title = context.getString(R.string.app_name),
                message = context.getString(R.string.widget_no_device),
                colors = colors
            )
        }
    }
}

@Composable
private fun MessageContent(title: String, message: String, colors: WidgetColors) {
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Text(
            text = title,
            maxLines = 1,
            style = TextStyle(color = colors.onBackground, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        )
        Text(
            text = message,
            maxLines = 2,
            style = TextStyle(color = colors.onBackgroundVariant, fontSize = 13.sp)
        )
    }
}

@Composable
private fun ReadyContent(data: DeviceWidgetData, device: WidgetDeviceInfo, colors: WidgetColors) {
    val context = LocalContext.current
    val size = LocalSize.current
    val config = data.config

    val hasModes = device.isConnected && device.listeningModes.isNotEmpty()
    val layout = planLayout(
        size = size,
        hasModes = hasModes,
        wantsToggle = config.showConversationAwareness && device.isConnected && device.conversationAwareness != null,
        // when disconnected the action row holds the "Connect" button, which is always offered
        wantsAction = if (device.isConnected) config.showDisconnect else true,
    )

    val actionButton: @Composable () -> Unit = {
        if (device.isConnected) {
            PillButton(
                text = context.getString(R.string.disconnect),
                icon = R.drawable.ic_link_off,
                filled = false,
                action = serviceAction(context, LibrePodsIntents.ACTION_DISCONNECT, data.appWidgetId, device) {},
                colors = colors
            )
        } else {
            PillButton(
                text = context.getString(R.string.connect),
                icon = null,
                filled = true,
                action = serviceAction(context, LibrePodsIntents.ACTION_CONNECT, data.appWidgetId, device) {},
                colors = colors
            )
        }
    }

    Column(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (layout.actionInline) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = GlanceModifier.defaultWeight()) {
                    if (layout.header == HeaderStyle.Full) {
                        Header(device, config, data, colors)
                    } else {
                        CompactHeader(device, config, data, colors)
                    }
                }
                Spacer(GlanceModifier.width(8.dp))
                actionButton()
            }
        } else {
            when (layout.header) {
                HeaderStyle.Full -> Header(device, config, data, colors)
                HeaderStyle.Compact -> CompactHeader(device, config, data, colors)
                HeaderStyle.None -> Unit
            }
        }

        if (layout.showModes) {
            when (layout.header) {
                HeaderStyle.Full -> Spacer(GlanceModifier.height(Dimens.HeaderGap))
                HeaderStyle.Compact -> Spacer(GlanceModifier.height(Dimens.CompactHeaderGap))
                HeaderStyle.None -> Unit
            }
            // Small widgets let the buttons take whatever height is left: some launchers (HyperOS)
            // report a smaller size than the widget is actually drawn at.
            ListeningModeButtons(
                modifier = if (layout.header == HeaderStyle.Full) {
                    GlanceModifier.height(layout.modesHeight)
                } else {
                    GlanceModifier.defaultWeight()
                },
                appWidgetId = data.appWidgetId,
                device = device,
                buttonContent = config.buttonContent,
                height = layout.modesHeight,
                availableWidth = size.width - Dimens.PaddingH * 2,
                colors = colors
            )
        }

        if (layout.showToggle && device.conversationAwareness != null) {
            Spacer(GlanceModifier.height(Dimens.ToggleGap))
            ConversationAwarenessRow(data.appWidgetId, device, device.conversationAwareness, colors)
        }

        if (layout.showAction && !layout.actionInline) {
            Spacer(GlanceModifier.height(Dimens.ActionGap))
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                horizontalAlignment = Alignment.End
            ) {
                actionButton()
            }
        }
    }
}

@Composable
private fun Header(
    device: WidgetDeviceInfo,
    config: WidgetConfigEntity,
    data: DeviceWidgetData,
    colors: WidgetColors
) {
    val context = LocalContext.current
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Text(
            text = device.name,
            maxLines = 1,
            style = TextStyle(color = colors.onBackground, fontSize = 18.sp, fontWeight = FontWeight.Medium)
        )
        Spacer(GlanceModifier.height(2.dp))

        val batteryItems = if (config.showBattery) batteryItems(device) else emptyList()
        if (batteryItems.isNotEmpty()) {
            BatteryRow(batteryItems, data, colors)
        } else if (!device.isConnected) {
            Text(
                text = context.getString(R.string.not_connected),
                maxLines = 1,
                style = TextStyle(color = colors.onBackgroundVariant, fontSize = 13.sp)
            )
        }
    }
}

/** Single-line header for small widgets: name and battery next to each other. */
@Composable
private fun CompactHeader(
    device: WidgetDeviceInfo,
    config: WidgetConfigEntity,
    data: DeviceWidgetData,
    colors: WidgetColors
) {
    val context = LocalContext.current
    Row(
        modifier = GlanceModifier.fillMaxWidth().height(Dimens.CompactHeaderHeight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = device.name,
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(color = colors.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
        )

        val batteryItems = if (config.showBattery) batteryItems(device) else emptyList()
        if (batteryItems.isNotEmpty()) {
            Spacer(GlanceModifier.width(8.dp))
            BatteryRow(batteryItems, data, colors, compact = true)
        } else if (!device.isConnected) {
            Spacer(GlanceModifier.width(8.dp))
            Text(
                text = context.getString(R.string.not_connected),
                maxLines = 1,
                style = TextStyle(color = colors.onBackgroundVariant, fontSize = 12.sp)
            )
        }
    }
}

private data class BatteryItem(
    val iconName: String,
    val level: Int,
    val status: BatteryStatus,
    val label: String,
)

private fun batteryItems(device: WidgetDeviceInfo): List<BatteryItem> {
    val spec = AirPodsSpecs.getSpec(device.model)
    fun iconOf(type: DeviceComponent, fallback: String) = spec.components.find { it.type == type }?.iconName ?: fallback

    val battery = device.battery
    fun find(component: BatteryComponent): Battery? = battery.find { it.component == component && it.level > 0 }

    val left = find(BatteryComponent.LEFT)
    val right = find(BatteryComponent.RIGHT)
    val case = find(BatteryComponent.CASE)
    val headset = find(BatteryComponent.HEADSET)

    return buildList {
        if (headset != null && left == null && right == null) {
            add(BatteryItem(iconOf(DeviceComponent.HEADSET, "AirPodsMax"), headset.level, headset.status, "Headset"))
            return@buildList
        }

        if (left != null && right != null &&
            (left.level - right.level).absoluteValue < 5 && left.status == right.status
        ) {
            add(BatteryItem(spec.genericIconName, minOf(left.level, right.level), left.status, "AirPods"))
        } else {
            left?.let { add(BatteryItem(iconOf(DeviceComponent.LEFT, "AirPodsPro3Left"), it.level, it.status, "Left")) }
            right?.let { add(BatteryItem(iconOf(DeviceComponent.RIGHT, "AirPodsPro3Right"), it.level, it.status, "Right")) }
        }

        case?.let {
            add(BatteryItem(iconOf(DeviceComponent.CASE, "AirPodsPro3Case") + "Fill", it.level, it.status, "Case"))
        }
    }
}

@Composable
private fun BatteryRow(
    items: List<BatteryItem>,
    data: DeviceWidgetData,
    colors: WidgetColors,
    compact: Boolean = false,
) {
    val context = LocalContext.current
    val icons: IconSet = if (data.appSettings.iconStyle == IconStyle.Apple) AppleIcons else MaterialIcons
    val density = context.resources.displayMetrics.density
    val iconSize = if (compact) Dimens.CompactBatteryIcon else Dimens.BatteryIcon
    val iconPx = (iconSize.value * density).roundToInt()
    val tint = ColorFilter.tint(colors.onBackgroundVariant)

    // Glance rows hold at most 10 children, so every battery item gets its own row.
    Row(verticalAlignment = Alignment.CenterVertically) {
        items.forEachIndexed { index, item ->
            if (index > 0) Spacer(GlanceModifier.width(if (compact) 8.dp else 10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                icons.fromName(item.iconName)?.let { vector ->
                    val bitmap = VectorBitmaps.get(vector, iconPx)
                    Image(
                        provider = ImageProvider(bitmap),
                        contentDescription = item.label,
                        colorFilter = tint,
                        modifier = GlanceModifier
                            .height(iconSize)
                            .width((bitmap.width / density).dp)
                    )
                    Spacer(GlanceModifier.width(2.dp))
                }

                val charging = item.status == BatteryStatus.CHARGING || item.status == BatteryStatus.OPTIMIZED_CHARGING
                val statusIcon = when (item.status) {
                    BatteryStatus.CHARGING, BatteryStatus.OPTIMIZED_CHARGING -> icons.BoltCircle
                    BatteryStatus.NOT_CHARGING -> icons.Circle
                    BatteryStatus.UNKNOWN, BatteryStatus.DISCONNECTED -> icons.CircleDotted
                }
                Image(
                    provider = ImageProvider(VectorBitmaps.get(statusIcon, iconPx)),
                    contentDescription = if (charging) "Charging" else null,
                    colorFilter = tint,
                    modifier = GlanceModifier.size(if (compact) 12.dp else 14.dp)
                )
                Spacer(GlanceModifier.width(if (compact) 2.dp else 3.dp))
                Text(
                    text = "${item.level}%",
                    maxLines = 1,
                    style = TextStyle(color = colors.onBackgroundVariant, fontSize = if (compact) 12.sp else 14.sp)
                )
            }
        }
    }
}

@Composable
private fun ListeningModeButtons(
    modifier: GlanceModifier,
    appWidgetId: Int,
    device: WidgetDeviceInfo,
    buttonContent: WidgetButtonContent,
    height: Dp,
    availableWidth: Dp,
    colors: WidgetColors,
) {
    val context = LocalContext.current
    val modes = device.listeningModes
    val buttonWidth = (availableWidth - Dimens.ModesGap * (modes.size - 1)) / modes.size
    // Labels may wrap to two lines, which needs some height; short widgets fall back to icons.
    val showIcons = buttonContent == WidgetButtonContent.Icons ||
        buttonWidth < Dimens.MinLabelButtonWidth ||
        height < Dimens.MinLabelButtonHeight
    val iconSize = (height - 8.dp).coerceIn(18.dp, 30.dp)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        modes.forEachIndexed { index, mode ->
            if (index > 0) Spacer(GlanceModifier.width(Dimens.ModesGap))

            val selected = device.currentMode == mode
            val shape = when {
                selected || modes.size == 1 -> R.drawable.widget_segment_pill
                index == 0 -> R.drawable.widget_segment_start
                index == modes.lastIndex -> R.drawable.widget_segment_end
                else -> R.drawable.widget_segment_middle
            }
            val label = context.getString(mode.label)

            ModeButton(
                label = label,
                icon = mode.icon,
                showIcon = showIcons,
                iconSize = iconSize,
                selected = selected,
                shape = shape,
                action = serviceAction(context, LibrePodsIntents.ACTION_SET_ANC_MODE, appWidgetId, device, "mode/${mode.value}") {
                    putExtra(LibrePodsIntents.Extras.ANC_MODE, mode.value)
                },
                colors = colors
            )
        }
    }
}

@Composable
private fun RowScope.ModeButton(
    label: String,
    icon: Int,
    showIcon: Boolean,
    iconSize: Dp,
    selected: Boolean,
    shape: Int,
    action: Action,
    colors: WidgetColors,
) {
    val container = if (selected) colors.selected else colors.unselected
    val content = if (selected) colors.onSelected else colors.onUnselected

    Box(
        modifier = GlanceModifier
            .defaultWeight()
            .fillMaxHeight()
            .background(ImageProvider(shape), colorFilter = ColorFilter.tint(container))
            .clickable(action)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        if (showIcon) {
            Image(
                provider = ImageProvider(icon),
                contentDescription = label,
                colorFilter = ColorFilter.tint(content),
                modifier = GlanceModifier.size(iconSize)
            )
        } else {
            Text(
                text = label,
                maxLines = 2,
                modifier = GlanceModifier.padding(horizontal = 6.dp),
                style = TextStyle(
                    color = content,
                    fontSize = 13.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            )
        }
    }
}

@Composable
private fun ColumnScope.ConversationAwarenessRow(
    appWidgetId: Int,
    device: WidgetDeviceInfo,
    enabled: Boolean,
    colors: WidgetColors,
) {
    val context = LocalContext.current
    Switch(
        checked = enabled,
        onCheckedChange = serviceAction(
            context,
            LibrePodsIntents.ACTION_SET_CONVERSATION_AWARENESS,
            appWidgetId,
            device,
            "ca/${!enabled}"
        ) {
            putExtra(LibrePodsIntents.Extras.ENABLED, !enabled)
        },
        text = context.getString(R.string.conversation_awareness),
        style = TextStyle(color = colors.onBackground, fontSize = 15.sp),
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.onSelected,
            uncheckedThumbColor = colors.outline,
            checkedTrackColor = colors.selected,
            uncheckedTrackColor = colors.unselected,
        ),
        modifier = GlanceModifier.fillMaxWidth().height(Dimens.ToggleHeight)
    )
}

@Composable
private fun PillButton(
    text: String,
    icon: Int?,
    filled: Boolean,
    action: Action,
    colors: WidgetColors,
) {
    val content = if (filled) colors.onSelected else colors.onBackground
    val background = if (filled) {
        GlanceModifier.background(ImageProvider(R.drawable.widget_segment_pill), colorFilter = ColorFilter.tint(colors.selected))
    } else {
        GlanceModifier.background(ImageProvider(R.drawable.widget_outline_pill), colorFilter = ColorFilter.tint(colors.outline))
    }

    Row(
        modifier = GlanceModifier
            .height(Dimens.ActionHeight)
            .then(background)
            .clickable(action)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Image(
                provider = ImageProvider(icon),
                contentDescription = null,
                colorFilter = ColorFilter.tint(content),
                modifier = GlanceModifier.size(16.dp)
            )
            Spacer(GlanceModifier.width(6.dp))
        }
        Text(
            text = text,
            maxLines = 1,
            style = TextStyle(color = content, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        )
    }
}

/**
 * Builds an action that sends [action] to [LibrePodsService].
 *
 * Every intent gets a unique data URI, otherwise the pending intents of the different buttons
 * would be considered equal and collapse onto each other's extras.
 */
private fun serviceAction(
    context: Context,
    action: String,
    appWidgetId: Int,
    device: WidgetDeviceInfo,
    discriminator: String = action.substringAfterLast('.'),
    extras: Intent.() -> Unit,
): Action {
    val intent = Intent(context, LibrePodsService::class.java).apply {
        this.action = action
        data = "librepods-widget://$appWidgetId/${device.macAddress.value}/$discriminator".toUri()
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        putExtra(LibrePodsIntents.Extras.MAC_ADDRESS, device.macAddress.value)
        extras()
    }
    return actionStartService(intent, isForegroundService = true)
}
