package com.example.firebase

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.example.core.ProjectSummary
import com.example.core.ProjectType
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class CloudProjectMeta(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val projectType: String = ProjectType.VIDEO_EDIT.name,
    val aspectRatio: String = "16:9",
    val width: Long = 1920L,
    val height: Long = 1080L,
    val fps: Long = 30L,
    val clipCount: Long = 0L,
    val assetCount: Long = 0L,
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun resolvedProjectType(): ProjectType =
        enumValues<ProjectType>().firstOrNull { it.name == projectType } ?: ProjectType.VIDEO_EDIT
}

private val VALID_DOC_ID = Regex("^[a-zA-Z0-9_\\-]{1,128}$")

class CloudProjectRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Sign in with Google before syncing projects to Cloud Firestore.")

    private fun sanitizeDocId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128).ifBlank { "project" }

    fun observeCloudProjects(): Flow<List<CloudProjectMeta>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/projects"
        emitAll(
            db.collection("users").document(uid).collection("projects")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudProjectMeta::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncProjectSummary(summary: ProjectSummary): Result<Unit> {
        val uidFallback = auth.currentUser?.uid ?: "unauthenticated"
        val docId = sanitizeDocId(summary.id)
        var docPath = "users/$uidFallback/projects/$docId"
        return try {
            val uid = requireUserId()
            require(VALID_DOC_ID.matches(docId)) { "Invalid project document ID." }
            val safeName = summary.name.trim().ifBlank { "Untitled Project" }.take(120)
            val safeAspect = summary.aspectRatio.trim().ifBlank { "16:9" }.take(16)
            val docRef = db.collection("users").document(uid).collection("projects").document(docId)
            docPath = docRef.path

            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mapOf(
                    "name" to safeName,
                    "projectType" to summary.projectType.name,
                    "aspectRatio" to safeAspect,
                    "width" to summary.width.coerceIn(160, 7680).toLong(),
                    "height" to summary.height.coerceIn(160, 7680).toLong(),
                    "fps" to summary.fps.coerceIn(12, 120).toLong(),
                    "clipCount" to summary.clipCount.coerceIn(0, 10000).toLong(),
                    "assetCount" to summary.assetCount.coerceIn(0, 10000).toLong(),
                    "durationMs" to summary.durationMs.coerceAtLeast(0L),
                    "fileSizeBytes" to summary.fileSizeBytes.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.update(updates).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "name" to safeName,
                    "projectType" to summary.projectType.name,
                    "aspectRatio" to safeAspect,
                    "width" to summary.width.coerceIn(160, 7680).toLong(),
                    "height" to summary.height.coerceIn(160, 7680).toLong(),
                    "fps" to summary.fps.coerceIn(12, 120).toLong(),
                    "clipCount" to summary.clipCount.coerceIn(0, 10000).toLong(),
                    "assetCount" to summary.assetCount.coerceIn(0, 10000).toLong(),
                    "durationMs" to summary.durationMs.coerceAtLeast(0L),
                    "fileSizeBytes" to summary.fileSizeBytes.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncAllLocalProjects(projects: List<ProjectSummary>): Result<Int> {
        var synced = 0
        for (project in projects) {
            val res = syncProjectSummary(project)
            if (res.isFailure) {
                return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Sync failed"))
            }
            synced++
        }
        return Result.success(synced)
    }
}
