package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.example.cloud.FirestoreCodec
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BrushStyle
import com.example.data.model.BrushTuning
import com.example.data.model.CustomBrushPreset
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.engine.BrushEngine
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FeatureUpgradesTest {

    @Test
    fun `symbol folder and tags round trip and remain backwards compatible`() {
        val sampleStroke = StrokeElement(
            id = "s1",
            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f)),
            colorArgb = 0xFFFF4081,
            strokeWidthNorm = 0.02f,
        )
        val symbols = listOf(
            SymbolItem(
                id = "sym-1",
                name = "Hero Badge",
                elements = listOf(sampleStroke),
                createdAt = 123456L,
                folder = "Characters",
                tags = "hero,badge,ui",
            ),
            SymbolItem(
                id = "sym-2",
                name = "Default Folder Item",
                elements = listOf(sampleStroke),
                createdAt = 123457L,
            ),
        )
        val encoded = AnimationJsonSerializer.symbolsToJson(symbols)
        val decoded = AnimationJsonSerializer.symbolsFromJson(encoded)
        assertEquals(2, decoded.size)
        assertEquals("Characters", decoded[0].folder)
        assertEquals("hero,badge,ui", decoded[0].tags)
        assertEquals("", decoded[1].folder)
        assertEquals("", decoded[1].tags)

        // Legacy JSON missing folder/tags must deserialize cleanly
        val legacyArray = JSONArray().put(
            JSONObject().apply {
                put("id", "legacy-1")
                put("name", "Old Sticker")
                put("createdAt", 99L)
                put("elements", JSONArray().put(AnimationJsonSerializer.strokeToJsonPublic(sampleStroke)))
            }
        )
        val legacyDecoded = AnimationJsonSerializer.symbolsFromJson(legacyArray.toString())
        assertEquals(1, legacyDecoded.size)
        assertEquals("Old Sticker", legacyDecoded[0].name)
        assertEquals("", legacyDecoded[0].folder)
        assertEquals("", legacyDecoded[0].tags)
    }

    @Test
    fun `brush tuning and custom presets serialize cleanly and clamp bounds`() {
        val extreme = BrushTuning(
            spacing = 99f,
            jitter = -2f,
            taper = 4f,
            pressureResponse = 0.01f,
            flow = 5f,
        ).clamped()
        assertEquals(2.5f, extreme.spacing, 0.001f)
        assertEquals(0f, extreme.jitter, 0.001f)
        assertEquals(1f, extreme.taper, 0.001f)
        assertEquals(0.3f, extreme.pressureResponse, 0.001f)
        assertEquals(1f, extreme.flow, 0.001f)
        assertFalse(extreme.isDefault)
        assertTrue(BrushTuning().isDefault)

        val presets = listOf(
            CustomBrushPreset(
                id = "p1",
                name = "Soft Sketch",
                baseStyle = BrushStyle.PENCIL,
                tuning = BrushTuning(spacing = 0.65f, jitter = 0.25f, taper = 0.8f, pressureResponse = 1.4f, flow = 0.72f),
                createdAt = 5000L,
            ),
            CustomBrushPreset(
                id = "p2",
                name = "Heavy Inker",
                baseStyle = BrushStyle.INK,
                tuning = BrushTuning(spacing = 0.4f, jitter = 0.0f, taper = 0.9f, pressureResponse = 1.9f, flow = 1.0f),
                createdAt = 6000L,
            ),
        )
        val json = AnimationJsonSerializer.brushPresetsToJson(presets)
        val restored = AnimationJsonSerializer.brushPresetsFromJson(json)
        assertEquals(2, restored.size)
        assertEquals("Soft Sketch", restored[0].name)
        assertEquals(BrushStyle.PENCIL, restored[0].baseStyle)
        assertEquals(0.65f, restored[0].tuning.spacing, 0.01f)
        assertEquals(0.25f, restored[0].tuning.jitter, 0.01f)
        assertEquals(0.8f, restored[0].tuning.taper, 0.01f)
        assertEquals(1.4f, restored[0].tuning.pressureResponse, 0.01f)
        assertEquals(0.72f, restored[0].tuning.flow, 0.01f)

        val strokeWithTuning = StrokeElement(
            id = "tuned-stroke",
            points = BrushEngine.buildPreviewStrokePoints(),
            colorArgb = 0xFF111111,
            strokeWidthNorm = 0.025f,
            brushStyle = BrushStyle.INK,
            brushTuning = restored[0].tuning,
        )
        val strokeJson = AnimationJsonSerializer.strokeToJsonPublic(strokeWithTuning)
        val strokeDecoded = AnimationJsonSerializer.strokeFromJsonPublic(strokeJson)
        val bt = requireNotNull(strokeDecoded.brushTuning)
        assertEquals(0.65f, bt.spacing, 0.01f)
        assertEquals(0.72f, bt.flow, 0.01f)
    }

    @Test
    fun `element groupId and isLocked round trip cleanly with backwards compatibility`() {
        val groupedLocked = StrokeElement(
            id = "g1",
            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.4f, 0.4f)),
            colorArgb = 0xFF00AAFF,
            strokeWidthNorm = 0.02f,
            groupId = "grp_asset123",
            isLocked = true,
        )
        val encoded = AnimationJsonSerializer.strokeToJsonPublic(groupedLocked)
        assertEquals("grp_asset123", encoded.getString("gid"))
        assertTrue(encoded.getBoolean("lk"))

        val decoded = AnimationJsonSerializer.strokeFromJsonPublic(encoded)
        assertEquals("grp_asset123", decoded.groupId)
        assertTrue(decoded.isLocked)

        // Default ungrouped/unlocked strokes omit gid and lk and decode cleanly
        val plain = StrokeElement(
            id = "p1",
            points = listOf(NormalizedPoint(0.1f, 0.1f), NormalizedPoint(0.3f, 0.3f)),
            colorArgb = 0xFF111111,
            strokeWidthNorm = 0.015f,
        )
        val plainJson = AnimationJsonSerializer.strokeToJsonPublic(plain)
        assertFalse(plainJson.has("gid"))
        assertFalse(plainJson.has("lk"))
        val plainDecoded = AnimationJsonSerializer.strokeFromJsonPublic(plainJson)
        assertEquals(null, plainDecoded.groupId)
        assertFalse(plainDecoded.isLocked)
    }

    @Test
    fun `brush engine renders tuned strokes across min and max slider bounds without crashing`() {
        val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val minTuning = BrushTuning(spacing = 0.35f, jitter = 0f, taper = 0f, pressureResponse = 0.3f, flow = 0.2f)
        val maxTuning = BrushTuning(spacing = 2.5f, jitter = 1f, taper = 1f, pressureResponse = 2.2f, flow = 1f)
        val styles = listOf(BrushStyle.PEN, BrushStyle.INK, BrushStyle.PENCIL, BrushStyle.AIRBRUSH, BrushStyle.MARKER, BrushStyle.GLOW)

        for (style in styles) {
            for (tuning in listOf(BrushTuning(), minTuning, maxTuning)) {
                val stroke = StrokeElement(
                    id = "s-${style.name}-${tuning.spacing}",
                    points = BrushEngine.buildPreviewStrokePoints(),
                    colorArgb = 0xFF2244FF,
                    strokeWidthNorm = 0.03f,
                    brushStyle = style,
                    brushTuning = tuning,
                )
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                BrushEngine.configureStrokePaint(paint, stroke, strokePx = 10f, isOnionTint = false)
                BrushEngine.drawBrushStroke(canvas, stroke, paint, width = 256f, height = 256f, strokePx = 10f, isOnionTint = false)
            }
        }
        bmp.recycle()
    }

    @Test
    fun `firestore codec round trips project payload and custom brush preset`() {
        val project = ProjectData(
            id = "proj_01",
            title = "Bounce Demo",
            fps = 12,
            aspectRatio = 1.0f,
            layers = listOf(
                LayerData(
                    id = "l1",
                    name = "Ink",
                    frames = listOf(
                        FrameData(
                            id = "f1",
                            elements = listOf(
                                StrokeElement(
                                    id = "st1",
                                    points = listOf(NormalizedPoint(0.1f, 0.2f), NormalizedPoint(0.5f, 0.6f)),
                                    colorArgb = 0xFFE91E63,
                                    strokeWidthNorm = 0.02f,
                                    brushStyle = BrushStyle.PEN,
                                    brushTuning = BrushTuning(spacing = 0.7f, jitter = 0.2f, taper = 0.6f, pressureResponse = 1.2f, flow = 0.9f),
                                    groupId = "grp_sync",
                                    isLocked = true,
                                )
                            ),
                        )
                    ),
                )
            ),
        )
        val rawJson = JSONObject(AnimationJsonSerializer.toJson(project))
        val nativeMap = FirestoreCodec.jsonObjectToMap(rawJson)
        val restoredJson = FirestoreCodec.mapToJsonObject(nativeMap)
        val restoredProject = AnimationJsonSerializer.fromJson(restoredJson.toString())

        assertEquals(project.id, restoredProject.id)
        assertEquals(project.title, restoredProject.title)
        assertEquals(project.fps, restoredProject.fps)
        assertEquals(1, restoredProject.layers.size)
        val restoredStroke = restoredProject.layers.first().frames.first().elements.first()
        assertEquals(BrushStyle.PEN, restoredStroke.brushStyle)
        assertEquals(0.7f, restoredStroke.brushTuning!!.spacing, 0.01f)
        assertEquals("grp_sync", restoredStroke.groupId)
        assertTrue(restoredStroke.isLocked)

        val preset = CustomBrushPreset(
            id = "pr-1",
            name = "Dry Pastel",
            baseStyle = BrushStyle.MARKER,
            tuning = BrushTuning(spacing = 1.2f, jitter = 0.45f, taper = 0.3f, pressureResponse = 0.9f, flow = 0.65f),
            createdAt = 999L,
        )
        val presetMap = FirestoreCodec.presetToMap(preset)
        val restoredPreset = FirestoreCodec.mapToPreset(presetMap)
        assertNotNull(restoredPreset)
        assertEquals("Dry Pastel", restoredPreset!!.name)
        assertEquals(BrushStyle.MARKER, restoredPreset.baseStyle)
        assertEquals(0.45f, restoredPreset.tuning.jitter, 0.01f)

        assertEquals("bad_id__123_", FirestoreCodec.sanitizeDocId("bad/id: 123!"))
        assertTrue(FirestoreCodec.sanitizeDocId("").startsWith("item_"))
    }

    @Test
    fun `selection bounds and rotation handle cover grouped elements accurately`() {
        val frame = FrameData(
            id = "f-bounds",
            elements = listOf(
                StrokeElement(
                    id = "a",
                    points = listOf(NormalizedPoint(0.2f, 0.3f), NormalizedPoint(0.4f, 0.5f)),
                    strokeWidthNorm = 0.01f,
                    groupId = "grp_1",
                ),
                StrokeElement(
                    id = "b",
                    points = listOf(NormalizedPoint(0.5f, 0.4f), NormalizedPoint(0.8f, 0.7f)),
                    strokeWidthNorm = 0.01f,
                    groupId = "grp_1",
                ),
                StrokeElement(
                    id = "other",
                    points = listOf(NormalizedPoint(0.05f, 0.05f), NormalizedPoint(0.1f, 0.1f)),
                    strokeWidthNorm = 0.01f,
                ),
            ),
        )
        val bounds = requireNotNull(com.example.engine.CanvasRenderer.computeSelectionBounds(frame, setOf("a", "b")))
        assertTrue(bounds.left <= 0.2f && bounds.right >= 0.8f)
        assertTrue(bounds.top <= 0.3f && bounds.bottom >= 0.7f)
        val (rx, ry) = com.example.engine.CanvasRenderer.rotationHandleNorm(bounds)
        assertEquals(bounds.centerX(), rx, 0.001f)
        assertTrue(ry < bounds.top)
    }
}
