package me.kavishdevar.librepods.database.widget

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey
import me.kavishdevar.librepods.core.bluetooth.MacAddress

/**
 * Per-widget configuration for the device widget.
 *
 * All appearance columns have defaults so that widgets configured before these options existed
 * (database version 3) keep working after the automatic migration.
 */
@Entity
data class WidgetConfigEntity(
    @PrimaryKey
    val appWidgetId: Int,

    val macAddress: MacAddress,

    @ColumnInfo(defaultValue = "System")
    val theme: WidgetTheme = WidgetTheme.System,

    @ColumnInfo(defaultValue = "App")
    val colorSource: WidgetColorSource = WidgetColorSource.App,

    /** ARGB seed color, only used when [colorSource] is [WidgetColorSource.Custom]. */
    @ColumnInfo(defaultValue = "-16742145") // 0xFF0088FF
    val customColor: Int = DEFAULT_CUSTOM_COLOR,

    /** Background opacity in percent (0..100). */
    @ColumnInfo(defaultValue = "100")
    val backgroundOpacity: Int = 100,

    /** Corner radius in dp, or [SYSTEM_CORNER_RADIUS] to follow the launcher's widget radius. */
    @ColumnInfo(defaultValue = "-1")
    val cornerRadius: Int = SYSTEM_CORNER_RADIUS,

    @ColumnInfo(defaultValue = "Labels")
    val buttonContent: WidgetButtonContent = WidgetButtonContent.Labels,

    @ColumnInfo(defaultValue = "1")
    val showBattery: Boolean = true,

    @ColumnInfo(defaultValue = "1")
    val showConversationAwareness: Boolean = true,

    @ColumnInfo(defaultValue = "1")
    val showDisconnect: Boolean = true,
) {
    companion object {
        const val SYSTEM_CORNER_RADIUS = -1
        const val DEFAULT_CUSTOM_COLOR = 0xFF0088FF.toInt()
    }
}

enum class WidgetTheme {
    System,
    Light,
    Dark
}

enum class WidgetColorSource {
    /** Follow the app's own appearance settings (default, wallpaper or custom accent). */
    App,
    /** Material You colors extracted from the wallpaper. */
    Wallpaper,
    /** A palette generated from [WidgetConfigEntity.customColor]. */
    Custom
}

enum class WidgetButtonContent {
    Labels,
    Icons
}
