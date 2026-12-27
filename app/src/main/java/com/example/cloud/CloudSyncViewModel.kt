package com.example.cloud

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.BrushStyle
import com.example.data.model.ProjectSummary
import com.example.data.repository.AnimationRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

data class CloudActionStatus(
    val isBusy: Boolean = false,
    val message: String? = null,
    val isError: Boolean = false,
)

class CloudSyncViewModel(
    private val cloudRepo: CloudSyncRepository,
    private val localRepo: AnimationRepository,
    private val currentUserId: String,
) : ViewModel() {

    val cloudProjects: StateFlow<CloudUiState<List<CloudProjectRecord>>> =
        cloudRepo.observeCloudProjects(currentUserId)
            .map<List<CloudProjectRecord>, CloudUiState<List<CloudProjectRecord>>> {
                CloudUiState.Success(it.sortedByDescending { rec -> rec.updatedAt?.seconds ?: 0L })
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud projects", rootError)
                emit(CloudUiState.Error(rootError.message ?: "Failed to load cloud backups."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = CloudUiState.Loading,
            )

    val cloudAssets: StateFlow<CloudUiState<List<CloudAssetRecord>>> =
        cloudRepo.observeCloudAssets(currentUserId)
            .map<List<CloudAssetRecord>, CloudUiState<List<CloudAssetRecord>>> {
                CloudUiState.Success(it.sortedByDescending { rec -> rec.updatedAt?.seconds ?: 0L })
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing cloud assets", rootError)
                emit(CloudUiState.Error(rootError.message ?: "Failed to load cloud assets."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = CloudUiState.Loading,
            )

    private val _status = MutableStateFlow(CloudActionStatus())
    val status: StateFlow<CloudActionStatus> = _status.asStateFlow()

    fun clearStatus() {
        _status.value = CloudActionStatus()
    }

    fun backupAllProjects(localSummaries: List<ProjectSummary>) {
        if (localSummaries.isEmpty()) {
            _status.value = CloudActionStatus(message = "No local projects to back up.")
            return
        }
        viewModelScope.launch {
            _status.value = CloudActionStatus(isBusy = true, message = "Backing up ${localSummaries.size} project(s)...")
            var count = 0
            for (summary in localSummaries.take(30)) {
                val loaded = localRepo.loadProject(summary.id) ?: continue
                val res = cloudRepo.uploadProject(loaded)
                if (res.isFailure) {
                    _status.value = CloudActionStatus(
                        isBusy = false,
                        isError = true,
                        message = res.exceptionOrNull()?.localizedMessage ?: "Backup failed.",
                    )
                    return@launch
                }
                count++
            }
            _status.value = CloudActionStatus(isBusy = false, message = "Backed up $count project(s) to cloud.")
        }
    }

    fun restoreProject(record: CloudProjectRecord, onRestored: (String) -> Unit = {}) {
        viewModelScope.launch {
            _status.value = CloudActionStatus(isBusy = true, message = "Restoring \"${record.title}\"...")
            val project = cloudRepo.decodeProjectRecord(record)
            if (project == null) {
                _status.value = CloudActionStatus(isBusy = false, isError = true, message = "Could not decode backup.")
                return@launch
            }
            localRepo.saveProject(project, generateThumbnail = true)
            _status.value = CloudActionStatus(isBusy = false, message = "Restored \"${project.title}\".")
            onRestored(project.id)
        }
    }

    fun deleteCloudProject(record: CloudProjectRecord) {
        viewModelScope.launch {
            _status.value = CloudActionStatus(isBusy = true, message = "Removing cloud backup...")
            val res = cloudRepo.deleteCloudProject(record.id)
            _status.value = if (res.isSuccess) {
                CloudActionStatus(isBusy = false, message = "Deleted \"${record.title}\" from cloud.")
            } else {
                CloudActionStatus(
                    isBusy = false,
                    isError = true,
                    message = res.exceptionOrNull()?.localizedMessage ?: "Delete failed.",
                )
            }
        }
    }

    fun syncAssetsUp() {
        viewModelScope.launch {
            _status.value = CloudActionStatus(isBusy = true, message = "Uploading My Assets...")
            val symbols = localRepo.loadSymbols()
            val res = cloudRepo.uploadAssets(symbols)
            _status.value = res.fold(
                onSuccess = { n -> CloudActionStatus(message = "Uploaded $n asset(s) to cloud.") },
                onFailure = { e -> CloudActionStatus(isError = true, message = e.localizedMessage ?: "Asset upload failed.") },
            )
        }
    }

    fun syncAssetsDown() {
        viewModelScope.launch {
            _status.value = CloudActionStatus(isBusy = true, message = "Downloading cloud assets...")
            val res = cloudRepo.downloadAssets(currentUserId)
            res.fold(
                onSuccess = { cloudItems ->
                    val existing = localRepo.loadSymbols().associateBy { it.id }.toMutableMap()
                    cloudItems.forEach { cloudItem ->
                        val localPrev = existing[cloudItem.id]
                        val mergedItem = if (cloudItem.imagePath == null && localPrev?.imagePath != null) {
                            cloudItem.copy(imagePath = localPrev.imagePath)
                        } else {
                            cloudItem
                        }
                        existing[cloudItem.id] = mergedItem
                    }
                    val merged = existing.values.sortedByDescending { it.createdAt }
                    localRepo.saveSymbols(merged)
                    _status.value = CloudActionStatus(message = "Synced ${cloudItems.size} asset(s) to device.")
                },
                onFailure = { e ->
                    _status.value = CloudActionStatus(isError = true, message = e.localizedMessage ?: "Asset download failed.")
                },
            )
        }
    }

    fun syncBrushesUp() {
        viewModelScope.launch {
            _status.value = CloudActionStatus(isBusy = true, message = "Backing up brushes & variants...")
            val res = cloudRepo.uploadStudioPrefs(
                favorites = localRepo.getFavoriteBrushes(),
                recents = localRepo.getRecentBrushes(),
                presets = localRepo.getCustomBrushPresets(),
            )
            _status.value = res.fold(
                onSuccess = { CloudActionStatus(message = "Brushes & custom variants backed up.") },
                onFailure = { e -> CloudActionStatus(isError = true, message = e.localizedMessage ?: "Brush sync failed.") },
            )
        }
    }

    fun syncBrushesDown() {
        viewModelScope.launch {
            _status.value = CloudActionStatus(isBusy = true, message = "Restoring brushes & variants...")
            val res = cloudRepo.downloadStudioPrefs(currentUserId)
            res.fold(
                onSuccess = { prefs ->
                    if (prefs == null) {
                        _status.value = CloudActionStatus(message = "No brush backup found yet.")
                        return@fold
                    }
                    val favs = prefs.favoriteBrushes.mapNotNull { n ->
                        enumValues<BrushStyle>().firstOrNull { it.name == n }
                    }
                    val recs = prefs.recentBrushes.mapNotNull { n ->
                        enumValues<BrushStyle>().firstOrNull { it.name == n }
                    }
                    val presets = prefs.brushPresets.mapNotNull { FirestoreCodec.mapToPreset(it) }
                    if (favs.isNotEmpty()) localRepo.saveFavoriteBrushes(favs)
                    if (recs.isNotEmpty()) localRepo.saveRecentBrushes(recs)
                    if (presets.isNotEmpty()) localRepo.saveCustomBrushPresets(presets)
                    _status.value = CloudActionStatus(message = "Restored ${favs.size} favorites & ${presets.size} variant(s).")
                },
                onFailure = { e ->
                    _status.value = CloudActionStatus(isError = true, message = e.localizedMessage ?: "Brush restore failed.")
                },
            )
        }
    }

    private companion object {
        const val TAG = "CloudSyncVM"
    }
}
