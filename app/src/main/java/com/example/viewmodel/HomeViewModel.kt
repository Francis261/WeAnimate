package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CanvasPreset
import com.example.data.model.ExportedMovie
import com.example.data.model.ProjectData
import com.example.data.model.ProjectSummary
import com.example.data.repository.AnimationRepository
import com.example.data.sample.StarterProjects
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HomeTopTab { PROJECTS, MOVIES }
enum class HomeNavTab { HOME, TEMPLATES, MOVIES, SEARCH }
enum class ProjectSort { RECENT, NAME, FPS }

enum class AspectFilter(val label: String, val ratio: Float?) {
    ALL("All", null),
    SQUARE("1:1", 1f),
    LANDSCAPE("16:9", 16f / 9f),
    PORTRAIT("9:16", 9f / 16f),
    CLASSIC("4:3", 4f / 3f),
}

data class HomeUiState(
    val isLoading: Boolean = true,
    val projects: List<ProjectSummary> = emptyList(),
    val allProjects: List<ProjectSummary> = emptyList(),
    val movies: List<ExportedMovie> = emptyList(),
    val topTab: HomeTopTab = HomeTopTab.PROJECTS,
    val navTab: HomeNavTab = HomeNavTab.HOME,
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val sortOrder: ProjectSort = ProjectSort.RECENT,
    val toastMessage: String? = null,
    val folders: List<String> = emptyList(),
    val projectFolderMap: Map<String, String> = emptyMap(),
    val selectedFolder: String? = null,
    val aspectFilter: AspectFilter = AspectFilter.ALL,
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    val repository = AnimationRepository(application)

    private val _topTab = MutableStateFlow(HomeTopTab.PROJECTS)
    private val _navTab = MutableStateFlow(HomeNavTab.HOME)
    private val _searchQuery = MutableStateFlow("")
    private val _isSearchActive = MutableStateFlow(false)
    private val _sortOrder = MutableStateFlow(ProjectSort.RECENT)
    private val _isSeeded = MutableStateFlow(false)
    private val _toastMessage = MutableStateFlow<String?>(null)
    private val _folders = MutableStateFlow(repository.loadFolders())
    private val _folderMap = MutableStateFlow(repository.loadProjectFolderMap())
    private val _selectedFolder = MutableStateFlow<String?>(null)
    private val _aspectFilter = MutableStateFlow(AspectFilter.ALL)

    private data class FilterState(
        val topTab: HomeTopTab,
        val navTab: HomeNavTab,
        val query: String,
        val searchActive: Boolean,
        val sort: ProjectSort,
        val seeded: Boolean,
        val toast: String?,
        val folders: List<String>,
        val folderMap: Map<String, String>,
        val selectedFolder: String?,
        val aspectFilter: AspectFilter,
    )

    private val filterFlow = combine(
        _topTab,
        _navTab,
        _searchQuery,
        _isSearchActive,
        _sortOrder,
    ) { top, nav, query, active, sort ->
        FilterState(top, nav, query, active, sort, false, null, emptyList(), emptyMap(), null, AspectFilter.ALL)
    }.combine(_isSeeded) { f, seeded -> f.copy(seeded = seeded) }
        .combine(_toastMessage) { f, toast -> f.copy(toast = toast) }
        .combine(_folders) { f, folders -> f.copy(folders = folders) }
        .combine(_folderMap) { f, map -> f.copy(folderMap = map) }
        .combine(_selectedFolder) { f, sel -> f.copy(selectedFolder = sel) }
        .combine(_aspectFilter) { f, asp -> f.copy(aspectFilter = asp) }

    val uiState: StateFlow<HomeUiState> = combine(
        repository.projectSummaries,
        repository.exportedMovies,
        filterFlow,
    ) { projects, movies, filter ->
        val q = filter.query.trim().lowercase()
        val filteredProjects = projects
            .filter { q.isEmpty() || it.title.lowercase().contains(q) }
            .filter { proj -> filter.selectedFolder == null || filter.folderMap[proj.id] == filter.selectedFolder }
            .filter { proj ->
                val target = filter.aspectFilter.ratio
                target == null || kotlin.math.abs(proj.aspectRatio - target) < 0.08f
            }
            .let { list ->
                when (filter.sort) {
                    ProjectSort.RECENT -> list.sortedByDescending { it.updatedAt }
                    ProjectSort.NAME -> list.sortedBy { it.title.lowercase() }
                    ProjectSort.FPS -> list.sortedByDescending { it.fps }
                }
            }
        val filteredMovies = movies
            .filter { q.isEmpty() || it.title.lowercase().contains(q) || it.format.label.lowercase().contains(q) }
            .let { list ->
                when (filter.sort) {
                    ProjectSort.RECENT -> list.sortedByDescending { it.createdAt }
                    ProjectSort.NAME -> list.sortedBy { it.title.lowercase() }
                    ProjectSort.FPS -> list.sortedByDescending { it.fps }
                }
            }

        HomeUiState(
            isLoading = !filter.seeded,
            projects = filteredProjects,
            allProjects = projects,
            movies = filteredMovies,
            topTab = filter.topTab,
            navTab = filter.navTab,
            searchQuery = filter.query,
            isSearchActive = filter.searchActive,
            sortOrder = filter.sort,
            toastMessage = filter.toast,
            folders = filter.folders,
            projectFolderMap = filter.folderMap,
            selectedFolder = filter.selectedFolder,
            aspectFilter = filter.aspectFilter,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState(),
    )

    init {
        viewModelScope.launch {
            repository.ensureStarterProjectsSeeded()
            _isSeeded.value = true
        }
    }

    fun selectTopTab(tab: HomeTopTab) {
        _topTab.value = tab
        if (_navTab.value == HomeNavTab.TEMPLATES || _navTab.value == HomeNavTab.SEARCH) {
            _navTab.value = if (tab == HomeTopTab.MOVIES) HomeNavTab.MOVIES else HomeNavTab.HOME
        }
    }

    fun selectNavTab(tab: HomeNavTab) {
        val prev = _navTab.value
        _navTab.value = tab
        when (tab) {
            HomeNavTab.HOME -> {
                _topTab.value = HomeTopTab.PROJECTS
                _isSearchActive.value = false
                _searchQuery.value = ""
            }
            HomeNavTab.MOVIES -> {
                _topTab.value = HomeTopTab.MOVIES
                _isSearchActive.value = false
                _searchQuery.value = ""
            }
            HomeNavTab.SEARCH -> {
                if (prev == HomeNavTab.TEMPLATES) {
                    _topTab.value = HomeTopTab.PROJECTS
                }
                _isSearchActive.value = true
            }
            HomeNavTab.TEMPLATES -> {
                _isSearchActive.value = false
            }
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleSearch() {
        val next = !_isSearchActive.value
        _isSearchActive.value = next
        if (!next) _searchQuery.value = ""
    }

    fun setSortOrder(sort: ProjectSort) {
        _sortOrder.value = sort
    }

    fun selectFolder(folder: String?) {
        _selectedFolder.value = folder
    }

    fun setAspectFilter(filter: AspectFilter) {
        _aspectFilter.value = filter
    }

    fun createFolder(name: String) {
        val trimmed = name.trim().take(18)
        if (trimmed.isEmpty()) return
        val next = (_folders.value + trimmed).distinct()
        repository.saveFolders(next)
        _folders.value = next
        _selectedFolder.value = trimmed
        _toastMessage.value = "Created folder \"$trimmed\""
    }

    fun assignProjectToFolder(projectId: String, folderName: String?) {
        repository.assignProjectFolder(projectId, folderName)
        _folderMap.value = repository.loadProjectFolderMap()
        _toastMessage.value = if (folderName.isNullOrBlank()) "Removed from folder" else "Moved to $folderName"
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun createProject(
        title: String,
        preset: CanvasPreset,
        fps: Int,
        backgroundColorArgb: Long,
        frameCount: Int,
        template: com.example.data.model.ProjectTemplate = com.example.data.model.ProjectTemplate.BLANK,
        onCreated: (String) -> Unit,
    ) {
        viewModelScope.launch {
            val project = if (template == com.example.data.model.ProjectTemplate.BLANK) {
                StarterProjects.createBlankProject(
                    title = title,
                    fps = fps,
                    aspectRatio = preset.aspectRatio,
                    backgroundColorArgb = backgroundColorArgb,
                    frameCount = frameCount,
                )
            } else {
                StarterProjects.createFromTemplate(
                    template = template,
                    title = title,
                    fps = fps,
                    aspectRatio = preset.aspectRatio,
                    backgroundColorArgb = backgroundColorArgb,
                    frameCount = frameCount,
                )
            }
            repository.saveProject(project, generateThumbnail = true)
            onCreated(project.id)
        }
    }

    fun createFromTemplate(templateKey: String, title: String, fps: Int, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val project: ProjectData = StarterProjects.createFromTemplate(templateKey, title, fps)
            repository.saveProject(project, generateThumbnail = true)
            _toastMessage.value = "Created \"$title\""
            onCreated(project.id)
        }
    }

    fun renameProject(projectId: String, newTitle: String) {
        viewModelScope.launch {
            repository.renameProject(projectId, newTitle)
            _toastMessage.value = "Project renamed"
        }
    }

    fun duplicateProject(projectId: String) {
        viewModelScope.launch {
            val copy = repository.duplicateProject(projectId)
            if (copy != null) {
                _toastMessage.value = "Duplicated \"${copy.title}\""
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
            repository.assignProjectFolder(projectId, null)
            _folderMap.value = repository.loadProjectFolderMap()
            _toastMessage.value = "Project deleted"
        }
    }

    fun deleteMovie(movie: ExportedMovie) {
        viewModelScope.launch {
            repository.deleteExportedMovie(movie)
            _toastMessage.value = "Movie removed"
        }
    }

    fun exportProjectBackup(projectId: String, onReady: (java.io.File, String) -> Unit) {
        viewModelScope.launch {
            val loaded = repository.loadProject(projectId) ?: return@launch
            val file = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    com.example.engine.ProjectBackupManager.exportProjectBackup(loaded, repository.backupsDir)
                }.getOrNull()
            }
            if (file != null) {
                onReady(file, loaded.title)
            } else {
                _toastMessage.value = "Could not create backup"
            }
        }
    }

    fun importBackup(uri: android.net.Uri, onImported: (String) -> Unit) {
        viewModelScope.launch {
            val restored = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.example.engine.ProjectBackupManager.importProjectBackup(
                    context = getApplication(),
                    uri = uri,
                    fillsDir = repository.fillsDir,
                    mediaDir = repository.mediaDir,
                    audioDir = repository.audioDir,
                )
            }
            if (restored != null) {
                repository.saveProject(restored, generateThumbnail = true)
                _toastMessage.value = "Restored \"${restored.title}\""
                onImported(restored.id)
            } else {
                _toastMessage.value = "Invalid .weanim backup file"
            }
        }
    }
}
