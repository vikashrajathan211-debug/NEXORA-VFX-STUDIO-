package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import com.example.core.NexoraLogger
import com.example.core.NexoraMemoryManager
import com.example.data.ProjectRepository
import com.example.data.WorkspacePreferences
import com.example.data.db.NexoraDatabase
import com.example.engine.RenderEngine
import com.example.media.MediaManager

class AppContainer(application: Application) {
    val database: NexoraDatabase by lazy { NexoraDatabase.getInstance(application) }
    val projectRepository: ProjectRepository by lazy { ProjectRepository(application, database.nexoraDao()) }
    val workspacePreferences: WorkspacePreferences by lazy { WorkspacePreferences(application) }
    val mediaManager: MediaManager by lazy { MediaManager(application, projectRepository) }
    val renderEngine: RenderEngine by lazy { RenderEngine(application, projectRepository) }
}

class NexoraApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NexoraLogger.i("Core", "Nexora VFX Studio initialized (Android SDK ${android.os.Build.VERSION.SDK_INT})")
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            NexoraMemoryManager.trimCache(aggressive = level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        NexoraMemoryManager.trimCache(aggressive = true)
    }
}
