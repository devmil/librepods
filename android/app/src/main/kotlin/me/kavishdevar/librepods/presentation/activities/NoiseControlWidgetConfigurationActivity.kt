package me.kavishdevar.librepods.presentation.activities

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.IBinder
import android.util.Log
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.LibrePodsApplication
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.core.bluetooth.MacAddress
import me.kavishdevar.librepods.core.devices.AppleDevice
import me.kavishdevar.librepods.core.devices.ConnectionState
import me.kavishdevar.librepods.core.devices.Device
import me.kavishdevar.librepods.data.app.Design
import me.kavishdevar.librepods.data.app.NightTheme
import me.kavishdevar.librepods.database.app.AppSettingsEntity
import me.kavishdevar.librepods.database.widget.WidgetButtonContent
import me.kavishdevar.librepods.database.widget.WidgetColorSource
import me.kavishdevar.librepods.database.widget.WidgetConfigEntity
import me.kavishdevar.librepods.database.widget.WidgetTheme
import me.kavishdevar.librepods.presentation.components.primitives.StyledButton
import me.kavishdevar.librepods.presentation.components.primitives.StyledList
import me.kavishdevar.librepods.presentation.components.primitives.StyledScaffold
import me.kavishdevar.librepods.presentation.components.primitives.StyledSlider
import me.kavishdevar.librepods.presentation.components.primitives.styledListItem
import me.kavishdevar.librepods.presentation.components.primitives.styledToggle
import me.kavishdevar.librepods.presentation.design.LibrePodsTheme
import me.kavishdevar.librepods.presentation.icons.LocalIcons
import me.kavishdevar.librepods.presentation.widgets.DeviceWidgetContent
import me.kavishdevar.librepods.presentation.widgets.DeviceWidgetData
import me.kavishdevar.librepods.presentation.widgets.DeviceWidgetDataLoader.toWidgetInfo
import me.kavishdevar.librepods.presentation.widgets.DeviceWidgetPreviewData
import me.kavishdevar.librepods.presentation.widgets.DeviceWidgetUpdater
import me.kavishdevar.librepods.presentation.widgets.WidgetContentState
import me.kavishdevar.librepods.services.LibrePodsService
import kotlin.math.roundToInt

private const val TAG = "WidgetConfiguration"

private val PlaceholderMac = MacAddress("00:00:00:00:00:00")

/** Seed colors offered for [WidgetColorSource.Custom]. */
private val CustomColorPresets = listOf(
    Color(0xFF0088FF),
    Color(0xFF4CAF50),
    Color(0xFF8BC34A),
    Color(0xFFFFB300),
    Color(0xFFFF7043),
    Color(0xFFE91E63),
    Color(0xFF9C27B0),
    Color(0xFF607D8B),
)

private enum class PreviewSize(val label: String, val height: Dp) {
    Small("1×", 72.dp),
    Medium("2×", 150.dp),
    Large("3×", 230.dp),
}

class NoiseControlWidgetConfigurationActivity: ComponentActivity() {
    private var service by mutableStateOf<LibrePodsService?>(null)
    private var bound = false

    private val serviceConnection = object: ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = (binder as LibrePodsService.LocalBinder).getService()
            bound = true
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            bound = false
        }
    }

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    val appDataRepository by lazy { (application as LibrePodsApplication).appDataRepository }
    val widgetConfigRepository by lazy { (application as LibrePodsApplication).widgetConfigRepository }

    override fun onStart() {
        Intent(this, LibrePodsService::class.java).also { intent ->
            bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
        }
        super.onStart()
    }

    override fun onStop() {
        if (bound) {
            unbindService(serviceConnection)
            bound = false
        }
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setResult(RESULT_CANCELED)

        appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        )

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }

        setContent {
            val settings by appDataRepository.settings.collectAsState()

            val darkTheme = when (settings.nightMode) {
                NightTheme.Dark -> true
                NightTheme.Light -> false
                NightTheme.System -> isSystemInDarkTheme()
            }

            LibrePodsTheme(
                design = Design(
                    system = settings.designSystem,
                    iconStyle = settings.iconStyle
                ),
                darkTheme = darkTheme
            ) {
                // null until the stored config (if any) has been loaded
                var draft by remember { mutableStateOf<WidgetConfigEntity?>(null) }
                var hasPickedDevice by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()

                LaunchedEffect(appWidgetId) {
                    val stored = widgetConfigRepository.getWidgetConfig(appWidgetId)
                    hasPickedDevice = stored != null
                    draft = stored ?: WidgetConfigEntity(appWidgetId = appWidgetId, macAddress = PlaceholderMac)
                }

                val currentService = service
                val devices = currentService?.devices?.collectAsState()?.value.orEmpty()

                // preselect the only/connected device for new widgets
                LaunchedEffect(devices, draft == null) {
                    val config = draft ?: return@LaunchedEffect
                    if (!hasPickedDevice && devices.isNotEmpty()) {
                        val suggested = devices.values.firstOrNull { it.connectionState.value == ConnectionState.CONNECTED }
                            ?: devices.values.first()
                        draft = config.copy(macAddress = suggested.macAddress)
                        hasPickedDevice = true
                    }
                }

                draft?.let { config ->
                    WidgetConfigurationContent(
                        config = config,
                        appSettings = settings,
                        devices = devices,
                        serviceAvailable = currentService != null,
                        hasPickedDevice = hasPickedDevice,
                        onConfigChange = { draft = it },
                        onDevicePicked = { mac ->
                            draft = config.copy(macAddress = mac)
                            hasPickedDevice = true
                        },
                        onDoneClicked = {
                            scope.launch {
                                widgetConfigRepository.saveWidgetConfig(config)
                                DeviceWidgetUpdater.requestUpdate(this@NoiseControlWidgetConfigurationActivity)
                                setResult(
                                    RESULT_OK,
                                    Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                                )
                                finish()
                            }
                        },
                        onCancelClicked = { finish() }
                    )
                }
            }
        }
    }
}

@Composable
private fun WidgetConfigurationContent(
    config: WidgetConfigEntity,
    appSettings: AppSettingsEntity,
    devices: Map<MacAddress, Device<*, *, *>>,
    serviceAvailable: Boolean,
    hasPickedDevice: Boolean,
    onConfigChange: (WidgetConfigEntity) -> Unit,
    onDevicePicked: (MacAddress) -> Unit,
    onDoneClicked: () -> Unit,
    onCancelClicked: () -> Unit,
) {
    StyledScaffold(
        title = stringResource(R.string.configure_widget),
        navigateBack = null
    ) { topPadding, bottomPadding ->
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.size(topPadding))

            // live preview, rendered with the real widget code
            val selectedDevice = devices[config.macAddress] as? AppleDevice
            val deviceState = selectedDevice?.state?.collectAsState()?.value
            val deviceMetadata = selectedDevice?.metadata?.collectAsState()?.value
            val deviceConnection = selectedDevice?.connectionState?.collectAsState()?.value
            val previewDevice = remember(selectedDevice, deviceState, deviceMetadata, deviceConnection) {
                selectedDevice?.toWidgetInfo()?.takeIf { it.isConnected } ?: DeviceWidgetPreviewData.sampleDevice()
            }
            val previewData = DeviceWidgetData(
                appWidgetId = config.appWidgetId,
                config = config,
                appSettings = appSettings,
                content = WidgetContentState.Ready(previewDevice),
            )
            var previewSize by remember { mutableStateOf(PreviewSize.Medium) }

            Text(
                text = stringResource(R.string.widget_preview),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 4.dp)
            )
            WidgetPreview(data = previewData, height = previewSize.height)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                PreviewSize.entries.forEachIndexed { index, size ->
                    SegmentedButton(
                        selected = previewSize == size,
                        onClick = { previewSize = size },
                        shape = SegmentedButtonDefaults.itemShape(index, PreviewSize.entries.size),
                    ) { Text(size.label) }
                }
            }
            Text(
                text = stringResource(R.string.widget_layout_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            // device
            if (!serviceAvailable) {
                Text(
                    text = "Service not available. Please ensure LibrePods is running and try again.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            } else if (devices.isEmpty()) {
                Text(
                    text = "No devices found. Please ensure a compatible device is paired with your phone and try again.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            } else {
                StyledList(title = stringResource(R.string.widget_device)) {
                    devices.forEach { (macAddress, device) ->
                        val metadata by device.metadata.collectAsState()
                        val picked = hasPickedDevice && config.macAddress == macAddress

                        styledListItem(
                            contentText = metadata.name,
                            supportingText = macAddress.value,
                            leadingContent = {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(
                                            if (picked) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.secondaryContainer,
                                            MaterialShapes.Circle.normalized().toShape()
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = LocalIcons.current.fromName(metadata.iconName) ?: LocalIcons.current.Headphones,
                                        contentDescription = null,
                                        modifier = Modifier.size(28.dp),
                                        tint = if (picked) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            },
                            onClick = { onDevicePicked(macAddress) },
                            selected = picked
                        )
                    }
                }
            }

            // theme
            StyledList(title = stringResource(R.string.widget_theme)) {
                styledListItem(
                    contentText = stringResource(R.string.system),
                    selected = config.theme == WidgetTheme.System,
                    onClick = { onConfigChange(config.copy(theme = WidgetTheme.System)) },
                )
                styledListItem(
                    contentText = stringResource(R.string.light),
                    selected = config.theme == WidgetTheme.Light,
                    onClick = { onConfigChange(config.copy(theme = WidgetTheme.Light)) },
                )
                styledListItem(
                    contentText = stringResource(R.string.dark),
                    selected = config.theme == WidgetTheme.Dark,
                    onClick = { onConfigChange(config.copy(theme = WidgetTheme.Dark)) },
                )
            }

            // colors
            StyledList(title = stringResource(R.string.widget_colors)) {
                styledListItem(
                    contentText = stringResource(R.string.widget_color_app),
                    selected = config.colorSource == WidgetColorSource.App,
                    onClick = { onConfigChange(config.copy(colorSource = WidgetColorSource.App)) },
                )
                styledListItem(
                    contentText = stringResource(R.string.widget_color_wallpaper),
                    selected = config.colorSource == WidgetColorSource.Wallpaper,
                    onClick = { onConfigChange(config.copy(colorSource = WidgetColorSource.Wallpaper)) },
                )
                styledListItem(
                    contentText = stringResource(R.string.widget_color_custom),
                    selected = config.colorSource == WidgetColorSource.Custom,
                    onClick = { onConfigChange(config.copy(colorSource = WidgetColorSource.Custom)) },
                )
            }

            if (config.colorSource == WidgetColorSource.Custom) {
                ColorSwatches(
                    selected = config.customColor,
                    onSelected = { onConfigChange(config.copy(customColor = it)) }
                )
            }

            StyledSlider(
                label = stringResource(R.string.widget_background_opacity),
                value = config.backgroundOpacity.toFloat(),
                onValueChange = { onConfigChange(config.copy(backgroundOpacity = it.roundToInt().coerceIn(0, 100))) },
                valueRange = 0f..100f,
                startLabel = "0%",
                endLabel = "100%",
                independent = true,
            )

            // corner radius
            val useSystemRadius = config.cornerRadius == WidgetConfigEntity.SYSTEM_CORNER_RADIUS
            StyledList(title = stringResource(R.string.widget_corner_radius)) {
                styledToggle(
                    label = stringResource(R.string.widget_corner_radius_system),
                    checked = useSystemRadius,
                    onCheckedChange = { checked ->
                        onConfigChange(config.copy(cornerRadius = if (checked) WidgetConfigEntity.SYSTEM_CORNER_RADIUS else 24))
                    }
                )
            }
            if (!useSystemRadius) {
                StyledSlider(
                    label = "${config.cornerRadius} dp",
                    value = config.cornerRadius.toFloat(),
                    onValueChange = { onConfigChange(config.copy(cornerRadius = it.roundToInt().coerceIn(0, 40))) },
                    valueRange = 0f..40f,
                    startLabel = "0",
                    endLabel = "40",
                    independent = true,
                )
            }

            // content
            StyledList(title = stringResource(R.string.widget_content)) {
                styledToggle(
                    label = stringResource(R.string.widget_show_battery),
                    checked = config.showBattery,
                    onCheckedChange = { onConfigChange(config.copy(showBattery = it)) }
                )
                styledToggle(
                    label = stringResource(R.string.widget_show_conversation_awareness),
                    checked = config.showConversationAwareness,
                    onCheckedChange = { onConfigChange(config.copy(showConversationAwareness = it)) }
                )
                styledToggle(
                    label = stringResource(R.string.widget_show_disconnect),
                    checked = config.showDisconnect,
                    onCheckedChange = { onConfigChange(config.copy(showDisconnect = it)) }
                )
            }

            StyledList(
                title = stringResource(R.string.widget_button_style),
                description = stringResource(R.string.widget_button_style_description)
            ) {
                styledListItem(
                    contentText = stringResource(R.string.widget_button_labels),
                    selected = config.buttonContent == WidgetButtonContent.Labels,
                    onClick = { onConfigChange(config.copy(buttonContent = WidgetButtonContent.Labels)) },
                )
                styledListItem(
                    contentText = stringResource(R.string.widget_button_icons),
                    selected = config.buttonContent == WidgetButtonContent.Icons,
                    onClick = { onConfigChange(config.copy(buttonContent = WidgetButtonContent.Icons)) },
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StyledButton(
                    modifier = Modifier.weight(1f),
                    onClick = onCancelClicked
                ) {
                    Text(text = stringResource(R.string.widget_cancel), style = MaterialTheme.typography.bodyMedium)
                }
                // Without a picked device the widget follows the first connected device.
                StyledButton(
                    modifier = Modifier.weight(1f),
                    onClick = onDoneClicked
                ) {
                    Text(text = stringResource(R.string.widget_done), style = MaterialTheme.typography.bodyMedium)
                }
            }

            Spacer(modifier = Modifier.size(bottomPadding))
        }
    }
}

@Composable
private fun ColorSwatches(selected: Int, onSelected: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        CustomColorPresets.forEach { color ->
            val isSelected = color.toArgb() == selected
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(color)
                    .then(
                        if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier
                    )
                    .clickable { onSelected(color.toArgb()) }
            )
        }
    }
}

/**
 * Renders the actual widget composable through [GlanceRemoteViews], so the preview matches the
 * home screen exactly. A colorful backdrop makes the background opacity visible.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
@Composable
private fun WidgetPreview(data: DeviceWidgetData, height: Dp) {
    val context = LocalContext.current
    val backdrop = Brush.linearGradient(
        listOf(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.tertiary,
            MaterialTheme.colorScheme.secondary,
        )
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(backdrop)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        val size = DpSize(maxWidth, height)
        var remoteViews by remember { mutableStateOf<RemoteViews?>(null) }

        LaunchedEffect(data, size) {
            remoteViews = try {
                GlanceRemoteViews().compose(context = context, size = size) {
                    DeviceWidgetContent(data)
                }.remoteViews
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't render widget preview", e)
                null
            }
        }

        Box(modifier = Modifier.fillMaxWidth().height(height)) {
            AndroidView(
                factory = { FrameLayout(it) },
                update = { frame ->
                    val views = remoteViews ?: return@AndroidView
                    try {
                        frame.removeAllViews()
                        frame.addView(views.apply(frame.context, frame))
                    } catch (e: Exception) {
                        Log.w(TAG, "Couldn't apply widget preview", e)
                    }
                },
                modifier = Modifier.matchParentSize()
            )
            // the preview is for looking only; don't let taps reach the widget's actions
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
            )
        }
    }
}
