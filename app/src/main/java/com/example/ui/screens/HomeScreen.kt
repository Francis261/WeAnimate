package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ExportFormat
import com.example.data.model.ExportedMovie
import com.example.data.model.ProjectSummary
import com.example.data.sample.StarterProjects
import com.example.engine.ProjectBackupManager
import com.example.ui.components.CloudBackupSheet
import com.example.ui.components.MoviePlayerDialog
import com.example.ui.components.NewProjectDialog
import com.example.ui.components.ProjectPosterCanvas
import com.example.ui.components.RenameProjectDialog
import com.example.ui.components.classifyFormFactor
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.BrandPink
import com.example.ui.theme.BrandPinkBright
import com.example.ui.theme.BrandPinkContainer
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioBlack
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import com.example.viewmodel.AspectFilter
import com.example.viewmodel.HomeNavTab
import com.example.viewmodel.HomeTopTab
import com.example.viewmodel.HomeViewModel
import com.example.viewmodel.ProjectSort
import java.io.File

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenProject: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    var showNewDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ProjectSummary?>(null) }
    var activeMovie by remember { mutableStateOf<ExportedMovie?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var showCloudSheet by remember { mutableStateOf(false) }
    var deleteProjectTarget by remember { mutableStateOf<ProjectSummary?>(null) }
    var deleteMovieTarget by remember { mutableStateOf<ExportedMovie?>(null) }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.importBackup(uri) { importedId ->
                onOpenProject(importedId)
            }
        }
    }

    BackHandler(enabled = state.isSearchActive || state.navTab != HomeNavTab.HOME) {
        if (state.isSearchActive) {
            viewModel.toggleSearch()
        } else {
            viewModel.selectNavTab(HomeNavTab.HOME)
        }
    }

    LaunchedEffect(state.toastMessage) {
        state.toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBlack)
            .statusBarsPadding(),
    ) {
        val formFactor = classifyFormFactor(maxWidth)
        val isWide = formFactor.isWideScreen

        Row(modifier = Modifier.fillMaxSize()) {
            if (isWide) {
                HomeWideSidebar(
                    widthDp = if (formFactor.showLabeledLeftRail) 240 else 198,
                    navTab = state.navTab,
                    topTab = state.topTab,
                    movieCount = state.movies.size,
                    projectCount = state.allProjects.size,
                    folders = state.folders,
                    selectedFolder = state.selectedFolder,
                    sortOrder = state.sortOrder,
                    aspectFilter = state.aspectFilter,
                    onCreateNew = { showNewDialog = true },
                    onImportBackup = { importBackupLauncher.launch(arrayOf("application/octet-stream", "*/*")) },
                    onOpenCloudBackup = { showCloudSheet = true },
                    onSelectProjects = {
                        viewModel.selectNavTab(HomeNavTab.HOME)
                        viewModel.selectTopTab(HomeTopTab.PROJECTS)
                    },
                    onSelectMovies = {
                        viewModel.selectNavTab(HomeNavTab.HOME)
                        viewModel.selectTopTab(HomeTopTab.MOVIES)
                    },
                    onSelectTemplates = { viewModel.selectNavTab(HomeNavTab.TEMPLATES) },
                    onSelectFolder = { folder ->
                        viewModel.selectNavTab(HomeNavTab.HOME)
                        viewModel.selectTopTab(HomeTopTab.PROJECTS)
                        viewModel.selectFolder(folder)
                    },
                    onAddFolder = {
                        newFolderName = ""
                        showNewFolderDialog = true
                    },
                    onSelectSort = viewModel::setSortOrder,
                    onSelectAspect = viewModel::setAspectFilter,
                )
            }

        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
            // 1. WeAnimate Brand Header (compact phone shows brand + quick create; wide shows section header)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = if (isWide) {
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.Bold)) {
                                    append(
                                        when {
                                            state.navTab == HomeNavTab.TEMPLATES -> "Starter Templates"
                                            state.topTab == HomeTopTab.MOVIES -> "Exported Movies"
                                            else -> "Projects"
                                        }
                                    )
                                }
                            }
                        } else {
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.Bold)) {
                                    append("We")
                                }
                                withStyle(SpanStyle(color = BrandPink, fontWeight = FontWeight.Bold)) {
                                    append("Animate")
                                }
                            }
                        },
                        fontFamily = DisplayFontFamily,
                        fontSize = if (isWide) 24.sp else 27.sp,
                        letterSpacing = (-0.6).sp,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isWide && state.navTab != HomeNavTab.TEMPLATES) {
                        IconButton(
                            onClick = viewModel::toggleSearch,
                            modifier = Modifier.testTag("home_search_toggle"),
                        ) {
                            Icon(
                                imageVector = if (state.isSearchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = if (state.isSearchActive) "Close Search" else "Search",
                                tint = if (state.isSearchActive) BrandPink else TextPrimary,
                            )
                        }
                    }
                    val deskStatus by com.example.desktop.DesktopConnectManager.status.collectAsStateWithLifecycle()
                    val deskRunning = deskStatus.state == com.example.desktop.DesktopServerState.RUNNING
                    IconButton(
                        onClick = { com.example.desktop.DesktopConnectManager.setShowSheet(true) },
                        modifier = Modifier.testTag("home_desktop_connect_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Computer,
                            contentDescription = if (deskRunning) "Desktop Connect (Live)" else "Desktop Connect",
                            tint = if (deskRunning) Color(0xFF22C55E) else TextSecondary,
                        )
                    }
                    if (!isWide) {
                        IconButton(
                            onClick = { showCloudSheet = true },
                            modifier = Modifier.testTag("home_cloud_backup_button"),
                        ) {
                            Icon(Icons.Rounded.CloudDone, contentDescription = "Cloud Backup", tint = OnionPrevBlue)
                        }
                        IconButton(
                            onClick = { importBackupLauncher.launch(arrayOf("application/octet-stream", "*/*")) },
                            modifier = Modifier.testTag("home_import_backup_button"),
                        ) {
                            Icon(Icons.Rounded.FileOpen, contentDescription = "Import Backup (.weanim)", tint = TextSecondary)
                        }
                        Box {
                            IconButton(onClick = { sortMenuExpanded = true }) {
                                Icon(Icons.Rounded.Sort, contentDescription = "Sort Projects", tint = TextSecondary)
                            }
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false },
                                containerColor = StudioSurfaceHigh,
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Most Recent", color = if (state.sortOrder == ProjectSort.RECENT) BrandPink else TextPrimary) },
                                    onClick = { viewModel.setSortOrder(ProjectSort.RECENT); sortMenuExpanded = false },
                                )
                                DropdownMenuItem(
                                    text = { Text("Name (A–Z)", color = if (state.sortOrder == ProjectSort.NAME) BrandPink else TextPrimary) },
                                    onClick = { viewModel.setSortOrder(ProjectSort.NAME); sortMenuExpanded = false },
                                )
                                DropdownMenuItem(
                                    text = { Text("Highest FPS", color = if (state.sortOrder == ProjectSort.FPS) BrandPink else TextPrimary) },
                                    onClick = { viewModel.setSortOrder(ProjectSort.FPS); sortMenuExpanded = false },
                                )
                            }
                        }

                        // Hot-pink accent Studio quick-create button (48dp IconButton touch target)
                        IconButton(
                            onClick = { showNewDialog = true },
                            modifier = Modifier.testTag("header_new_button"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(BrandPink),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Animation, contentDescription = "New Animation", tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }

            // 2. Segmented Tab Bar: Projects | Movies + Search toggle
            if (state.navTab != HomeNavTab.TEMPLATES && !isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HomeTabItem(
                        label = "Projects",
                        selected = state.topTab == HomeTopTab.PROJECTS,
                        onClick = { viewModel.selectTopTab(HomeTopTab.PROJECTS) },
                        testTag = "tab_projects",
                    )
                    Spacer(Modifier.width(24.dp))
                    HomeTabItem(
                        label = "Movies (${state.movies.size})",
                        selected = state.topTab == HomeTopTab.MOVIES,
                        onClick = { viewModel.selectTopTab(HomeTopTab.MOVIES) },
                        testTag = "tab_movies",
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = viewModel::toggleSearch,
                        modifier = Modifier.testTag("home_search_toggle"),
                    ) {
                        Icon(
                            imageVector = if (state.isSearchActive) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Search",
                            tint = if (state.isSearchActive) BrandPink else TextPrimary,
                        )
                    }
                }
            }

            // Expandable Search Bar
            AnimatedVisibility(visible = state.isSearchActive) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::setSearchQuery,
                    placeholder = { Text("Search animations or movies…", color = TextTertiary) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = TextSecondary) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("home_search_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPink,
                        unfocusedBorderColor = StudioOutline,
                        focusedContainerColor = StudioSurface,
                        unfocusedContainerColor = StudioSurface,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = BrandPink,
                    ),
                )
            }

            // Scrollable Folder chips + Aspect Ratio smart filters on Projects tab (compact; wide screen puts these in sidebar)
            if (!isWide && state.navTab != HomeNavTab.TEMPLATES && state.topTab == HomeTopTab.PROJECTS) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilterChip(
                            selected = state.selectedFolder == null,
                            onClick = { viewModel.selectFolder(null) },
                            label = { Text("All", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandPink.copy(alpha = 0.22f),
                                selectedLabelColor = BrandPink,
                            ),
                            modifier = Modifier.testTag("folder_chip_all"),
                        )
                        state.folders.forEach { folder ->
                            FilterChip(
                                selected = state.selectedFolder == folder,
                                onClick = {
                                    viewModel.selectFolder(if (state.selectedFolder == folder) null else folder)
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Folder,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp),
                                        tint = if (state.selectedFolder == folder) BrandPink else TextSecondary,
                                    )
                                },
                                label = { Text(folder, fontSize = 12.sp, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BrandPink.copy(alpha = 0.22f),
                                    selectedLabelColor = BrandPink,
                                ),
                                modifier = Modifier.testTag("folder_chip_$folder"),
                            )
                        }
                        FilterChip(
                            selected = false,
                            onClick = {
                                newFolderName = ""
                                showNewFolderDialog = true
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(15.dp), tint = BrandPink)
                            },
                            label = { Text("+ Folder", fontSize = 12.sp, color = BrandPink) },
                            modifier = Modifier.testTag("folder_chip_add"),
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AspectFilter.entries.forEach { filter ->
                            val selected = state.aspectFilter == filter
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) Color.White.copy(alpha = 0.14f) else StudioSurface,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) Color.White.copy(alpha = 0.45f) else StudioOutlineSubtle,
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable { viewModel.setAspectFilter(filter) }
                                    .testTag("aspect_filter_${filter.name.lowercase()}"),
                            ) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontSize = 10.5.sp,
                                    ),
                                    color = if (selected) TextPrimary else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }

            // 3. Main Content Grid
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                when {
                    state.isLoading -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = BrandPink)
                        }
                    }

                    state.navTab == HomeNavTab.TEMPLATES -> {
                        TemplatesGrid(
                            isWide = isWide,
                            onUseTemplate = { key, title, fps ->
                                viewModel.createFromTemplate(key, title, fps) { id ->
                                    onOpenProject(id)
                                }
                            },
                        )
                    }

                    state.topTab == HomeTopTab.PROJECTS -> {
                        if (state.projects.isEmpty()) {
                            EmptyStudioState(
                                icon = Icons.Rounded.Animation,
                                title = "No animations yet",
                                hint = "Tap the pink + button below to draw your first cartoon frame by frame.",
                                ctaLabel = "Create Animation",
                                onCta = { showNewDialog = true },
                            )
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = if (isWide) 210.dp else 156.dp),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (isWide) 24.dp else 104.dp),
                                horizontalArrangement = Arrangement.spacedBy(if (isWide) 16.dp else 12.dp),
                                verticalArrangement = Arrangement.spacedBy(if (isWide) 18.dp else 16.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(state.projects, key = { it.id }) { project ->
                                    val assignedFolder = state.projectFolderMap[project.id]
                                    ProjectGridCard(
                                        project = project,
                                        folderLabel = assignedFolder,
                                        availableFolders = state.folders,
                                        onAssignFolder = { folder -> viewModel.assignProjectToFolder(project.id, folder) },
                                        onClick = { onOpenProject(project.id) },
                                        onRename = { renameTarget = project },
                                        onDuplicate = { viewModel.duplicateProject(project.id) },
                                        onExportBackup = {
                                            viewModel.exportProjectBackup(project.id) { file, title ->
                                                ProjectBackupManager.shareBackupFile(context, file, title)
                                            }
                                        },
                                        onDelete = { deleteProjectTarget = project },
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        if (state.movies.isEmpty()) {
                            EmptyStudioState(
                                icon = Icons.Rounded.VideoLibrary,
                                title = "No exported movies yet",
                                hint = "Open any animation project and tap Export to render a smooth GIF or MP4 video.",
                                ctaLabel = "View Projects",
                                onCta = { viewModel.selectTopTab(HomeTopTab.PROJECTS) },
                            )
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = if (isWide) 210.dp else 156.dp),
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (isWide) 24.dp else 104.dp),
                                horizontalArrangement = Arrangement.spacedBy(if (isWide) 16.dp else 12.dp),
                                verticalArrangement = Arrangement.spacedBy(if (isWide) 18.dp else 16.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(state.movies, key = { it.id }) { movie ->
                                    MovieGridCard(
                                        movie = movie,
                                        onClick = { activeMovie = movie },
                                        onDelete = { deleteMovieTarget = movie },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // 4. Floating Studio Bottom Nav Bar (compact phone layout only)
        if (!isWide) {
            StudioBottomNavBar(
                activeTab = state.navTab,
                onSelectTab = viewModel::selectNavTab,
                onCreateNew = { showNewDialog = true },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (isWide) 20.dp else 96.dp),
        )
    }

    if (showNewDialog) {
        NewProjectDialog(
            onDismiss = { showNewDialog = false },
            onCreate = { title, preset, fps, bg, frames, template ->
                showNewDialog = false
                viewModel.createProject(title, preset, fps, bg, frames, template) { id ->
                    onOpenProject(id)
                }
            },
        )
    }

    renameTarget?.let { target ->
        RenameProjectDialog(
            currentTitle = target.title,
            onDismiss = { renameTarget = null },
            onConfirm = { newTitle ->
                viewModel.renameProject(target.id, newTitle)
                renameTarget = null
            },
        )
    }

    activeMovie?.let { movie ->
        MoviePlayerDialog(
            movie = movie,
            onDismiss = { activeMovie = null },
            onDelete = {
                activeMovie = null
                deleteMovieTarget = movie
            },
        )
    }

    deleteProjectTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteProjectTarget = null },
            containerColor = StudioSurfaceHigh,
            title = { Text("Delete Animation?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "\"${target.title}\" and all its frames will be permanently removed from this device.",
                    color = TextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteProject(target.id)
                        deleteProjectTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioError),
                    modifier = Modifier.testTag("confirm_delete_project"),
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteProjectTarget = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }

    deleteMovieTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteMovieTarget = null },
            containerColor = StudioSurfaceHigh,
            title = { Text("Delete Exported Movie?", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Remove \"${target.title}\" (${target.format.extension.uppercase()}) from your movies library?",
                    color = TextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteMovie(target)
                        deleteMovieTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioError),
                    modifier = Modifier.testTag("confirm_delete_movie"),
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteMovieTarget = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            containerColor = StudioSurfaceHigh,
            title = { Text("New Folder", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it.take(18) },
                    placeholder = { Text("e.g. Character Tests", color = TextTertiary) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPink,
                        unfocusedBorderColor = StudioOutline,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = BrandPink,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("new_folder_input"),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createFolder(newFolderName)
                        showNewFolderDialog = false
                    },
                    enabled = newFolderName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                    modifier = Modifier.testTag("create_folder_confirm"),
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showNewFolderDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }

    if (showCloudSheet) {
        CloudBackupSheet(
            localProjects = state.allProjects,
            onRestoredProject = { id ->
                showCloudSheet = false
                onOpenProject(id)
            },
            onDismiss = { showCloudSheet = false },
        )
    }
}

@Composable
private fun HomeWideSidebar(
    widthDp: Int,
    navTab: HomeNavTab,
    topTab: HomeTopTab,
    movieCount: Int,
    projectCount: Int,
    folders: List<String>,
    selectedFolder: String?,
    sortOrder: ProjectSort,
    aspectFilter: AspectFilter,
    onCreateNew: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenCloudBackup: () -> Unit,
    onSelectProjects: () -> Unit,
    onSelectMovies: () -> Unit,
    onSelectTemplates: () -> Unit,
    onSelectFolder: (String?) -> Unit,
    onAddFolder: () -> Unit,
    onSelectSort: (ProjectSort) -> Unit,
    onSelectAspect: (AspectFilter) -> Unit,
) {
    val isProjectsView = navTab != HomeNavTab.TEMPLATES && topTab == HomeTopTab.PROJECTS
    val isMoviesView = navTab != HomeNavTab.TEMPLATES && topTab == HomeTopTab.MOVIES

    Surface(
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutlineSubtle),
        modifier = Modifier
            .width(widthDp.dp)
            .fillMaxHeight(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Brand wordmark
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = TextPrimary, fontWeight = FontWeight.Bold)) { append("We") }
                    withStyle(SpanStyle(color = BrandPink, fontWeight = FontWeight.Bold)) { append("Animate") }
                },
                fontFamily = DisplayFontFamily,
                fontSize = 24.sp,
                letterSpacing = (-0.5).sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Text(
                text = "STUDIO PRO",
                color = TextTertiary,
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = onCreateNew,
                colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("wide_home_new_btn"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("New Animation", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    onClick = onImportBackup,
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutline),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("home_import_backup_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Rounded.FileOpen, contentDescription = "Import Backup", tint = TextSecondary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Import", color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
                Surface(
                    onClick = onOpenCloudBackup,
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("home_cloud_backup_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Rounded.CloudDone, contentDescription = "Cloud Backup", tint = OnionPrevBlue, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Cloud", color = TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    }
                }
            }

            HorizontalDivider(color = StudioOutlineSubtle, modifier = Modifier.padding(vertical = 4.dp))

            WideHomeNavRow(
                icon = Icons.Rounded.GridView,
                label = "Projects ($projectCount)",
                selected = isProjectsView && selectedFolder == null,
                testTag = "wide_nav_projects",
                onClick = { onSelectFolder(null) },
            )
            WideHomeNavRow(
                icon = Icons.Rounded.Movie,
                label = "Movies ($movieCount)",
                selected = isMoviesView,
                testTag = "wide_nav_movies",
                onClick = onSelectMovies,
            )
            WideHomeNavRow(
                icon = Icons.Rounded.RocketLaunch,
                label = "Templates",
                selected = navTab == HomeNavTab.TEMPLATES,
                testTag = "wide_nav_templates",
                onClick = onSelectTemplates,
            )

            // Folders section
            HorizontalDivider(color = StudioOutlineSubtle, modifier = Modifier.padding(vertical = 4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "FOLDERS",
                    color = TextTertiary,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
                IconButton(
                    onClick = onAddFolder,
                    modifier = Modifier.testTag("folder_chip_add"),
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New Folder", tint = BrandPink, modifier = Modifier.size(18.dp))
                }
            }
            WideHomeNavRow(
                icon = Icons.Rounded.Folder,
                label = "All Projects",
                selected = isProjectsView && selectedFolder == null,
                testTag = "folder_chip_all",
                onClick = { onSelectFolder(null) },
            )
            folders.forEach { folder ->
                WideHomeNavRow(
                    icon = Icons.Rounded.Folder,
                    label = folder,
                    selected = isProjectsView && selectedFolder == folder,
                    testTag = "folder_chip_$folder",
                    onClick = { onSelectFolder(if (selectedFolder == folder) null else folder) },
                )
            }

            if (isProjectsView || isMoviesView) {
                HorizontalDivider(color = StudioOutlineSubtle, modifier = Modifier.padding(vertical = 4.dp))

                Text(
                    text = "SORT",
                    color = TextTertiary,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    listOf(
                        ProjectSort.RECENT to "New",
                        ProjectSort.NAME to "A-Z",
                        ProjectSort.FPS to "FPS",
                    ).forEach { (sort, lbl) ->
                        val active = sortOrder == sort
                        Surface(
                            onClick = { onSelectSort(sort) },
                            shape = RoundedCornerShape(9.dp),
                            color = if (active) BrandPink.copy(alpha = 0.2f) else StudioSurfaceHigh,
                            border = BorderStroke(1.dp, if (active) BrandPink else StudioOutline),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(lbl, color = if (active) BrandPink else TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            if (isProjectsView) {
                Spacer(Modifier.height(4.dp))

                Text(
                    text = "FORMAT",
                    color = TextTertiary,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AspectFilter.entries.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { af ->
                                val active = aspectFilter == af
                                Surface(
                                    onClick = { onSelectAspect(af) },
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (active) OnionPrevBlue.copy(alpha = 0.2f) else StudioSurfaceHigh,
                                    border = BorderStroke(1.dp, if (active) OnionPrevBlue else StudioOutline),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("aspect_filter_${af.name.lowercase()}"),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(af.label, color = if (active) OnionPrevBlue else TextSecondary, fontFamily = MonoFontFamily, fontSize = 10.5.sp)
                                    }
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WideHomeNavRow(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) BrandPink.copy(alpha = 0.18f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, BrandPink.copy(alpha = 0.55f)) else null,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = label, tint = if (selected) BrandPink else TextSecondary, modifier = Modifier.size(19.dp))
            Text(
                text = label,
                color = if (selected) TextPrimary else TextSecondary,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HomeTabItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) TextPrimary else TextTertiary,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .width(if (selected) 56.dp else 0.dp)
                .height(3.dp)
                .clip(RoundedCornerShape(99.dp))
                .background(if (selected) BrandPink else Color.Transparent),
        )
    }
}

@Composable
private fun ProjectGridCard(
    project: ProjectSummary,
    folderLabel: String? = null,
    availableFolders: List<String> = emptyList(),
    onAssignFolder: (String?) -> Unit = {},
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onExportBackup: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val thumbBitmap = remember(project.thumbnailPath, project.updatedAt) {
        project.thumbnailPath?.let { path ->
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("project_card_${project.id}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(project.backgroundColorArgb))
                .border(1.dp, StudioOutlineSubtle, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick),
        ) {
            if (thumbBitmap != null) {
                Image(
                    bitmap = thumbBitmap.asImageBitmap(),
                    contentDescription = project.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Animation, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(36.dp))
                }
            }

            if (!folderLabel.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xCC111118),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = null, tint = BrandPink, modifier = Modifier.size(11.dp))
                        Text(
                            text = folderLabel,
                            color = Color.White,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }

            // Duration + FPS Pill Badge (matching WeAnimate mockup!)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xCC111118),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                    Text(
                        text = project.formattedDurationBadge(),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, start = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = project.title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onClick),
            )
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("project_menu_${project.id}"),
                ) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More Options", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = StudioSurfaceHigh,
                ) {
                    DropdownMenuItem(
                        text = { Text("Edit", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, tint = BrandPink) },
                        onClick = { menuExpanded = false; onClick() },
                    )
                    DropdownMenuItem(
                        text = { Text("Rename", color = TextPrimary) },
                        onClick = { menuExpanded = false; onRename() },
                    )
                    DropdownMenuItem(
                        text = { Text("Duplicate", color = TextPrimary) },
                        onClick = { menuExpanded = false; onDuplicate() },
                    )
                    DropdownMenuItem(
                        text = { Text("Export Backup (.weanim)", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Rounded.Archive, contentDescription = null, tint = TextSecondary) },
                        onClick = { menuExpanded = false; onExportBackup() },
                    )
                    if (availableFolders.isNotEmpty()) {
                        HorizontalDivider(color = StudioOutline.copy(alpha = 0.5f))
                        availableFolders.forEach { folder ->
                            val isCurrent = folder == folderLabel
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (isCurrent) "Remove from $folder" else "Move to $folder",
                                        color = if (isCurrent) BrandPink else TextPrimary,
                                        fontSize = 13.sp,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Folder,
                                        contentDescription = null,
                                        tint = if (isCurrent) BrandPink else TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onAssignFolder(if (isCurrent) null else folder)
                                },
                            )
                        }
                        HorizontalDivider(color = StudioOutline.copy(alpha = 0.5f))
                    }
                    DropdownMenuItem(
                        text = { Text("Delete", color = StudioError) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null, tint = StudioError) },
                        onClick = { menuExpanded = false; onDelete() },
                    )
                }
            }
        }
    }
}

@Composable
private fun MovieGridCard(
    movie: ExportedMovie,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val thumb = remember(movie.thumbnailPath) {
        movie.thumbnailPath?.let { p -> File(p).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) } }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("movie_card_${movie.id}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(16.dp))
                .background(StudioSurfaceHigh)
                .border(1.dp, StudioOutline, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick),
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = movie.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            // Format pill badge top-left
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = when (movie.format) {
                    ExportFormat.GIF -> Color(0xCC06B6D4)
                    ExportFormat.SPRITE_SHEET -> Color(0xCC8B5CF6)
                    ExportFormat.TIMELAPSE -> Color(0xCCF59E0B)
                    ExportFormat.MP4 -> BrandPink
                },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = when (movie.format) {
                            ExportFormat.GIF -> Icons.Rounded.Gif
                            ExportFormat.SPRITE_SHEET -> Icons.Rounded.GridView
                            ExportFormat.TIMELAPSE -> Icons.Rounded.Timelapse
                            ExportFormat.MP4 -> Icons.Rounded.Movie
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = if (movie.format == ExportFormat.TIMELAPSE) "TL" else movie.format.extension.uppercase(),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            // Center play icon
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color(0xAA0D0D12)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play Movie", tint = Color.White, modifier = Modifier.size(26.dp))
            }
            // Size + duration bottom-right
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xCC111118),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
            ) {
                Text(
                    text = "${movie.formattedDuration()} · ${movie.formattedSize()}",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontFamily = MonoFontFamily,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, start = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(movie.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${movie.width}×${movie.height} · ${movie.fps} fps", style = MaterialTheme.typography.labelSmall, fontFamily = MonoFontFamily, color = TextSecondary)
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("movie_delete_${movie.id}"),
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = "Delete Movie", tint = TextSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun TemplatesGrid(
    isWide: Boolean = false,
    onUseTemplate: (templateKey: String, title: String, fps: Int) -> Unit,
) {
    val starters = remember { StarterProjects.allStarters() }
    val keys = listOf("run_cycle", "bouncing_ball", "cute_cat", "sunset_vibes")
    val descriptions = listOf(
        "12-frame articulated character run cycle with speed lines",
        "Classic Disney-style squash & stretch bounce physics",
        "Cozy breathing animation with floating Zzz letters",
        "Layered sunset sky gradient, water shimmer & birds",
    )

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = if (isWide) 2.dp else 8.dp)) {
            if (!isWide) {
                Text("Starter Templates", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
            }
            Text(
                "Tap any cartoon study to remix, trace, or re-color frame by frame.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = if (isWide) 220.dp else 156.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (isWide) 24.dp else 104.dp),
            horizontalArrangement = Arrangement.spacedBy(if (isWide) 16.dp else 12.dp),
            verticalArrangement = Arrangement.spacedBy(if (isWide) 18.dp else 14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(starters.indices.toList()) { idx ->
                val p = starters[idx]
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StudioSurface,
                    border = BorderStroke(1.dp, StudioOutlineSubtle),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUseTemplate(keys[idx], p.title, p.fps) },
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.1f)
                                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)),
                        ) {
                            ProjectPosterCanvas(
                                project = p,
                                frameIndex = p.frameCount / 3,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(p.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                descriptions[idx],
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${p.frameCount} frames · ${p.fps} fps · Use →",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = MonoFontFamily,
                                color = BrandPink,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyStudioState(
    icon: ImageVector,
    title: String,
    hint: String,
    ctaLabel: String,
    onCta: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(BrandPinkContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = BrandPink, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        Spacer(Modifier.height(6.dp))
        Text(hint, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = onCta,
            colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
            shape = RoundedCornerShape(12.dp),
        ) {
            Text(ctaLabel, color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun StudioBottomNavBar(
    activeTab: HomeNavTab,
    onSelectTab: (HomeNavTab) -> Unit,
    onCreateNew: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            color = StudioSurface,
            border = BorderStroke(0.5.dp, StudioOutlineSubtle),
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceAround,
            ) {
                BottomNavSlot(
                    label = "Home",
                    icon = if (activeTab == HomeNavTab.HOME) Icons.Rounded.Home else Icons.Outlined.Home,
                    selected = activeTab == HomeNavTab.HOME,
                    onClick = { onSelectTab(HomeNavTab.HOME) },
                    testTag = "nav_home",
                )
                BottomNavSlot(
                    label = "Templates",
                    icon = if (activeTab == HomeNavTab.TEMPLATES) Icons.Rounded.RocketLaunch else Icons.Outlined.RocketLaunch,
                    selected = activeTab == HomeNavTab.TEMPLATES,
                    onClick = { onSelectTab(HomeNavTab.TEMPLATES) },
                    testTag = "nav_templates",
                )
                Spacer(Modifier.width(64.dp)) // Reserved for centered oversized '+' FAB
                BottomNavSlot(
                    label = "Movies",
                    icon = if (activeTab == HomeNavTab.MOVIES) Icons.Rounded.Movie else Icons.Outlined.Movie,
                    selected = activeTab == HomeNavTab.MOVIES,
                    onClick = { onSelectTab(HomeNavTab.MOVIES) },
                    testTag = "nav_movies",
                )
                BottomNavSlot(
                    label = "Search",
                    icon = if (activeTab == HomeNavTab.SEARCH) Icons.Rounded.Search else Icons.Outlined.Search,
                    selected = activeTab == HomeNavTab.SEARCH,
                    onClick = { onSelectTab(HomeNavTab.SEARCH) },
                    testTag = "nav_search",
                )
            }
        }

        // Centered floating oversized Hot-Pink '+' button matching the mockup!
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-18).dp)
                .size(62.dp)
                .shadow(16.dp, CircleShape, ambientColor = BrandPink, spotColor = BrandPink)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(listOf(BrandPinkBright, BrandPink))
                )
                .clickable(onClick = onCreateNew)
                .testTag("fab_new_project"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "New Animation",
                tint = Color.White,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

@Composable
private fun BottomNavSlot(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val tint = if (selected) BrandPink else TextSecondary
    Column(
        modifier = Modifier
            .width(64.dp)
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}
