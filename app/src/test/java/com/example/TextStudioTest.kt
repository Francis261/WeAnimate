package com.example

import com.example.ai.AiTextFxAgent
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.data.model.TextAnimationKind
import com.example.data.model.TextEffectKind
import com.example.data.model.TextFontFamily
import com.example.data.model.TextStylePreset
import com.example.engine.TextStudioEngine
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TextStudioTest {

    private fun sampleTextElement(): StrokeElement = StrokeElement(
        points = listOf(NormalizedPoint(0.5f, 0.5f)),
        colorArgb = 0xFFFF1F71L,
        strokeWidthNorm = 0.02f,
        opacity = 1f,
        textContent = "Hello!",
        textSizeNorm = 0.10f,
        textFont = TextFontFamily.CURSIVE,
        textStyle = TextStylePreset.BOXED,
        textEffect = TextEffectKind.COMIC_POP,
        textEffectColorArgb = 0xFFFFD166L,
        textAnimation = TextAnimationKind.BOUNCE,
        textLetterSpacing = 0.08f,
        textRotationDeg = -12f,
    )

    @Test
    fun `json round trip preserves all styled text fields`() {
        val originalElement = sampleTextElement()
        val project = ProjectData(
            title = "Text Roundtrip",
            fps = 12,
            frameCount = 4,
            layers = listOf(
                LayerData(
                    name = "Titles",
                    frames = listOf(FrameData(elements = listOf(originalElement))),
                ),
            ),
        )

        val json = AnimationJsonSerializer.toJson(project)
        val restored = AnimationJsonSerializer.fromJson(json)
        assertNotNull(restored)

        val restoredEl = restored!!.layers.first().frames.first().elements.first()
        assertEquals("Hello!", restoredEl.textContent)
        assertEquals(TextFontFamily.CURSIVE, restoredEl.textFont)
        assertEquals(TextStylePreset.BOXED, restoredEl.textStyle)
        assertEquals(TextEffectKind.COMIC_POP, restoredEl.textEffect)
        assertEquals(0xFFFFD166L, restoredEl.textEffectColorArgb)
        assertEquals(TextAnimationKind.BOUNCE, restoredEl.textAnimation)
        assertEquals(0.08f, restoredEl.textLetterSpacing, 0.001f)
        assertEquals(-12f, restoredEl.textRotationDeg, 0.01f)
    }

    @Test
    fun `json deserialization defaults cleanly when text style keys are omitted`() {
        val legacyProject = ProjectData(
            title = "Legacy Text",
            layers = listOf(
                LayerData(
                    name = "Layer 1",
                    frames = listOf(
                        FrameData(
                            elements = listOf(
                                StrokeElement(
                                    points = listOf(NormalizedPoint(0.5f, 0.5f)),
                                    colorArgb = 0xFF112233L,
                                    textContent = "Legacy",
                                    textSizeNorm = 0.08f,
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val jsonObj = JSONObject(AnimationJsonSerializer.toJson(legacyProject))
        val elObj = jsonObj.getJSONArray("layers")
            .getJSONObject(0)
            .getJSONArray("frames")
            .getJSONObject(0)
            .getJSONArray("elements")
            .getJSONObject(0)

        listOf("tf", "tst", "te", "tec", "ta", "tls", "tr").forEach { elObj.remove(it) }

        val restored = AnimationJsonSerializer.fromJson(jsonObj.toString())
        assertNotNull(restored)
        val el = restored!!.layers.first().frames.first().elements.first()
        assertEquals("Legacy", el.textContent)
        assertEquals(TextFontFamily.SANS, el.textFont)
        assertEquals(TextStylePreset.BOLD, el.textStyle)
        assertEquals(TextEffectKind.NONE, el.textEffect)
        assertNull(el.textEffectColorArgb)
        assertEquals(TextAnimationKind.NONE, el.textAnimation)
        assertEquals(0f, el.textLetterSpacing, 0.0001f)
        assertEquals(0f, el.textRotationDeg, 0.0001f)
    }

    @Test
    fun `kinetic text animation presets compute expected motion`() {
        val base = StrokeElement(
            points = listOf(NormalizedPoint(0.5f, 0.5f)),
            colorArgb = 0xFFFFFFFFL,
            opacity = 1f,
            textContent = "WeAnimate",
            textSizeNorm = 0.09f,
        )

        val fadeStart = TextStudioEngine.computeAnimatedTextFrameElement(base, TextAnimationKind.FADE_IN, 0, 6)
        val fadeEnd = TextStudioEngine.computeAnimatedTextFrameElement(base, TextAnimationKind.FADE_IN, 5, 6)
        assertTrue(fadeStart.opacity < fadeEnd.opacity)
        assertEquals(1f, fadeEnd.opacity, 0.01f)

        val typeMid = TextStudioEngine.computeAnimatedTextFrameElement(base, TextAnimationKind.TYPEWRITER, 2, 6)
        val typeEnd = TextStudioEngine.computeAnimatedTextFrameElement(base, TextAnimationKind.TYPEWRITER, 5, 6)
        assertTrue(base.textContent!!.startsWith(typeMid.textContent!!))
        assertTrue(typeMid.textContent!!.length < base.textContent!!.length)
        assertEquals("WeAnimate", typeEnd.textContent)

        val bounceFrames = (0 until 8).map {
            TextStudioEngine.computeAnimatedTextFrameElement(base, TextAnimationKind.BOUNCE, it, 8)
        }
        assertTrue(bounceFrames.all { it.points.first().y in 0.08f..0.92f })
        assertTrue(bounceFrames.any { it.points.first().y < 0.5f })

        val slideStart = TextStudioEngine.computeAnimatedTextFrameElement(base, TextAnimationKind.SLIDE_UP, 0, 6)
        val slideEnd = TextStudioEngine.computeAnimatedTextFrameElement(base, TextAnimationKind.SLIDE_UP, 5, 6)
        assertTrue(slideStart.points.first().y > slideEnd.points.first().y)
        assertEquals(0.5f, slideEnd.points.first().y, 0.001f)

        val zoomStart = TextStudioEngine.computeAnimatedTextFrameElement(base, TextAnimationKind.ZOOM_POP, 0, 10)
        val zoomPeak = TextStudioEngine.computeAnimatedTextFrameElement(base, TextAnimationKind.ZOOM_POP, 6, 10)
        val zoomEnd = TextStudioEngine.computeAnimatedTextFrameElement(base, TextAnimationKind.ZOOM_POP, 9, 10)
        assertTrue(zoomStart.textSizeNorm < base.textSizeNorm)
        assertTrue(zoomPeak.textSizeNorm > base.textSizeNorm)
        assertEquals(base.textSizeNorm, zoomEnd.textSizeNorm, 0.002f)

        val waveFrames = (0 until 8).map {
            TextStudioEngine.computeAnimatedTextFrameElement(base, TextAnimationKind.WAVE, it, 8)
        }
        assertTrue(waveFrames.any { it.textRotationDeg > 0f })
        assertTrue(waveFrames.any { it.textRotationDeg < 0f })
        assertTrue(waveFrames.any { it.points.first().y != 0.5f })
    }

    @Test
    fun `ai text fx parser handles fenced valid json and invalid fallbacks`() {
        val fenced = """
            ```json
            {
              "displayText": "CYBER!",
              "font": "CONDENSED",
              "style": "NEON",
              "effect": "GLOW",
              "animation": "ZOOM_POP",
              "textColorHex": "#00F5FF",
              "effectColorHex": "#FF00AA",
              "letterSpacing": 0.14,
              "rotationDeg": -6.5,
              "sizeScale": 1.25,
              "tip": "High-energy neon pop!"
            }
            ```
        """.trimIndent()
        val parsed = AiTextFxAgent.parseResponseJson(fenced, "Fallback")
        assertEquals("CYBER!", parsed.displayText)
        assertEquals(TextFontFamily.CONDENSED, parsed.font)
        assertEquals(TextStylePreset.NEON, parsed.style)
        assertEquals(TextEffectKind.GLOW, parsed.effect)
        assertEquals(TextAnimationKind.ZOOM_POP, parsed.animation)
        assertEquals(0xFF00F5FFL, parsed.textColorArgb)
        assertEquals(0xFFFF00AAL, parsed.effectColorArgb)
        assertEquals(0.14f, parsed.letterSpacing, 0.001f)
        assertEquals(-6.5f, parsed.rotationDeg, 0.01f)
        assertEquals(1.25f, parsed.sizeScale, 0.01f)

        val badJson = """
            {
              "displayText": "",
              "font": "UNKNOWN_FONT",
              "style": "BAD_STYLE",
              "effect": "NO_SUCH_FX",
              "animation": "TELEPORT",
              "textColorHex": "not-a-color",
              "effectColorHex": "#ZZZ",
              "letterSpacing": 5.0,
              "rotationDeg": -90.0,
              "sizeScale": 9.0,
              "tip": ""
            }
        """.trimIndent()
        val fallback = AiTextFxAgent.parseResponseJson(badJson, "SafeTitle")
        assertEquals("SafeTitle", fallback.displayText)
        assertEquals(TextFontFamily.SANS, fallback.font)
        assertEquals(TextStylePreset.BOLD, fallback.style)
        assertEquals(TextEffectKind.GLOW, fallback.effect)
        assertEquals(TextAnimationKind.ZOOM_POP, fallback.animation)
        assertEquals(0xFFFF1F71L, fallback.textColorArgb)
        assertEquals(0xFF00D4FFL, fallback.effectColorArgb)
        assertEquals(0.25f, fallback.letterSpacing, 0.001f)
        assertEquals(-20f, fallback.rotationDeg, 0.01f)
        assertEquals(1.5f, fallback.sizeScale, 0.01f)
    }
}
