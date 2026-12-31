package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.WorkspaceLayoutPreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nexoraPrefs: DataStore<Preferences> by preferencesDataStore(name = "nexora_workspace_prefs")

data class WorkspaceUiPrefs(
    val showMediaPanel: Boolean = true,
    val showInspectorPanel: Boolean = true,
    val showTimelinePanel: Boolean = true,
    val mediaPanelWidthDp: Float = 196f,
    val inspectorPanelWidthDp: Float = 216f,
    val timelineHeightFraction: Float = 0.42f,
    val snapEnabled: Boolean = true,
    val showSafeGuides: Boolean = false,
    val autosaveEnabled: Boolean = true,
    val activeLayoutName: String = "Default VFX",
)

class WorkspacePreferences(private val context: Context) {

    private object Keys {
        val SHOW_MEDIA = booleanPreferencesKey("show_media")
        val SHOW_INSPECTOR = booleanPreferencesKey("show_inspector")
        val SHOW_TIMELINE = booleanPreferencesKey("show_timeline")
        val MEDIA_WIDTH = floatPreferencesKey("media_width_dp")
        val INSPECTOR_WIDTH = floatPreferencesKey("inspector_width_dp")
        val TIMELINE_FRACTION = floatPreferencesKey("timeline_fraction")
        val SNAP_ENABLED = booleanPreferencesKey("snap_enabled")
        val SAFE_GUIDES = booleanPreferencesKey("safe_guides")
        val AUTOSAVE = booleanPreferencesKey("autosave_enabled")
        val LAYOUT_NAME = stringPreferencesKey("active_layout_name")
    }

    val prefsFlow: Flow<WorkspaceUiPrefs> = context.nexoraPrefs.data.map { p ->
        WorkspaceUiPrefs(
            showMediaPanel = p[Keys.SHOW_MEDIA] ?: true,
            showInspectorPanel = p[Keys.SHOW_INSPECTOR] ?: true,
            showTimelinePanel = p[Keys.SHOW_TIMELINE] ?: true,
            mediaPanelWidthDp = (p[Keys.MEDIA_WIDTH] ?: 196f).coerceIn(136f, 340f),
            inspectorPanelWidthDp = (p[Keys.INSPECTOR_WIDTH] ?: 216f).coerceIn(150f, 360f),
            timelineHeightFraction = (p[Keys.TIMELINE_FRACTION] ?: 0.42f).coerceIn(0.24f, 0.65f),
            snapEnabled = p[Keys.SNAP_ENABLED] ?: true,
            showSafeGuides = p[Keys.SAFE_GUIDES] ?: false,
            autosaveEnabled = p[Keys.AUTOSAVE] ?: true,
            activeLayoutName = p[Keys.LAYOUT_NAME] ?: "Default VFX",
        )
    }

    suspend fun saveLayoutState(layout: WorkspaceLayoutPreset) {
        context.nexoraPrefs.edit { p ->
            p[Keys.SHOW_MEDIA] = layout.showMediaPanel
            p[Keys.SHOW_INSPECTOR] = layout.showInspectorPanel
            p[Keys.SHOW_TIMELINE] = layout.showTimelinePanel
            p[Keys.MEDIA_WIDTH] = layout.mediaPanelWidthDp.coerceIn(136f, 340f)
            p[Keys.INSPECTOR_WIDTH] = layout.inspectorPanelWidthDp.coerceIn(150f, 360f)
            p[Keys.TIMELINE_FRACTION] = layout.timelineHeightFraction.coerceIn(0.24f, 0.65f)
            p[Keys.LAYOUT_NAME] = layout.name
        }
    }

    suspend fun setToggle(
        showMedia: Boolean? = null,
        showInspector: Boolean? = null,
        showTimeline: Boolean? = null,
        snapEnabled: Boolean? = null,
        safeGuides: Boolean? = null,
        autosaveEnabled: Boolean? = null,
    ) {
        context.nexoraPrefs.edit { p ->
            showMedia?.let { p[Keys.SHOW_MEDIA] = it }
            showInspector?.let { p[Keys.SHOW_INSPECTOR] = it }
            showTimeline?.let { p[Keys.SHOW_TIMELINE] = it }
            snapEnabled?.let { p[Keys.SNAP_ENABLED] = it }
            safeGuides?.let { p[Keys.SAFE_GUIDES] = it }
            autosaveEnabled?.let { p[Keys.AUTOSAVE] = it }
        }
    }

    suspend fun setPanelDimensions(
        mediaWidthDp: Float? = null,
        inspectorWidthDp: Float? = null,
        timelineFraction: Float? = null,
    ) {
        context.nexoraPrefs.edit { p ->
            mediaWidthDp?.let { p[Keys.MEDIA_WIDTH] = it.coerceIn(136f, 340f) }
            inspectorWidthDp?.let { p[Keys.INSPECTOR_WIDTH] = it.coerceIn(150f, 360f) }
            timelineFraction?.let { p[Keys.TIMELINE_FRACTION] = it.coerceIn(0.24f, 0.65f) }
        }
    }
}
