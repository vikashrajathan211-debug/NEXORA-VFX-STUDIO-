package com.example.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.core.ProjectSummary
import com.example.firebase.CloudProjectMeta
import com.example.firebase.CloudProjectRepository
import com.example.firebase.getFirebaseDiagnostics
import com.example.firebase.onGoogleSignInClicked
import com.example.firebase.signOutGoogle
import com.example.ui.theme.MonoTextStyles
import com.example.ui.theme.StudioTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@Composable
fun FirebaseAccountDialog(
    localProjects: List<ProjectSummary>,
    onDismiss: () -> Unit,
) {
    val c = StudioTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val diagnostics = remember(context) { getFirebaseDiagnostics(context) }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember {
        mutableStateOf(
            if (diagnostics.isInitialized) runCatching { Firebase.auth.currentUser }.getOrNull() else null
        )
    }
    var isBusy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var cloudProjectsCount by remember { mutableStateOf<Int?>(null) }

    DisposableEffect(diagnostics.isInitialized) {
        if (!diagnostics.isInitialized) {
            onDispose { }
        } else {
            val auth = runCatching { Firebase.auth }.getOrNull()
            if (auth == null) {
                onDispose { }
            } else {
                val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                    currentUser = firebaseAuth.currentUser
                }
                auth.addAuthStateListener(listener)
                onDispose { auth.removeAuthStateListener(listener) }
            }
        }
    }

    LaunchedEffect(currentUser?.uid, diagnostics.isInitialized) {
        val uid = currentUser?.uid
        if (!diagnostics.isInitialized || uid.isNullOrBlank()) {
            cloudProjectsCount = null
            return@LaunchedEffect
        }
        val repo = runCatching { CloudProjectRepository(context) }.getOrNull() ?: return@LaunchedEffect
        repo.observeCloudProjects()
            .map { it.size }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                errorMessage = (firestoreError ?: error).message ?: "Unable to read synced cloud projects."
            }
            .collect { count ->
                cloudProjectsCount = count
            }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.elevated,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Image(
                    painter = painterResource(R.drawable.nx_brand_logo),
                    contentDescription = "NX logo",
                    modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)),
                )
                Column {
                    Text("Studio Account & Firebase", color = c.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (diagnostics.isInitialized) "Connected • ${diagnostics.projectId}" else "Not Initialized",
                        color = if (diagnostics.isInitialized) c.live else c.danger,
                        style = MonoTextStyles.micro,
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (currentUser != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(c.control)
                            .border(0.75.dp, c.border, RoundedCornerShape(6.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(currentUser?.displayName ?: "Google Account", color = c.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        currentUser?.email?.let { Text(it, color = c.textSecondary, fontSize = 11.sp) }
                        Text(
                            "Local: ${localProjects.size} • Cloud Metadata: ${cloudProjectsCount ?: "—"}",
                            color = c.playhead,
                            style = MonoTextStyles.micro,
                        )
                    }

                    Button(
                        onClick = {
                            isBusy = true
                            errorMessage = null
                            statusMessage = null
                            scope.launch {
                                val repo = runCatching { CloudProjectRepository(context) }.getOrElse {
                                    isBusy = false
                                    errorMessage = it.localizedMessage ?: "Cloud Firestore unavailable."
                                    return@launch
                                }
                                val result = repo.syncAllLocalProjects(localProjects)
                                isBusy = false
                                result.onSuccess { count ->
                                    statusMessage = "Synced $count project metadata record(s) to Firestore."
                                }.onFailure { err ->
                                    errorMessage = err.localizedMessage ?: "Cloud sync failed."
                                }
                            }
                        },
                        enabled = !isBusy && diagnostics.isInitialized,
                        colors = ButtonDefaults.buttonColors(containerColor = c.playhead, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("firebase_sync_projects_btn"),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                        } else {
                            Text("Sync Project List to Cloud", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            isBusy = true
                            errorMessage = null
                            statusMessage = null
                            signOutGoogle(credentialManager, scope) {
                                isBusy = false
                                statusMessage = "Signed out. Local studio editing remains active."
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("firebase_sign_out_btn"),
                    ) {
                        Text("Sign Out", color = c.textPrimary, fontSize = 12.sp)
                    }
                } else {
                    Text(
                        "Local workstation mode is active. Sign in with Google to back up project metadata to your private Cloud Firestore library.",
                        color = c.textSecondary,
                        fontSize = 11.sp,
                    )
                    Button(
                        onClick = {
                            isBusy = true
                            errorMessage = null
                            statusMessage = null
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = {
                                    isBusy = false
                                    statusMessage = "Signed in with Google."
                                },
                                onAuthError = { msg ->
                                    isBusy = false
                                    errorMessage = msg
                                },
                                scope = scope,
                                onAuthCancelled = {
                                    isBusy = false
                                },
                            )
                        },
                        enabled = !isBusy && diagnostics.isInitialized && diagnostics.hasWebClientId,
                        colors = ButtonDefaults.buttonColors(containerColor = c.playhead, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("firebase_google_sign_in_btn"),
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Sign in with Google", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                statusMessage?.let { Text(it, color = c.live, fontSize = 11.sp) }
                errorMessage?.let { Text(it, color = c.danger, fontSize = 11.sp) }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.base)
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text("App Check: ${diagnostics.appCheckMode}", color = c.textMuted, style = MonoTextStyles.micro)
                    Text("Web Client ID: ${if (diagnostics.hasWebClientId) "Configured" else "Missing"}", color = c.textMuted, style = MonoTextStyles.micro)
                    Text("Firestore DB: ${if (diagnostics.firestoreDatabaseId.isNotBlank()) diagnostics.firestoreDatabaseId.take(28) + "…" else "Missing"}", color = c.textMuted, style = MonoTextStyles.micro)
                    diagnostics.errorSummary?.let { Text(it, color = c.danger, fontSize = 10.sp) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = c.playhead) }
        },
    )
}
