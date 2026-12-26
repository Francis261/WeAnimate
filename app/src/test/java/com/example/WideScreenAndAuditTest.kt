package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ExportFormat
import com.example.data.model.ExportedMovie
import com.example.data.sample.StarterProjects
import com.example.ui.components.ScreenFormFactor
import com.example.ui.components.WideInspectorTab
import com.example.ui.components.classifyFormFactor
import com.example.viewmodel.AspectFilter
import com.example.viewmodel.HomeNavTab
import com.example.viewmodel.HomeTopTab
import com.example.viewmodel.HomeUiState
import com.example.viewmodel.HomeViewModel
import com.example.viewmodel.ProjectSort
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WideScreenAndAuditTest {

    @Test
    fun formFactorBreakpoints_andInspectorWidths_scaleProperly() {
        assertEquals(ScreenFormFactor.COMPACT, classifyFormFactor(360.dp))
        assertEquals(ScreenFormFactor.COMPACT, classifyFormFactor(599.dp))
        assertFalse(ScreenFormFactor.COMPACT.isWideScreen)
        assertFalse(ScreenFormFactor.COMPACT.showLabeledLeftRail)

        assertEquals(ScreenFormFactor.MEDIUM, classifyFormFactor(600.dp))
        assertEquals(ScreenFormFactor.MEDIUM, classifyFormFactor(959.dp))
        assertTrue(ScreenFormFactor.MEDIUM.isWideScreen)
        assertFalse(ScreenFormFactor.MEDIUM.showLabeledLeftRail)

        assertEquals(ScreenFormFactor.EXPANDED, classifyFormFactor(960.dp))
        assertEquals(ScreenFormFactor.EXPANDED, classifyFormFactor(1279.dp))
        assertTrue(ScreenFormFactor.EXPANDED.isWideScreen)
        assertTrue(ScreenFormFactor.EXPANDED.showLabeledLeftRail)

        assertEquals(ScreenFormFactor.TV_DESKTOP, classifyFormFactor(1280.dp))
        assertEquals(ScreenFormFactor.TV_DESKTOP, classifyFormFactor(1920.dp))
        assertTrue(ScreenFormFactor.TV_DESKTOP.isWideScreen)
        assertTrue(ScreenFormFactor.TV_DESKTOP.showLabeledLeftRail)

        assertEquals(0.dp, ScreenFormFactor.COMPACT.rightInspectorWidth)
        assertTrue(ScreenFormFactor.MEDIUM.rightInspectorWidth > 0.dp)
        assertTrue(ScreenFormFactor.EXPANDED.rightInspectorWidth > ScreenFormFactor.MEDIUM.rightInspectorWidth)
        assertTrue(ScreenFormFactor.TV_DESKTOP.rightInspectorWidth > ScreenFormFactor.EXPANDED.rightInspectorWidth)
    }

    @Test
    fun wideInspectorTabs_includeStudioInExpectedOrder() {
        val tabs = WideInspectorTab.entries
        assertEquals(
            listOf(
                WideInspectorTab.TOOLS,
                WideInspectorTab.LAYERS,
                WideInspectorTab.SCENES,
                WideInspectorTab.STUDIO,
                WideInspectorTab.AI,
            ),
            tabs,
        )
        assertEquals("Studio", WideInspectorTab.STUDIO.label)
    }

    @Test
    fun homeViewModel_selectNavTabSearch_exitsTemplatesOntoProjects() {
        withHomeViewModel { vm ->
            vm.selectNavTab(HomeNavTab.TEMPLATES)
            val afterTemplates = awaitState(vm) { it.navTab == HomeNavTab.TEMPLATES }
            assertEquals(HomeNavTab.TEMPLATES, afterTemplates.navTab)

            vm.selectNavTab(HomeNavTab.SEARCH)
            val afterSearch = awaitState(vm) {
                it.navTab == HomeNavTab.SEARCH && it.topTab == HomeTopTab.PROJECTS && it.isSearchActive
            }
            assertEquals(HomeNavTab.SEARCH, afterSearch.navTab)
            assertEquals(HomeTopTab.PROJECTS, afterSearch.topTab)
            assertTrue(afterSearch.isSearchActive)
        }
    }

    @Test
    fun homeViewModel_allProjectsStaysUnfiltered_andDeleteCleansFolderMap() {
        withHomeViewModel { vm ->
            val alpha = StarterProjects.createBlankProject(
                title = "Alpha Square",
                fps = 12,
                aspectRatio = 1f,
                backgroundColorArgb = 0xFFFFFFFFL,
            )
            val beta = StarterProjects.createBlankProject(
                title = "Beta Wide",
                fps = 24,
                aspectRatio = 16f / 9f,
                backgroundColorArgb = 0xFFFFFFFFL,
            )
            runBlocking(Dispatchers.IO) {
                vm.repository.saveProject(alpha, generateThumbnail = false)
                vm.repository.saveProject(beta, generateThumbnail = false)
            }

            awaitState(vm) { state ->
                state.allProjects.any { it.id == alpha.id } && state.allProjects.any { it.id == beta.id }
            }

            vm.createFolder("AuditFolder")
            vm.assignProjectToFolder(alpha.id, "AuditFolder")
            vm.setAspectFilter(AspectFilter.SQUARE)
            vm.setSearchQuery("Alpha")

            val filtered = awaitState(vm) { state ->
                state.selectedFolder == "AuditFolder" &&
                    state.searchQuery == "Alpha" &&
                    state.projects.any { it.id == alpha.id } &&
                    state.projects.none { it.id == beta.id }
            }
            assertTrue(filtered.allProjects.any { it.id == alpha.id })
            assertTrue(filtered.allProjects.any { it.id == beta.id })
            assertEquals("AuditFolder", filtered.projectFolderMap[alpha.id])

            vm.setSearchQuery("")
            vm.setAspectFilter(AspectFilter.ALL)
            vm.selectFolder(null)
            vm.deleteProject(alpha.id)

            val afterDelete = awaitState(vm) { state ->
                state.allProjects.none { it.id == alpha.id } && !state.projectFolderMap.containsKey(alpha.id)
            }
            assertNull(afterDelete.projectFolderMap[alpha.id])
        }
    }

    @Test
    fun homeViewModel_sortsMoviesByRecentNameAndFps() {
        withHomeViewModel { vm ->
            val m1 = ExportedMovie(
                id = "m_zeta",
                projectId = "p1",
                title = "Zeta Clip",
                format = ExportFormat.MP4,
                filePath = "/tmp/zeta.mp4",
                thumbnailPath = null,
                width = 1280,
                height = 720,
                fps = 24,
                frameCount = 24,
                fileSizeBytes = 1024L,
                createdAt = 1_000L,
            )
            val m2 = ExportedMovie(
                id = "m_alpha",
                projectId = "p2",
                title = "Alpha Clip",
                format = ExportFormat.GIF,
                filePath = "/tmp/alpha.gif",
                thumbnailPath = null,
                width = 640,
                height = 640,
                fps = 12,
                frameCount = 12,
                fileSizeBytes = 2048L,
                createdAt = 3_000L,
            )
            val m3 = ExportedMovie(
                id = "m_mid",
                projectId = "p3",
                title = "Middle Clip",
                format = ExportFormat.MP4,
                filePath = "/tmp/mid.mp4",
                thumbnailPath = null,
                width = 1280,
                height = 720,
                fps = 60,
                frameCount = 60,
                fileSizeBytes = 4096L,
                createdAt = 2_000L,
            )
            runBlocking(Dispatchers.IO) {
                vm.repository.recordExportedMovie(m1)
                vm.repository.recordExportedMovie(m2)
                vm.repository.recordExportedMovie(m3)
            }

            val testIds = setOf(m1.id, m2.id, m3.id)
            vm.setSortOrder(ProjectSort.RECENT)
            val recent = awaitState(vm) { state ->
                state.sortOrder == ProjectSort.RECENT && testIds.all { id -> state.movies.any { it.id == id } }
            }
            assertEquals(listOf(m2.id, m3.id, m1.id), recent.movies.filter { it.id in testIds }.map { it.id })

            vm.setSortOrder(ProjectSort.NAME)
            val byName = awaitState(vm) { it.sortOrder == ProjectSort.NAME }
            assertEquals(listOf(m2.id, m3.id, m1.id), byName.movies.filter { it.id in testIds }.map { it.id })

            vm.setSortOrder(ProjectSort.FPS)
            val byFps = awaitState(vm) { it.sortOrder == ProjectSort.FPS }
            assertEquals(listOf(m3.id, m1.id, m2.id), byFps.movies.filter { it.id in testIds }.map { it.id })
        }
    }

    private fun withHomeViewModel(block: (HomeViewModel) -> Unit) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = HomeViewModel(app)
        val store = ViewModelStore()
        store.put("home", vm)
        val collectJob: Job = CoroutineScope(Dispatchers.Default).launch {
            vm.uiState.collect {}
        }
        try {
            block(vm)
        } finally {
            collectJob.cancel()
            store.clear()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun awaitState(
        vm: HomeViewModel,
        timeoutMs: Long = 8_000L,
        predicate: (HomeUiState) -> Boolean,
    ): HomeUiState {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            val current = vm.uiState.value
            if (predicate(current)) return current
            Thread.sleep(20L)
        }
        val last = vm.uiState.value
        throw AssertionError("Timed out waiting for HomeUiState predicate; last=$last")
    }
}
