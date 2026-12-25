package com.example

import com.example.ui.components.TOOL_SEARCH_HIGHLIGHT_DURATION_MS
import com.example.ui.components.buildStudioToolCatalog
import com.example.ui.components.filterToolSearchEntries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolSearchTest {

    @Test
    fun highlightDurationIsFiveSeconds() {
        assertEquals(5_000L, TOOL_SEARCH_HIGHLIGHT_DURATION_MS)
    }

    @Test
    fun catalogEntriesHaveUniqueNonBlankIdsAndTitles() {
        val catalog = buildStudioToolCatalog()
        assertTrue("Catalog should contain studio tools", catalog.isNotEmpty())
        val ids = catalog.map { it.id }
        assertEquals("Tool IDs must be unique", ids.size, ids.toSet().size)
        assertTrue(catalog.all { it.id.isNotBlank() && it.title.isNotBlank() })
    }

    @Test
    fun blankQueryReturnsFullCatalog() {
        val catalog = buildStudioToolCatalog()
        assertEquals(catalog, filterToolSearchEntries(catalog, "   "))
    }

    @Test
    fun searchMatchesKeywordsAndRanksPrefixFirst() {
        val catalog = buildStudioToolCatalog()

        val rulerResults = filterToolSearchEntries(catalog, "ruler")
        assertTrue(rulerResults.isNotEmpty())
        assertEquals("draw_ruler", rulerResults.first().id)

        val straightEdgeResults = filterToolSearchEntries(catalog, "straight edge")
        assertTrue(straightEdgeResults.any { it.id == "draw_ruler" })

        val ghostResults = filterToolSearchEntries(catalog, "ghost")
        assertTrue(ghostResults.any { it.id == "stg_onion" })

        val cloneResults = filterToolSearchEntries(catalog, "clone")
        val cloneIds = cloneResults.map { it.id }.toSet()
        assertTrue(cloneIds.contains("tl_clone_frame"))
        assertTrue(cloneIds.contains("txt_dup"))
    }

    @Test
    fun onionToolUsesCustomOnionDrawable() {
        val onion = buildStudioToolCatalog().firstOrNull { it.id == "stg_onion" }
        assertEquals(R.drawable.ic_onion_skin, onion?.iconRes)
    }

    @Test
    fun unmatchedQueryReturnsEmptyList() {
        val catalog = buildStudioToolCatalog()
        assertTrue(filterToolSearchEntries(catalog, "zzznonexistenttoolzzz").isEmpty())
    }

    @Test
    fun recentToolsMovesToFrontDeduplicatesAndCaps() {
        var recent = emptyList<String>()
        listOf("a", "b", "c", "d", "e", "f", "g", "c", "").forEach { id ->
            recent = com.example.ui.components.updateRecentToolIds(recent, id, maxCount = 6)
        }
        assertEquals(listOf("c", "g", "f", "e", "d", "b"), recent)
    }

    @Test
    fun togglePinnedToolIdPinsUnpinsAndCaps() {
        var pinned = emptyList<String>()
        pinned = com.example.ui.components.togglePinnedToolId(pinned, "draw_ruler", maxCount = 3)
        pinned = com.example.ui.components.togglePinnedToolId(pinned, "stg_onion", maxCount = 3)
        pinned = com.example.ui.components.togglePinnedToolId(pinned, "", maxCount = 3)
        assertEquals(listOf("stg_onion", "draw_ruler"), pinned)

        // Toggle existing removes it
        pinned = com.example.ui.components.togglePinnedToolId(pinned, "draw_ruler", maxCount = 3)
        assertEquals(listOf("stg_onion"), pinned)

        // Cap at maxCount
        pinned = com.example.ui.components.togglePinnedToolId(pinned, "a", maxCount = 3)
        pinned = com.example.ui.components.togglePinnedToolId(pinned, "b", maxCount = 3)
        pinned = com.example.ui.components.togglePinnedToolId(pinned, "c", maxCount = 3)
        assertEquals(listOf("c", "b", "a"), pinned)
    }
}
