package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.DrawingTool
import com.example.data.sample.StarterProjects
import com.example.desktop.DesktopCommandRequest
import com.example.desktop.DesktopEditorBridge
import com.example.desktop.DesktopErrorCode
import com.example.desktop.DesktopSessionInfo
import com.example.viewmodel.EditorViewModel
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DesktopEditorBridgeRobolectricTest {

    private fun testSession() = DesktopSessionInfo(
        sessionId = "ds_test_1",
        deviceLabel = "Robolectric Desktop",
        remoteAddress = "127.0.0.1",
        connectedAtMs = System.currentTimeMillis(),
        lastSeenAtMs = System.currentTimeMillis(),
        expiresAtMs = System.currentTimeMillis() + 60_000L,
    )

    private fun <T> runBridge(block: suspend () -> T): T {
        val result = java.util.concurrent.atomic.AtomicReference<Result<T>>()
        val latch = java.util.concurrent.CountDownLatch(1)
        val worker = Thread {
            try {
                result.set(Result.success(runBlocking { block() }))
            } catch (t: Throwable) {
                result.set(Result.failure(t))
            } finally {
                latch.countDown()
            }
        }
        worker.isDaemon = true
        worker.start()
        val deadline = System.currentTimeMillis() + 15_000L
        while (latch.count > 0 && System.currentTimeMillis() < deadline) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            latch.await(15, java.util.concurrent.TimeUnit.MILLISECONDS)
        }
        if (latch.count > 0) {
            worker.interrupt()
            throw AssertionError("Bridge call timed out waiting for main looper")
        }
        return result.get()!!.getOrThrow()
    }

    @Test
    fun bridge_drivesRealEditorViewModel_strokeLayerTimelineUndoRedoSvgAndStaticAssets() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = EditorViewModel(app)
        val project = StarterProjects.createBlankProject(
            title = "Desktop Bridge Smoke",
            fps = 12,
            aspectRatio = 16f / 9f,
            backgroundColorArgb = 0xFFFFFFFFL,
            frameCount = 4,
        )
        runBridge { vm.repository.saveProject(project, generateThumbnail = false) }
        vm.openProject(project.id)
        // Wait for async project load on Robolectric main looper
        var waited = 0
        while (vm.uiState.value.project == null && waited < 80) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(25)
            waited++
        }
        assertNotNull("Project should load into real EditorViewModel", vm.uiState.value.project)

        val bridge = DesktopEditorBridge(
            context = app,
            repositoryProvider = { vm.repository },
            editorViewModelProvider = { vm },
        )
        val sess = testSession()

        // 1. Verify bundled desktop web assets actually exist and load
        val indexAsset = bridge.loadStaticAsset("index.html")
        val jsAsset = bridge.loadStaticAsset("app.js")
        val cssAsset = bridge.loadStaticAsset("styles.css")
        val scAsset = bridge.loadStaticAsset("shortcuts.js")
        assertNotNull("index.html must be bundled", indexAsset)
        assertNotNull("app.js must be bundled", jsAsset)
        assertNotNull("styles.css must be bundled", cssAsset)
        assertNotNull("shortcuts.js must be bundled", scAsset)
        assertTrue(String(indexAsset!!.second).contains("WeAnimate"))
        // Ensure zero hardcoded localStorage token storage in client JS
        val jsText = String(jsAsset!!.second)
        assertFalse("Session token must stay in memory, not localStorage", jsText.contains("localStorage"))
        assertFalse("Session token must stay in memory, not sessionStorage", jsText.contains("sessionStorage"))

        // 2. Verify initial state contains no secrets/API keys
        val initJson = runBridge { bridge.buildInitialState(sess) }.toString().lowercase()
        assertFalse(initJson.contains("apikey"))
        assertFalse(initJson.contains("api_key"))
        assertFalse(initJson.contains("secret"))
        assertFalse(initJson.contains("bearer "))

        // 3. Draw a real stroke on frame 0
        val drawReq = DesktopCommandRequest(
            id = "d1",
            opId = "op_draw_1",
            command = "canvas.draw_stroke",
            params = JSONObject()
                .put("color", "#FF1F71")
                .put("sizeNorm", 0.02)
                .put(
                    "points",
                    JSONArray()
                        .put(JSONObject().put("x", 0.2).put("y", 0.3).put("p", 0.8))
                        .put(JSONObject().put("x", 0.5).put("y", 0.5).put("p", 0.9))
                        .put(JSONObject().put("x", 0.7).put("y", 0.4).put("p", 0.7)),
                ),
        )
        val drawRes = runBridge { bridge.handleCommand(drawReq, sess) }
        assertTrue(drawRes.ok)
        val afterDraw = vm.uiState.value.project!!
        val activeIdx = vm.uiState.value.activeLayerIndex
        assertEquals(1, afterDraw.layers[activeIdx].frames[0].elements.size)
        assertEquals("desktop_connect", afterDraw.layers[activeIdx].frames[0].elements[0].creationSource)

        // 4. Undo & redo round-trip
        val undoRes = runBridge { bridge.handleCommand(DesktopCommandRequest(id = "u1", command = "undo"), sess) }
        assertTrue(undoRes.ok)
        assertEquals(0, vm.uiState.value.project!!.layers[activeIdx].frames[0].elements.size)
        val redoRes = runBridge { bridge.handleCommand(DesktopCommandRequest(id = "r1", command = "redo"), sess) }
        assertTrue(redoRes.ok)
        assertEquals(1, vm.uiState.value.project!!.layers[activeIdx].frames[0].elements.size)

        // 5. Add, rename, lock layer and confirm drawing on locked layer is rejected
        val addLayerRes = runBridge {
            bridge.handleCommand(
                DesktopCommandRequest(id = "l1", command = "layer.add", params = JSONObject().put("name", "Desktop Ink")),
                sess,
            )
        }
        assertTrue(addLayerRes.ok)
        val topIdx = vm.uiState.value.project!!.layers.lastIndex
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "l2", command = "layer.select", params = JSONObject().put("index", topIdx)), sess) }.ok)
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "l3", command = "layer.rename", params = JSONObject().put("index", topIdx).put("name", "Hero Lines")), sess) }.ok)
        assertEquals("Hero Lines", vm.uiState.value.project!!.layers[topIdx].name)
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "l4", command = "layer.toggle_lock", params = JSONObject().put("index", topIdx)), sess) }.ok)
        val lockedDrawRes = runBridge { bridge.handleCommand(drawReq.copy(id = "d_locked"), sess) }
        assertFalse(lockedDrawRes.ok)
        assertEquals(DesktopErrorCode.LOCKED_LAYER, lockedDrawRes.errorCode)

        // 6. Timeline add frame after last frame & select frame
        val framesBefore = vm.uiState.value.project!!.frameCount
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "t0", command = "timeline.select_frame", params = JSONObject().put("index", framesBefore - 1)), sess) }.ok)
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "t1", command = "timeline.add_frame"), sess) }.ok)
        assertEquals(framesBefore + 1, vm.uiState.value.project!!.frameCount)
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "t2", command = "timeline.select_frame", params = JSONObject().put("index", 1)), sess) }.ok)
        assertEquals(1, vm.uiState.value.currentFrameIndex)

        // 7. Tool switching & toggles
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "tl1", command = "tool.set", params = JSONObject().put("tool", "ERASER")), sess) }.ok)
        assertEquals(DrawingTool.ERASER, vm.uiState.value.activeTool)
        val gridBefore = vm.uiState.value.project!!.showGrid
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "v1", command = "view.toggle_grid"), sess) }.ok)
        assertEquals(!gridBefore, vm.uiState.value.project!!.showGrid)

        // 8. Real SVG export from live project
        val svgRes = runBridge {
            bridge.handleCommand(
                DesktopCommandRequest(id = "s1", command = "export.svg_frame", params = JSONObject().put("frameIndex", 0)),
                sess,
            )
        }
        assertTrue(svgRes.ok)
        assertTrue(svgRes.data.getString("svg").contains("<svg"))

        // 9. Verify real frame JPEG preview packet renders via CanvasRenderer
        val packet = runBridge { bridge.renderPreviewPacket(vm.uiState.value, maxEdge = 320) }
        assertNotNull("CanvasRenderer preview packet must render", packet)
        assertTrue(packet!!.bytes.size > 500)
        assertEquals(0x57.toByte(), packet.bytes[0])
        assertEquals(0x41.toByte(), packet.bytes[1])

        // 9b. Verify new Studio panel commands (FX Studio, Tracker Tags, Rig, Audio)
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "fx1", command = "fx.set_layer_adjust", params = JSONObject().put("layerIndex", 0).put("brightness", 18).put("glowRadius", 6).put("enhancePreset", "VIVID")), sess) }.ok)
        assertEquals(18f, vm.uiState.value.project!!.layers[0].effects.brightness, 0.01f)
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "fx2", command = "fx.save_look", params = JSONObject().put("layerIndex", 0).put("name", "Desktop Neon")), sess) }.ok)
        assertTrue(vm.uiState.value.savedFxPresets.any { it.name == "Desktop Neon" })
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "fx3", command = "fx.reset_layer", params = JSONObject().put("layerIndex", 0)), sess) }.ok)
        assertEquals(0f, vm.uiState.value.project!!.layers[0].effects.brightness, 0.01f)

        val tagRes = runBridge { bridge.handleCommand(DesktopCommandRequest(id = "tg1", command = "tag.create", params = JSONObject().put("name", "HeroHair")), sess) }
        assertTrue(tagRes.ok)
        val tagId = tagRes.data.getString("tagId")
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "tg2", command = "tag.set_brush", params = JSONObject().put("tagId", tagId)), sess) }.ok)
        assertEquals(tagId, vm.uiState.value.activeBrushTagId)
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "tg3", command = "tag.toggle_skip_export", params = JSONObject().put("tagId", tagId)), sess) }.ok)
        assertTrue(vm.uiState.value.project!!.trackerTags.first { it.id == tagId }.skipOnExport)
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "tg4", command = "tag.delete", params = JSONObject().put("tagId", tagId)), sess) }.ok)

        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "rg1", command = "rig.update", params = JSONObject().put("layerIndex", 0).put("enabled", true).put("swingStartDeg", -15).put("swingEndDeg", 25)), sess) }.ok)
        assertTrue(vm.uiState.value.project!!.layers[0].rigConfig.enabled)
        assertEquals(25f, vm.uiState.value.project!!.layers[0].rigConfig.swingEndDeg, 0.01f)
        val ovBefore = vm.uiState.value.showRigOverlay
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "rg2", command = "rig.toggle_overlay"), sess) }.ok)
        assertEquals(!ovBefore, vm.uiState.value.showRigOverlay)

        assertFalse(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "au1", command = "audio.toggle_mute"), sess) }.ok)
        assertTrue(runBridge { bridge.handleCommand(DesktopCommandRequest(id = "au2", command = "audio.set_scrub", params = JSONObject().put("enabled", true)), sess) }.ok)
        assertTrue(vm.uiState.value.audioScrubEnabled)

        // 10. Clean up test project file
        File(app.filesDir, "projects/${project.id}.json").delete()
    }
}
