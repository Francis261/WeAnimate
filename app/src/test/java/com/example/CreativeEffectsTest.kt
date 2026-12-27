package com.example

import com.example.data.model.DispersionStyle
import com.example.data.model.EnhancePreset
import com.example.data.model.KeyframeEasing
import com.example.data.model.LayerData
import com.example.data.model.LayerEffectConfig
import com.example.data.model.LayerEffectKeyframe
import com.example.data.model.NormalizedPoint
import com.example.data.model.ReflectionMode
import com.example.data.model.StrokeElement
import com.example.engine.CreativeEffectsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CreativeEffectsTest {

    @Test
    fun defaultConfigIsDefaultAndNeedsNoPipeline() {
        val fx = LayerEffectConfig()
        assertTrue(fx.isDefault)
        assertFalse(fx.hasAdjust)
        assertFalse(fx.hasEnhance)
        assertFalse(fx.hasPerspective)
        assertFalse(fx.hasDispersion)
        assertFalse(fx.hasReflection)
        assertFalse(fx.hasExtras)
        assertFalse(CreativeEffectsEngine.needsBitmapPipeline(fx))
    }

    @Test
    fun resolveEffectiveAdjustBlendsAndClampsEnhancePresets() {
        val base = LayerEffectConfig(enhancePreset = EnhancePreset.NOIR, enhanceStrength = 1f, saturation = 1.5f)
        val eff = CreativeEffectsEngine.resolveEffectiveAdjust(base)
        assertEquals(0f, eff.saturation, 0.001f)
        assertTrue(eff.contrast > 1.2f)
        assertTrue(eff.vignette > 0.2f)
        assertTrue(eff.hasPixelTonePass)

        val soft = CreativeEffectsEngine.resolveEffectiveAdjust(
            LayerEffectConfig(enhancePreset = EnhancePreset.SOFT_GLOW, enhanceStrength = 0.8f)
        )
        assertTrue(soft.glowRadius > 5f)
    }

    @Test
    fun colorMatrixIdentityAndTemperatureShift() {
        val idEff = CreativeEffectsEngine.resolveEffectiveAdjust(LayerEffectConfig())
        val idMat = CreativeEffectsEngine.buildColorMatrixArray(idEff)
        assertEquals(1f, idMat[0], 0.001f)
        assertEquals(1f, idMat[6], 0.001f)
        assertEquals(1f, idMat[12], 0.001f)
        assertEquals(0f, idMat[4], 0.001f)

        val warmEff = CreativeEffectsEngine.resolveEffectiveAdjust(LayerEffectConfig(temperature = 80f))
        val warmMat = CreativeEffectsEngine.buildColorMatrixArray(warmEff)
        assertTrue("Warm temp should boost red gain above blue gain", warmMat[0] > warmMat[12])

        val hueEff = CreativeEffectsEngine.resolveEffectiveAdjust(LayerEffectConfig(hueShiftDeg = 90f))
        val hueMat = CreativeEffectsEngine.buildColorMatrixArray(hueEff)
        assertNotEquals(1f, hueMat[0], 0.01f)
    }

    @Test
    fun needsBitmapPipelineDetectsPixelAndOpticsEffects() {
        assertTrue(CreativeEffectsEngine.needsBitmapPipeline(LayerEffectConfig(clarity = 35f)))
        assertTrue(CreativeEffectsEngine.needsBitmapPipeline(LayerEffectConfig(shadows = 40f)))
        assertTrue(CreativeEffectsEngine.needsBitmapPipeline(LayerEffectConfig(highlights = -25f)))
        assertTrue(CreativeEffectsEngine.needsBitmapPipeline(LayerEffectConfig(perspectiveTiltX = 0.4f)))
        assertTrue(CreativeEffectsEngine.needsBitmapPipeline(LayerEffectConfig(vignette = 0.5f)))
        assertTrue(CreativeEffectsEngine.needsBitmapPipeline(LayerEffectConfig(chromaticShift = 0.3f)))
        assertTrue(CreativeEffectsEngine.needsBitmapPipeline(LayerEffectConfig(pixelate = 0.25f)))
    }

    @Test
    fun perspectiveQuadAndVectorPointWarp() {
        val quad = CreativeEffectsEngine.computePerspectiveQuad(100f, 100f, tiltX = 0.5f, tiltY = 0f, skewXDeg = 0f, skewYDeg = 0f)
        assertTrue("Positive tiltX should narrow top edge relative to bottom edge", (quad[2] - quad[0]) < (quad[4] - quad[6]))

        val pts = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.2f))
        val warped = CreativeEffectsEngine.warpPointsPerspective(pts, 0.2f, 0.2f, 0.8f, 0.8f, 0.6f, 0f, 0f, 0f)
        assertEquals(2, warped.size)
        assertTrue("Top corners should move inward", warped[0].x > 0.2f && warped[1].x < 0.8f)
    }

    @Test
    fun dispersionParticlesDeterministicAndBakeable() {
        val sample = listOf(
            StrokeElement(
                id = "s1",
                points = listOf(NormalizedPoint(0.4f, 0.4f), NormalizedPoint(0.6f, 0.6f)),
                colorArgb = 0xFFFF1F71L,
            )
        )
        assertTrue(CreativeEffectsEngine.generateDispersionParticles(sample, LayerEffectConfig()).isEmpty())

        val fx = LayerEffectConfig(dispersionAmount = 0.5f, dispersionStyle = DispersionStyle.SHARDS)
        val p1 = CreativeEffectsEngine.generateDispersionParticles(sample, fx, seed = 7)
        val p2 = CreativeEffectsEngine.generateDispersionParticles(sample, fx, seed = 7)
        assertTrue(p1.size > 20)
        assertEquals(p1, p2)
        assertTrue(p1.all { it.colorArgb == 0xFFFF1F71L })

        val baked = CreativeEffectsEngine.bakeDispersionElements(sample, fx, seed = 7)
        assertEquals(p1.size, baked.size)
        assertTrue(baked.all { it.groupId != null })
    }

    @Test
    fun bakeReflectionMirrorsCoordinatesAndGroups() {
        val sample = listOf(
            StrokeElement(
                id = "el1",
                points = listOf(NormalizedPoint(0.3f, 0.2f), NormalizedPoint(0.7f, 0.5f)),
                colorArgb = 0xFF3E95FFL,
                opacity = 1f,
            )
        )
        val fx = LayerEffectConfig(reflectionMode = ReflectionMode.BOTTOM, reflectionOpacity = 0.4f, reflectionGap = 0.04f)
        val mirrored = CreativeEffectsEngine.bakeReflectionElements(sample, 0.3f, 0.2f, 0.7f, 0.5f, fx)
        assertEquals(1, mirrored.size)
        val m = mirrored.first()
        assertTrue(m.groupId != null)
        assertEquals(0.4f, m.opacity, 0.001f)
        // Bottom-most source point (0.5) mirrors to 0.5 + 0.04 = 0.54
        assertTrue(abs(m.points[1].y - 0.54f) < 0.01f)
        // Top-most source point (0.2) mirrors further down to 0.84
        assertTrue(abs(m.points[0].y - 0.84f) < 0.01f)
    }

    @Test
    fun fxKeyframeInterpolationAndEasingWorkCorrectly() {
        val k0 = LayerEffectKeyframe(0, LayerEffectConfig(brightness = 0f, dispersionAmount = 0f), KeyframeEasing.LINEAR)
        val k1 = LayerEffectKeyframe(10, LayerEffectConfig(brightness = 40f, dispersionAmount = 1f), KeyframeEasing.LINEAR)
        val layer = LayerData(name = "FX Layer", effectKeyframes = listOf(k1, k0))

        // Clamp outside range
        assertEquals(0f, CreativeEffectsEngine.resolveLayerEffectsAtFrame(layer, -3).brightness, 0.001f)
        assertEquals(40f, CreativeEffectsEngine.resolveLayerEffectsAtFrame(layer, 20).brightness, 0.001f)
        // Linear midpoint
        val mid = CreativeEffectsEngine.resolveLayerEffectsAtFrame(layer, 5)
        assertEquals(20f, mid.brightness, 0.01f)
        assertEquals(0.5f, mid.dispersionAmount, 0.01f)

        // Hold easing stays at k0 until final frame
        val holdLayer = layer.copy(effectKeyframes = listOf(k0, k1.copy(easing = KeyframeEasing.HOLD)))
        assertEquals(0f, CreativeEffectsEngine.resolveLayerEffectsAtFrame(holdLayer, 9).brightness, 0.001f)
        assertEquals(40f, CreativeEffectsEngine.resolveLayerEffectsAtFrame(holdLayer, 10).brightness, 0.001f)
    }

    @Test
    fun upsertAndRemoveFxKeyframesMaintainSortedOrder() {
        val fxA = LayerEffectConfig(vignette = 0.2f)
        val fxB = LayerEffectConfig(vignette = 0.8f)
        val list1 = CreativeEffectsEngine.upsertFxKeyframe(emptyList(), 8, fxA)
        val list2 = CreativeEffectsEngine.upsertFxKeyframe(list1, 2, fxB)
        assertEquals(listOf(2, 8), list2.map { it.frameIndex })

        val replaced = CreativeEffectsEngine.upsertFxKeyframe(list2, 2, LayerEffectConfig(vignette = 0.5f))
        assertEquals(2, replaced.size)
        assertEquals(0.5f, replaced.first().effects.vignette, 0.001f)

        val removed = CreativeEffectsEngine.removeFxKeyframe(replaced, 8)
        assertEquals(listOf(2), removed.map { it.frameIndex })
    }

    @Test
    fun cornerPerspectiveEstimateAndFreeformWarp() {
        val pinchedTop = listOf(
            NormalizedPoint(0.15f, 0f),
            NormalizedPoint(0.85f, 0f),
            NormalizedPoint(1f, 1f),
            NormalizedPoint(0f, 1f),
        )
        val est = CreativeEffectsEngine.estimateTiltSkewFromCorners(pinchedTop)
        assertTrue("Pinching top corners inward should produce positive tiltX", est[0] > 0.3f)

        val pts = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.8f))
        val warped = CreativeEffectsEngine.warpPointsFromCorners(pts, 0.2f, 0.2f, 0.8f, 0.8f, pinchedTop)
        assertEquals(2, warped.size)
        assertTrue("Top-left corner should move inward", warped[0].x > 0.25f)
        assertTrue("Bottom-right corner should stay anchored", abs(warped[1].x - 0.8f) < 0.001f)
    }
}
