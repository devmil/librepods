package me.kavishdevar.librepods.repository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.database.widget.WidgetConfigDao
import me.kavishdevar.librepods.database.widget.WidgetConfigEntity

class WidgetConfigRepository(
    private val widgetConfigDao: WidgetConfigDao
) {
    private val _widgetConfigs = MutableStateFlow<List<WidgetConfigEntity>>(emptyList())
    val widgetConfigs: StateFlow<List<WidgetConfigEntity>> = _widgetConfigs.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        scope.launch {
            val stored = widgetConfigDao.getAll()
            // keep anything written before the initial load finished
            _widgetConfigs.update { current ->
                val currentIds = current.map { it.appWidgetId }.toSet()
                current + stored.filter { it.appWidgetId !in currentIds }
            }
        }
    }

    /**
     * Returns the configuration of a widget. Falls back to the database because the in-memory list
     * is loaded asynchronously and may still be empty right after the process started (which is
     * exactly when a widget update tends to happen).
     */
    suspend fun getWidgetConfig(appWidgetId: Int): WidgetConfigEntity? =
        _widgetConfigs.value.find { it.appWidgetId == appWidgetId }
            ?: widgetConfigDao.getWidgetById(appWidgetId)

    fun setWidgetConfig(widgetConfig: WidgetConfigEntity) {
        _widgetConfigs.update { configs ->
            if (configs.any { it.appWidgetId == widgetConfig.appWidgetId }) {
                configs.map { if (it.appWidgetId == widgetConfig.appWidgetId) widgetConfig else it }
            } else {
                configs + widgetConfig
            }
        }

        scope.launch {
            widgetConfigDao.upsert(widgetConfig)
        }
    }

    suspend fun saveWidgetConfig(widgetConfig: WidgetConfigEntity) {
        setWidgetConfig(widgetConfig)
        widgetConfigDao.upsert(widgetConfig)
    }

    fun deleteWidgetConfigs(appWidgetIds: List<Int>) {
        if (appWidgetIds.isEmpty()) return
        _widgetConfigs.update { configs -> configs.filter { it.appWidgetId !in appWidgetIds } }

        scope.launch {
            widgetConfigDao.deleteByIds(appWidgetIds)
        }
    }
}
