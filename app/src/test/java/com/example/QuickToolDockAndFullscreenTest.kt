package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.QuickToolDockEdge
import com.example.ui.components.anchorNormalized
import com.example.ui.components.computeFitCanvasBounds
import com.example.ui.components.loadQuickToolDockEdge
import com.example.ui.components.resolveDockEdgeFromDrag
import com.example.ui.components.saveQuickToolDockEdge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QuickToolDockAndFullscreenTest {

    @Test
    fun dockEdge_orientationAndAnchorsAreConsistent() {
        assertTrue(QuickToolDockEdge.TOP.isHorizontal)
        assertTrue(QuickToolDockEdge.BOTTOM.isHorizontal)
        assertFalse(QuickToolDockEdge.LEFT.isHorizontal)
        assertFalse(QuickToolDockEdge.RIGHT.isHorizontal)

        for (edge in QuickToolDockEdge.entries) {
            val anchor = edge.anchorNormalized()
            assertEquals(edge, resolveDockEdgeFromDrag(anchor.x, anchor.y))
        }
    }

    @Test
    fun resolveDockEdgeFromDrag_snapsToNearestEdgeAndClampsBounds() {
        assertEquals(QuickToolDockEdge.TOP, resolveDockEdgeFromDrag(0.5f, 0.05f))
        assertEquals(QuickToolDockEdge.BOTTOM, resolveDockEdgeFromDrag(0.5f, 0.96f))
        assertEquals(QuickToolDockEdge.LEFT, resolveDockEdgeFromDrag(0.04f, 0.45f))
        assertEquals(QuickToolDockEdge.RIGHT, resolveDockEdgeFromDrag(0.95f, 0.48f))

        // Out-of-bounds drag coordinates clamp cleanly to nearest edge
        assertEquals(QuickToolDockEdge.TOP, resolveDockEdgeFromDrag(0.4f, -0.5f))
        assertEquals(QuickToolDockEdge.BOTTOM, resolveDockEdgeFromDrag(0.4f, 1.8f))
        assertEquals(QuickToolDockEdge.LEFT, resolveDockEdgeFromDrag(-0.3f, 0.5f))
        assertEquals(QuickToolDockEdge.RIGHT, resolveDockEdgeFromDrag(1.4f, 0.5f))
    }

    @Test
    fun dockEdgePersistence_savesLoadsAndRecoversFromInvalidValue() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        for (edge in QuickToolDockEdge.entries) {
            saveQuickToolDockEdge(context, edge)
            assertEquals(edge, loadQuickToolDockEdge(context))
        }

        // Corrupted/unknown stored string safely falls back to LEFT
        context.getSharedPreferences("weanimate_studio_ui_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("quick_tool_dock_edge", "INVALID_EDGE")
            .apply()
        assertEquals(QuickToolDockEdge.LEFT, loadQuickToolDockEdge(context))
    }

    @Test
    fun computeFitCanvasBounds_fillsConstrainingEdgeWithoutStretching() {
        // 1:1 square inside tall portrait phone -> exact full width
        val (w1, h1) = computeFitCanvasBounds(412f, 915f, 1f)
        assertEquals(412f, w1, 0.01f)
        assertEquals(412f, h1, 0.01f)

        // 1:1 square inside wide landscape phone -> exact full height
        val (w2, h2) = computeFitCanvasBounds(915f, 412f, 1f)
        assertEquals(412f, w2, 0.01f)
        assertEquals(412f, h2, 0.01f)

        // 16:9 canvas inside landscape viewport -> exact full height, preserves 16:9 ratio
        val (w3, h3) = computeFitCanvasBounds(915f, 412f, 16f / 9f)
        assertEquals(412f, h3, 0.01f)
        assertEquals(16f / 9f, w3 / h3, 0.001f)
        assertTrue(w3 <= 915f)

        // 9:16 vertical canvas inside tall portrait viewport -> exact full width, preserves 9:16 ratio
        val (w4, h4) = computeFitCanvasBounds(412f, 915f, 9f / 16f)
        assertEquals(412f, w4, 0.01f)
        assertEquals(9f / 16f, w4 / h4, 0.001f)
        assertTrue(h4 <= 915f)
    }
}
