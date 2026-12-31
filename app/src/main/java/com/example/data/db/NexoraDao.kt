package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface NexoraDao {
    @Query("SELECT * FROM projects ORDER BY updatedAtMs DESC")
    fun observeAllProjects(): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects ORDER BY updatedAtMs DESC LIMIT 1")
    suspend fun getMostRecentProject(): ProjectEntity?

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(entity: ProjectEntity)

    @Query("UPDATE projects SET recoveryJson = :recoveryJson, recoveryTimestampMs = :timestampMs WHERE id = :id")
    suspend fun saveRecoverySnapshot(id: String, recoveryJson: String?, timestampMs: Long?)

    @Query("UPDATE projects SET name = :newName, updatedAtMs = :updatedAtMs, projectJson = :projectJson WHERE id = :id")
    suspend fun renameProject(id: String, newName: String, updatedAtMs: Long, projectJson: String)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)

    @Query("SELECT * FROM workspace_layouts ORDER BY isBuiltIn DESC, name ASC")
    fun observeLayouts(): Flow<List<WorkspaceLayoutEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLayout(layout: WorkspaceLayoutEntity)

    @Query("DELETE FROM workspace_layouts WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteCustomLayout(id: String)
}
