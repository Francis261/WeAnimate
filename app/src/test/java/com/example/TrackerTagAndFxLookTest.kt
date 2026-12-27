package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.EditorUiPrefs
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BrushStyle
import com.example.data.model.BrushTrackerTag
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.LayerEffectConfig
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.SavedFxPreset
import com.example.data.model.StrokeElement
import com.example.data.model.TagEffectRule
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TrackerTagAndFxLookTest {

    @Test
    fun jsonRoundTrip_preservesTrackerTagsElementTagIdAndTagEffectRules() {
        val hairTag = BrushTrackerTag(id = "tag_hair", name = "Hair", badgeColorArgb = 0xFFFFB800L)
        val capeTag = BrushTrackerTag(id = "tag_cape", name = "Cape", badgeColorArgb = 0xFF3E95FFL)
        val fxHair = LayerEffectConfig(brightness = 0.2f, contrast = 1.3f, glowRadius = 12f)

        val project = ProjectData(
            title = "Tracker Test",
            trackerTags = listOf(hairTag, capeTag),
            layers = listOf(
                LayerData(
                    name = "Hero",
                    tagEffectRules = listOf(
                        TagEffectRule(tagId = "tag_hair", frameIndex = 0, effects = fxHair),
                        TagEffectRule(tagId = "tag_hair", frameIndex = 1, effects = fxHair),
                    ),
                    frames = listOf(
                        FrameData(
                            elements = listOf(
                                StrokeElement(
                                    id = "s_hair",
                                    points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.4f, 0.3f)),
                                    brushStyle = BrushStyle.PEN,
                                    trackerTagId = "tag_hair",
                                ),
                                StrokeElement(
                                    id = "s_plain",
                                    points = listOf(NormalizedPoint(0.5f, 0.5f)),
                                    brushStyle = BrushStyle.PEN,
                                ),
                            )
                        ),
                        FrameData(
                            elements = listOf(
                                StrokeElement(
                                    id = "s_hair_f1",
                                    points = listOf(NormalizedPoint(0.22f, 0.21f), NormalizedPoint(0.42f, 0.31f)),
                                    brushStyle = BrushStyle.PEN,
                                    trackerTagId = "tag_hair",
                                ),
                            )
                        ),
                    ),
                )
            ),
        )

        val json = AnimationJsonSerializer.toJson(project)
        val restored = AnimationJsonSerializer.fromJson(json)

        assertEquals(2, restored.trackerTags.size)
        assertEquals("Hair", restored.trackerTags[0].name)
        assertEquals("tag_hair", restored.trackerTags[0].id)
        assertEquals(0xFFFFB800L, restored.trackerTags[0].badgeColorArgb)

        val layer = restored.layers.first()
        assertEquals(2, layer.tagEffectRules.size)
        assertEquals("tag_hair", layer.tagEffectRules[0].tagId)
        assertEquals(0, layer.tagEffectRules[0].frameIndex)
        assertEquals(0.2f, layer.tagEffectRules[0].effects.brightness, 1e-4f)
        assertEquals(1.3f, layer.tagEffectRules[0].effects.contrast, 1e-4f)
        assertEquals(12f, layer.tagEffectRules[0].effects.glowRadius, 1e-4f)

        val f0Elements = layer.frames[0].elements
        assertEquals("tag_hair", f0Elements.first { it.id == "s_hair" }.trackerTagId)
        assertNull(f0Elements.first { it.id == "s_plain" }.trackerTagId)
        assertEquals("tag_hair", layer.frames[1].elements.first().trackerTagId)
    }

    @Test
    fun jsonFromLegacyProject_defaultsTrackerFieldsSafely() {
        val raw = JSONObject(AnimationJsonSerializer.toJson(ProjectData(title = "Legacy"))).apply {
            remove("trackerTags")
        }
        val restored = AnimationJsonSerializer.fromJson(raw.toString())
        assertTrue(restored.trackerTags.isEmpty())
        assertTrue(restored.layers.all { it.tagEffectRules.isEmpty() })
    }

    @Test
    fun editorUiPrefs_persistsFxLookDefaultTagNameAndAssetFlag() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = EditorUiPrefs(ctx)
        val look = SavedFxPreset(
            id = "look_1",
            name = "Rim Glow",
            effects = LayerEffectConfig(brightness = 0.15f, glowRadius = 18f, saturation = 1.25f),
            createdAt = 12345L,
            defaultTagName = "Hair",
            savedToAssets = true,
        )
        val plain = SavedFxPreset(
            id = "preset_1",
            name = "Quick Dim",
            effects = LayerEffectConfig(brightness = -0.2f),
            createdAt = 12346L,
            defaultTagName = null,
            savedToAssets = false,
        )
        prefs.saveFxPresets(listOf(look, plain))
        val loaded = prefs.loadFxPresets()
        assertEquals(2, loaded.size)

        val loadedLook = loaded.first { it.id == "look_1" }
        assertEquals("Rim Glow", loadedLook.name)
        assertEquals("Hair", loadedLook.defaultTagName)
        assertTrue(loadedLook.savedToAssets)
        assertEquals(0.15f, loadedLook.effects.brightness, 1e-4f)
        assertEquals(18f, loadedLook.effects.glowRadius, 1e-4f)

        val loadedPlain = loaded.first { it.id == "preset_1" }
        assertNull(loadedPlain.defaultTagName)
        assertFalse(loadedPlain.savedToAssets)
    }
}
