package com.example.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val updatedAtMs: Long,
    val createdAtMs: Long,
    val width: Int,
    val height: Int,
    val fps: Int,
    val aspectRatio: String,
    val clipCount: Int,
    val assetCount: Int,
    val folderPath: String,
    val projectJson: String,
    val recoveryJson: String? = null,
    val recoveryTimestampMs: Long? = null,
    val projectType: String = "VIDEO_EDIT",
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val thumbnailPath: String? = null,
)

@Entity(tableName = "workspace_layouts")
data class WorkspaceLayoutEntity(
    @PrimaryKey val id: String,
    val name: String,
    val showMediaPanel: Boolean,
    val showInspectorPanel: Boolean,
    val showTimelinePanel: Boolean,
    val mediaPanelWidthDp: Float,
    val inspectorPanelWidthDp: Float,
    val timelineHeightFraction: Float,
    val isBuiltIn: Boolean,
)
