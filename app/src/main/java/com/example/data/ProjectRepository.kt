package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.core.AspectRatioPreset
import com.example.core.NexoraLogger
import com.example.core.ProjectModel
import com.example.core.ProjectSummary
import com.example.core.ProjectType
import com.example.core.ResolutionPreset
import com.example.core.WorkspaceLayoutPreset
import java.io.FileOutputStream
import com.example.data.db.NexoraDao
import com.example.data.db.ProjectEntity
import com.example.data.db.WorkspaceLayoutEntity
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class ProjectRepository(
    private val context: Context,
    private val dao: NexoraDao,
) {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val projectAdapter = moshi.adapter(ProjectModel::class.java).indent("  ")

    val projectsRootDir: File
        get() = File(context.filesDir, "NexoraProjects").apply { if (!exists()) mkdirs() }

    val recentProjects: Flow<List<ProjectSummary>> = dao.observeAllProjects().map { list ->
        list.map { entity ->
            val parsedType = runCatching { ProjectType.valueOf(entity.projectType) }.getOrDefault(ProjectType.VIDEO_EDIT)
            ProjectSummary(
                id = entity.id,
                name = entity.name,
                updatedAtMs = entity.updatedAtMs,
                width = entity.width,
                height = entity.height,
                fps = entity.fps,
                aspectRatio = entity.aspectRatio,
                clipCount = entity.clipCount,
                assetCount = entity.assetCount,
                hasRecoverySnapshot = !entity.recoveryJson.isNullOrBlank(),
                projectType = parsedType,
                durationMs = entity.durationMs,
                fileSizeBytes = entity.fileSizeBytes,
                thumbnailPath = entity.thumbnailPath,
                folderPath = entity.folderPath,
            )
        }
    }

    val savedLayouts: Flow<List<WorkspaceLayoutPreset>> = dao.observeLayouts().map { custom ->
        val mappedCustom = custom.filter { !it.isBuiltIn }.map {
            WorkspaceLayoutPreset(
                id = it.id,
                name = it.name,
                showMediaPanel = it.showMediaPanel,
                showInspectorPanel = it.showInspectorPanel,
                showTimelinePanel = it.showTimelinePanel,
                mediaPanelWidthDp = it.mediaPanelWidthDp,
                inspectorPanelWidthDp = it.inspectorPanelWidthDp,
                timelineHeightFraction = it.timelineHeightFraction,
                isBuiltIn = false,
            )
        }
        WorkspaceLayoutPreset.BUILT_INS + mappedCustom
    }

    fun ensureProjectFolders(projectId: String): File {
        val dir = File(projectsRootDir, projectId)
        File(dir, "media").mkdirs()
        File(dir, "cache/thumbs").mkdirs()
        File(dir, "exports").mkdirs()
        return dir
    }

    fun getExportDir(projectId: String): File = File(ensureProjectFolders(projectId), "exports")

    fun getThumbCacheDir(projectId: String): File = File(ensureProjectFolders(projectId), "cache/thumbs")

    fun serialize(project: ProjectModel): String = projectAdapter.toJson(project)

    fun deserialize(json: String): ProjectModel? = runCatching {
        projectAdapter.fromJson(json)
    }.onFailure {
        NexoraLogger.e("ProjectRepo", "Failed to deserialize project JSON", it)
    }.getOrNull()

    suspend fun loadInitialOrCreateDefault(): Pair<ProjectModel, ProjectModel?> = withContext(Dispatchers.IO) {
        val latest = dao.getMostRecentProject()
        if (latest != null) {
            val saved = deserialize(latest.projectJson)
            val recovery = latest.recoveryJson?.let { deserialize(it) }
            if (saved != null) {
                NexoraLogger.i("ProjectRepo", "Loaded project '${saved.name}' (${saved.clips.size} clips)")
                return@withContext saved to recovery
            }
        }
        val created = createProjectInternal("Nexora Sequence 01")
        NexoraLogger.i("ProjectRepo", "Initialized default project '${created.name}'")
        created to null
    }

    suspend fun createNewProject(
        name: String,
        baseProject: ProjectModel = ProjectModel(),
    ): ProjectModel = withContext(Dispatchers.IO) {
        createProjectInternal(name.trim().ifBlank { "Untitled Sequence" }, baseProject)
    }

    private suspend fun createProjectInternal(
        name: String,
        template: ProjectModel = ProjectModel(),
    ): ProjectModel {
        val id = UUID.randomUUID().toString()
        val folder = ensureProjectFolders(id)
        val now = System.currentTimeMillis()
        val project = template.copy(
            id = id,
            name = name,
            folderPath = folder.absolutePath,
            createdAtMs = now,
            updatedAtMs = now,
        )
        saveProject(project, clearRecovery = true)
        return project
    }

    suspend fun saveProject(project: ProjectModel, clearRecovery: Boolean = true): ProjectModel = withContext(Dispatchers.IO) {
        val folder = ensureProjectFolders(project.id)
        val now = System.currentTimeMillis()
        val stamped = project.copy(folderPath = folder.absolutePath, updatedAtMs = now)
        val json = serialize(stamped)
        File(folder, "project.nxvfx").writeText(json)
        if (clearRecovery) {
            File(folder, "recovery.nxvfx").delete()
        }
        val sizeBytes = calculateFolderSizeBytes(folder)
        val existingRecovery = if (clearRecovery) null else dao.getProjectById(stamped.id)?.recoveryJson
        val existingRecoveryTs = if (clearRecovery) null else dao.getProjectById(stamped.id)?.recoveryTimestampMs
        dao.upsertProject(
            ProjectEntity(
                id = stamped.id,
                name = stamped.name,
                updatedAtMs = now,
                createdAtMs = stamped.createdAtMs,
                width = stamped.settings.width,
                height = stamped.settings.height,
                fps = stamped.settings.fps,
                aspectRatio = stamped.settings.aspectRatio.label,
                clipCount = stamped.clips.size,
                assetCount = stamped.assets.size,
                folderPath = folder.absolutePath,
                projectJson = json,
                recoveryJson = existingRecovery,
                recoveryTimestampMs = existingRecoveryTs,
                projectType = stamped.projectType.name,
                durationMs = if (stamped.projectType == ProjectType.IMAGE_EDIT) 0L else stamped.clips.maxOfOrNull { it.timelineEndMs } ?: 0L,
                fileSizeBytes = sizeBytes,
                thumbnailPath = stamped.thumbnailPath,
            )
        )
        NexoraLogger.d("ProjectRepo", "Saved project '${stamped.name}' to disk & Room")
        stamped
    }

    suspend fun duplicateProject(projectId: String): ProjectModel? = withContext(Dispatchers.IO) {
        val entity = dao.getProjectById(projectId) ?: return@withContext null
        val source = deserialize(entity.projectJson) ?: return@withContext null
        saveAs(source, "${source.name} Copy")
    }

    suspend fun saveProjectThumbnail(projectId: String, bitmap: Bitmap): String? = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(ensureProjectFolders(projectId), "cache/project_thumb.png")
            FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
            file.absolutePath
        }.getOrNull()
    }

    fun calculateFolderSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    suspend fun saveAs(source: ProjectModel, newName: String): ProjectModel = withContext(Dispatchers.IO) {
        val cleanName = newName.trim().ifBlank { "${source.name} Copy" }
        val newId = UUID.randomUUID().toString()
        val folder = ensureProjectFolders(newId)
        val now = System.currentTimeMillis()
        val copy = source.copy(
            id = newId,
            name = cleanName,
            folderPath = folder.absolutePath,
            createdAtMs = now,
            updatedAtMs = now,
        )
        saveProject(copy, clearRecovery = true)
    }

    suspend fun openProject(id: String): Pair<ProjectModel, ProjectModel?>? = withContext(Dispatchers.IO) {
        val entity = dao.getProjectById(id) ?: return@withContext null
        val saved = deserialize(entity.projectJson) ?: return@withContext null
        val recovery = entity.recoveryJson?.let { deserialize(it) }
        NexoraLogger.i("ProjectRepo", "Opened project '${saved.name}'")
        saved to recovery
    }

    suspend fun renameProject(id: String, newName: String): ProjectModel? = withContext(Dispatchers.IO) {
        val entity = dao.getProjectById(id) ?: return@withContext null
        val project = deserialize(entity.projectJson) ?: return@withContext null
        val clean = newName.trim().ifBlank { return@withContext project }
        val updated = project.copy(name = clean, updatedAtMs = System.currentTimeMillis())
        val json = serialize(updated)
        File(ensureProjectFolders(id), "project.nxvfx").writeText(json)
        dao.renameProject(id, clean, updated.updatedAtMs, json)
        NexoraLogger.i("ProjectRepo", "Renamed project $id -> '$clean'")
        updated
    }

    suspend fun deleteProject(id: String) = withContext(Dispatchers.IO) {
        dao.deleteProjectById(id)
        File(projectsRootDir, id).deleteRecursively()
        NexoraLogger.i("ProjectRepo", "Deleted project $id and folder")
    }

    suspend fun saveAutosaveRecovery(project: ProjectModel) = withContext(Dispatchers.IO) {
        val folder = ensureProjectFolders(project.id)
        val json = serialize(project)
        val now = System.currentTimeMillis()
        runCatching {
            File(folder, "recovery.nxvfx").writeText(json)
            dao.saveRecoverySnapshot(project.id, json, now)
            NexoraLogger.d("Autosave", "Saved recovery snapshot for '${project.name}'")
        }.onFailure {
            NexoraLogger.w("Autosave", "Recovery snapshot failed", it)
        }
    }

    suspend fun clearRecovery(projectId: String) = withContext(Dispatchers.IO) {
        File(ensureProjectFolders(projectId), "recovery.nxvfx").delete()
        dao.saveRecoverySnapshot(projectId, null, null)
    }

    suspend fun exportProjectJsonToUri(project: ProjectModel, targetUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val json = serialize(project)
            val stream = context.contentResolver.openOutputStream(targetUri)
                ?: throw IllegalStateException("Could not open output stream for selected destination")
            stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            NexoraLogger.i("ProjectRepo", "Exported .nxvfx package to $targetUri")
            targetUri.toString()
        }.onFailure {
            NexoraLogger.e("ProjectRepo", "Export .nxvfx failed", it)
        }
    }

    suspend fun importProjectJsonFromUri(sourceUri: Uri): Result<ProjectModel> = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(sourceUri)?.bufferedReader()?.use { it.readText() }
                ?: throw IllegalStateException("Unable to read selected project file")
            val parsed = deserialize(text) ?: throw IllegalArgumentException("Invalid or corrupt .nxvfx project file")
            saveAs(parsed, parsed.name)
        }.onFailure {
            NexoraLogger.e("ProjectRepo", "Import .nxvfx failed", it)
        }
    }

    suspend fun saveCustomLayout(layout: WorkspaceLayoutPreset) = withContext(Dispatchers.IO) {
        dao.upsertLayout(
            WorkspaceLayoutEntity(
                id = layout.id,
                name = layout.name.trim().ifBlank { "Custom Layout" },
                showMediaPanel = layout.showMediaPanel,
                showInspectorPanel = layout.showInspectorPanel,
                showTimelinePanel = layout.showTimelinePanel,
                mediaPanelWidthDp = layout.mediaPanelWidthDp,
                inspectorPanelWidthDp = layout.inspectorPanelWidthDp,
                timelineHeightFraction = layout.timelineHeightFraction,
                isBuiltIn = false,
            )
        )
    }

    suspend fun deleteCustomLayout(id: String) = withContext(Dispatchers.IO) {
        dao.deleteCustomLayout(id)
    }

    companion object {
        fun computeDimensions(ratio: AspectRatioPreset, resolution: ResolutionPreset): Pair<Int, Int> {
            val aspect = ratio.ratioWidth / ratio.ratioHeight
            val longEdge = resolution.maxLongEdge
            val rawW = if (aspect >= 1f) longEdge else (longEdge * aspect).toInt()
            val rawH = if (aspect >= 1f) (longEdge / aspect).toInt() else longEdge
            val w = (rawW / 2).coerceAtLeast(160) * 2
            val h = (rawH / 2).coerceAtLeast(160) * 2
            return w to h
        }

        fun formatFileSize(bytes: Long): String = when {
            bytes <= 0L -> "—"
            bytes < 1024L -> "${bytes} B"
            bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
            else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
        }
    }
}
