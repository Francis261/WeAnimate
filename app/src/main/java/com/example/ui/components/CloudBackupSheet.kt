package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.cloud.CloudProjectRecord
import com.example.cloud.CloudSyncRepository
import com.example.cloud.CloudSyncViewModel
import com.example.cloud.CloudUiState
import com.example.cloud.attemptSilentGoogleSignIn
import com.example.cloud.launchInteractiveGoogleSignIn
import com.example.cloud.signOutFromGoogle
import com.example.data.model.ProjectSummary
import com.example.data.repository.AnimationRepository
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudBackupSheet(
    localProjects: List<ProjectSummary>,
    onRestoredProject: (String) -> Unit,
    onDismiss: () -> Unit,
    activeProjectMediaWarning: String? = null,
    onCloudSynced: ((Long) -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            attemptSilentGoogleSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = StudioSurface,
        contentColor = TextPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("cloud_backup_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = OnionPrevBlue)
                    Text(
                        text = "Cloud Backup",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("cloud_sheet_close")) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                }
            }

            val user = currentUser
            if (user == null) {
                CloudAuthGate(
                    isLoading = isSigningIn,
                    errorMessage = authError,
                    onSignInClick = {
                        authError = null
                        isSigningIn = true
                        launchInteractiveGoogleSignIn(
                            context = context,
                            credentialManager = credentialManager,
                            scope = scope,
                            onAuthSuccess = {
                                isSigningIn = false
                                currentUser = Firebase.auth.currentUser
                            },
                            onAuthError = { msg ->
                                isSigningIn = false
                                authError = msg
                            },
                            onAuthCancelled = { isSigningIn = false },
                        )
                    },
                )
            } else {
                val uid = user.uid
                key(uid) {
                    AuthenticatedCloudContent(
                        uid = uid,
                        displayName = user.displayName ?: user.email ?: "Signed in",
                        email = user.email.orEmpty(),
                        localProjects = localProjects,
                        activeProjectMediaWarning = activeProjectMediaWarning,
                        onRestoredProject = onRestoredProject,
                        onCloudSynced = onCloudSynced,
                        onSignOut = {
                            signOutFromGoogle(
                                credentialManager = credentialManager,
                                scope = scope,
                                onComplete = { currentUser = null },
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun CloudAuthGate(
    isLoading: Boolean,
    errorMessage: String?,
    onSignInClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 36.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(OnionPrevBlue.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.CloudUpload, contentDescription = null, tint = OnionPrevBlue, modifier = Modifier.size(32.dp))
        }
        Text(
            text = "Back up your studio",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
        )
        Text(
            text = "Sign in with Google to sync projects, favorite brushes, custom brush variants, and My Assets across devices.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
        if (!errorMessage.isNullOrBlank()) {
            Surface(
                color = StudioError.copy(alpha = 0.16f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, StudioError.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
        Button(
            onClick = onSignInClick,
            enabled = !isLoading,
            colors = ButtonDefaults.buttonColors(containerColor = BrandPink, contentColor = Color.White),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("google_sign_in_button"),
        ) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
            } else {
                Text("Sign in with Google", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun AuthenticatedCloudContent(
    uid: String,
    displayName: String,
    email: String,
    localProjects: List<ProjectSummary>,
    activeProjectMediaWarning: String? = null,
    onRestoredProject: (String) -> Unit,
    onCloudSynced: ((Long) -> Unit)? = null,
    onSignOut: () -> Unit,
) {
    val cloudVm: CloudSyncViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                CloudSyncViewModel(
                    cloudRepo = CloudSyncRepository(db),
                    localRepo = AnimationRepository(app),
                    currentUserId = uid,
                )
            }
        },
    )
    val projectsState by cloudVm.cloudProjects.collectAsStateWithLifecycle()
    val assetsState by cloudVm.cloudAssets.collectAsStateWithLifecycle()
    val actionStatus by cloudVm.status.collectAsStateWithLifecycle()

    LaunchedEffect(actionStatus.isBusy, actionStatus.isError, actionStatus.message) {
        if (!actionStatus.isBusy && !actionStatus.isError && actionStatus.message?.startsWith("Backed up") == true) {
            onCloudSynced?.invoke(System.currentTimeMillis())
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Surface(
                color = StudioSurfaceHigh,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, StudioOutline),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(displayName, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (email.isNotBlank()) {
                            Text(email, style = MaterialTheme.typography.labelSmall, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    TextButton(onClick = onSignOut, modifier = Modifier.testTag("cloud_sign_out_button")) {
                        Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sign Out")
                    }
                }
            }
        }

        if (!activeProjectMediaWarning.isNullOrBlank()) {
            item {
                Surface(
                    color = TrimAccentAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, TrimAccentAmber.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().testTag("cloud_media_warning_card"),
                ) {
                    Text(
                        text = activeProjectMediaWarning,
                        style = MaterialTheme.typography.bodySmall,
                        color = TrimAccentAmber,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        if (actionStatus.isBusy || !actionStatus.message.isNullOrBlank()) {
            item {
                Surface(
                    color = if (actionStatus.isError) StudioError.copy(alpha = 0.16f) else OnionPrevBlue.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (actionStatus.isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = OnionPrevBlue)
                        }
                        Text(
                            text = actionStatus.message.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { cloudVm.backupAllProjects(localProjects) },
                    enabled = !actionStatus.isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink, contentColor = Color.White),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("cloud_backup_projects_button"),
                ) {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Back Up Projects")
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = cloudVm::syncAssetsUp,
                    enabled = !actionStatus.isBusy,
                    modifier = Modifier.weight(1f).testTag("cloud_assets_up_button"),
                ) {
                    Icon(Icons.Rounded.Inventory2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Upload Assets", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = cloudVm::syncAssetsDown,
                    enabled = !actionStatus.isBusy,
                    modifier = Modifier.weight(1f).testTag("cloud_assets_down_button"),
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Get Assets", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = cloudVm::syncBrushesUp,
                    enabled = !actionStatus.isBusy,
                    modifier = Modifier.weight(1f).testTag("cloud_brushes_up_button"),
                ) {
                    Icon(Icons.Rounded.Brush, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Upload Brushes", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = cloudVm::syncBrushesDown,
                    enabled = !actionStatus.isBusy,
                    modifier = Modifier.weight(1f).testTag("cloud_brushes_down_button"),
                ) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Get Brushes", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        item {
            val assetCount = (assetsState as? CloudUiState.Success)?.data?.size
            Text(
                text = if (assetCount != null) "Cloud Projects · $assetCount cloud asset(s)" else "Cloud Projects",
                style = MaterialTheme.typography.titleSmall,
                color = TextSecondary,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        when (val state = projectsState) {
            CloudUiState.Loading -> {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = BrandPink)
                    }
                }
            }
            is CloudUiState.Error -> {
                item {
                    Text(state.message, color = StudioError, style = MaterialTheme.typography.bodySmall)
                }
            }
            is CloudUiState.Success -> {
                if (state.data.isEmpty()) {
                    item {
                        Text(
                            text = "No cloud backups yet. Tap \"Back Up Projects\" to save your animations.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                } else {
                    items(state.data, key = { it.id }) { rec ->
                        CloudProjectRow(
                            record = rec,
                            enabled = !actionStatus.isBusy,
                            onRestore = { cloudVm.restoreProject(rec, onRestoredProject) },
                            onDelete = { cloudVm.deleteCloudProject(rec) },
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun CloudProjectRow(
    record: CloudProjectRecord,
    enabled: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        color = StudioSurfaceHigh,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.title.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${record.frameCount}f · ${record.fps}fps · ${record.layerCount} layers",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = TextSecondary,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onRestore, enabled = enabled) {
                    Icon(Icons.Rounded.CloudDownload, contentDescription = "Restore project", tint = OnionPrevBlue)
                }
                IconButton(onClick = onDelete, enabled = enabled) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete cloud backup", tint = TextSecondary)
                }
            }
        }
    }
}
