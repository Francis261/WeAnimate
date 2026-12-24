package com.example

import com.example.data.model.BrushStyle
import com.example.data.model.CameraKeyframe
import com.example.data.model.FrameData
import com.example.data.model.FrameTag
import com.example.data.model.GradientStyle
import com.example.data.model.GuideConfig
import com.example.data.model.GuideMode
import com.example.data.model.LayerBlendMode
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.ExportSocialPreset
import com.example.data.model.LayerData
import com.example.data.model.LayerEffectConfig
import com.example.data.model.LayerTransform
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.ProjectTemplate
import com.example.data.model.SceneMarker
import com.example.data.model.SelectMode
import com.example.data.model.SfxClip
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.data.model.SymmetryMode
import com.example.data.model.TweenEasing
import com.example.data.sample.StarterProjects
import com.example.data.model.AudioTrackData
import com.example.data.model.MotionPathPreset
import com.example.data.model.VisemeShape
import com.example.engine.CanvasRenderer
import com.example.engine.GuideSnapEngine
import com.example.engine.LipSyncEngine
import com.example.engine.MotionPathEngine
import com.example.engine.TimelapseEngine
import com.example.engine.TweenEngine
import com.example.ui.components.BottomBarCategory
import com.example.viewmodel.AspectFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun starterProjects_haveValidFramesAndLayers() {
        val starters = StarterProjects.allStarters()
        assertEquals(4, starters.size)
        for (project in starters) {
            assertTrue(project.frameCount >= 8)
            assertTrue(project.fps in 1..60)
            assertTrue(project.layers.isNotEmpty())
            assertTrue(project.layers.all { it.frames.size == project.frameCount })
        }
    }

    @Test
    fun projectData_durationRespectsFrameHolds() {
        val p = ProjectData(
            title = "Hold Test",
            fps = 12,
            frameCount = 4,
            layers = listOf(
                LayerData(
                    name = "Main",
                    frames = listOf(
                        FrameData(holdCount = 2),
                        FrameData(holdCount = 1),
                        FrameData(holdCount = 3),
                        FrameData(holdCount = 2),
                    ),
                )
            ),
        )
        assertEquals(8, p.totalExpandedFrames)
        assertEquals(0, p.startExpandedIndexOf(0))
        assertEquals(2, p.startExpandedIndexOf(1))
        assertEquals(3, p.startExpandedIndexOf(2))
        assertEquals(6, p.startExpandedIndexOf(3))
    }

    @Test
    fun tweenEngine_interpolatesTransformSmoothly() {
        val start = FrameData(
            elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.2f, 0.2f)))),
            transform = LayerTransform(offsetX = 0f, scale = 1f, rotationDeg = 0f),
        )
        val end = FrameData(
            elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.8f, 0.2f)))),
            transform = LayerTransform(offsetX = 0.4f, scale = 2f, rotationDeg = 90f),
        )
        val inBetweens = TweenEngine.generateInBetweens(start, end, 3, TweenEasing.LINEAR)
        assertEquals(3, inBetweens.size)
        assertEquals(0.2f, inBetweens[1].transform.offsetX, 0.01f)
        assertEquals(1.5f, inBetweens[1].transform.scale, 0.01f)
        assertEquals(45f, inBetweens[1].transform.rotationDeg, 0.5f)
        assertEquals(0.5f, inBetweens[1].elements.first().points.first().x, 0.01f)
    }

    @Test
    fun symmetryExpansion_mirrorsStrokesAcrossAxes() {
        val stroke = StrokeElement(
            points = listOf(NormalizedPoint(0.2f, 0.3f)),
            colorArgb = 0xFFFF1F71,
            brushStyle = BrushStyle.INK,
            shapeKind = ShapeKind.OVAL,
            tapered = true,
        )
        assertEquals(1, CanvasRenderer.expandWithSymmetry(stroke, SymmetryMode.OFF).size)
        val h = CanvasRenderer.expandWithSymmetry(stroke, SymmetryMode.HORIZONTAL)
        assertEquals(2, h.size)
        assertEquals(0.8f, h[1].points.first().x, 0.001f)
        assertEquals(4, CanvasRenderer.expandWithSymmetry(stroke, SymmetryMode.QUAD).size)
    }

    @Test
    fun projectData_evaluatesCameraKeyframesSmoothly() {
        val plain = ProjectData(title = "Static", frameCount = 5)
        assertFalse(plain.hasAnimatedCamera)
        assertEquals(1f, plain.evaluateCamera(2).zoom, 0.001f)

        val animated = plain.copy(
            cameraKeyframes = listOf(
                CameraKeyframe(frameIndex = 0, centerX = 0.2f, centerY = 0.4f, zoom = 1.0f, rotationDeg = 0f),
                CameraKeyframe(frameIndex = 4, centerX = 0.8f, centerY = 0.6f, zoom = 2.0f, rotationDeg = 20f),
            )
        )
        assertTrue(animated.hasAnimatedCamera)
        val mid = animated.evaluateCamera(2)
        assertEquals(0.5f, mid.centerX, 0.001f)
        assertEquals(0.5f, mid.centerY, 0.001f)
        assertEquals(1.5f, mid.zoom, 0.001f)
        assertEquals(10f, mid.rotationDeg, 0.001f)
    }

    @Test
    fun layerBlendMode_defaultsToNormal() {
        val layer = LayerData(name = "FX")
        assertEquals(LayerBlendMode.NORMAL, layer.blendMode)
        assertTrue(LayerBlendMode.entries.size >= 6)
    }

    @Test
    fun pointInPolygon_handlesInsideOutsideAndDegenerateCases() {
        val square = listOf(
            NormalizedPoint(0.2f, 0.2f),
            NormalizedPoint(0.6f, 0.2f),
            NormalizedPoint(0.6f, 0.6f),
            NormalizedPoint(0.2f, 0.6f),
        )
        assertTrue(CanvasRenderer.pointInPolygon(0.4f, 0.4f, square))
        assertFalse(CanvasRenderer.pointInPolygon(0.8f, 0.8f, square))
        assertFalse(CanvasRenderer.pointInPolygon(0.1f, 0.4f, square))
        assertFalse(CanvasRenderer.pointInPolygon(0.4f, 0.4f, square.take(2)))
    }

    @Test
    fun findElementsInPolygon_capturesEnclosedStrokesAndIgnoresOthers() {
        val insideStroke = StrokeElement(
            id = "inside",
            points = listOf(NormalizedPoint(0.3f, 0.3f), NormalizedPoint(0.4f, 0.4f)),
        )
        val outsideStroke = StrokeElement(
            id = "outside",
            points = listOf(NormalizedPoint(0.8f, 0.8f), NormalizedPoint(0.9f, 0.9f)),
        )
        val eraserStroke = StrokeElement(
            id = "eraser",
            isEraser = true,
            points = listOf(NormalizedPoint(0.35f, 0.35f)),
        )
        val fillElement = StrokeElement(
            id = "fill",
            fillColorArgb = 0xFFFF0000,
            points = listOf(NormalizedPoint(0.35f, 0.35f)),
        )
        val frame = FrameData(
            elements = listOf(insideStroke, outsideStroke, eraserStroke, fillElement),
        )
        val lasso = listOf(
            NormalizedPoint(0.2f, 0.2f),
            NormalizedPoint(0.6f, 0.2f),
            NormalizedPoint(0.6f, 0.6f),
            NormalizedPoint(0.2f, 0.6f),
        )

        val hits = CanvasRenderer.findElementsInPolygon(frame, lasso)
        assertEquals(setOf("inside"), hits)
    }

    @Test
    fun wave3Models_exposeBrushesLassoAndAlphaLockDefaults() {
        assertTrue(BrushStyle.entries.contains(BrushStyle.AIRBRUSH))
        assertTrue(BrushStyle.entries.contains(BrushStyle.CRAYON))
        assertTrue(BrushStyle.entries.contains(BrushStyle.GLOW))
        assertTrue(SelectMode.entries.contains(SelectMode.LASSO))

        val layer = LayerData(name = "Ink")
        val stroke = StrokeElement(points = listOf(NormalizedPoint(0.5f, 0.5f)))
        assertFalse(layer.alphaLock)
        assertFalse(stroke.alphaClipped)
    }

    @Test
    fun guideSnapEngine_snapsToRulerEllipseAndPerspective() {
        val start = NormalizedPoint(0.2f, 0.2f)
        val ruler = GuideConfig(mode = GuideMode.RULER, centerX = 0.5f, centerY = 0.5f, angleDeg = 0f)
        val onRuler = GuideSnapEngine.snapPointToGuide(NormalizedPoint(0.75f, 0.8f), start, ruler)
        assertEquals(0.75f, onRuler.x, 0.001f)
        assertEquals(0.5f, onRuler.y, 0.001f)

        val ellipse = GuideConfig(mode = GuideMode.ELLIPSE, centerX = 0.5f, centerY = 0.5f, radiusX = 0.2f, radiusY = 0.2f)
        val onEllipse = GuideSnapEngine.snapPointToGuide(NormalizedPoint(0.9f, 0.5f), start, ellipse)
        assertEquals(0.7f, onEllipse.x, 0.002f)
        assertEquals(0.5f, onEllipse.y, 0.002f)

        val persp = GuideConfig(mode = GuideMode.PERSPECTIVE_1PT, horizonY = 0.5f, vp1X = 0.5f)
        val snappedVert = GuideSnapEngine.snapPointToGuide(NormalizedPoint(0.21f, 0.6f), start, persp)
        assertEquals(0.2f, snappedVert.x, 0.005f)
    }

    @Test
    fun wave4Models_loopRangeTagsMarkersAndTimelapseSteps() {
        val frame1 = FrameData(
            tag = FrameTag.KEY,
            label = "Jump",
            elements = listOf(
                StrokeElement(
                    points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.4f, 0.4f)),
                    brushStyle = BrushStyle.SMUDGE,
                    gradientStyle = GradientStyle.LINEAR,
                    gradientEndColorArgb = 0xFF00A6FF,
                ),
                StrokeElement(
                    points = listOf(NormalizedPoint(0.5f, 0.5f), NormalizedPoint(0.6f, 0.6f)),
                ),
            ),
        )
        val proj = ProjectData(
            title = "Wave 4",
            frameCount = 5,
            loopInFrame = 1,
            loopOutFrame = 3,
            sceneMarkers = listOf(SceneMarker(frameIndex = 2, name = "Impact")),
            layers = listOf(LayerData(name = "Char", frames = listOf(FrameData(), frame1, FrameData(), FrameData(), FrameData()))),
        )
        assertTrue(proj.hasLoopRange)
        assertEquals(1, proj.effectiveLoopStart)
        assertEquals(3, proj.effectiveLoopEnd)
        assertEquals(FrameTag.KEY, frame1.tag)
        assertEquals("Impact", proj.sceneMarkers.first().name)
        assertTrue(BrushStyle.entries.contains(BrushStyle.SMUDGE))
        assertTrue(TimelapseEngine.totalStepCount(proj, 1, 3) >= 5)
    }

    @Test
    fun wave5Models_effectsSfxSymbolsTemplatesAndPresets() {
        val defaultFx = LayerEffectConfig()
        assertTrue(defaultFx.isDefault)
        val gradedFx = LayerEffectConfig(brightness = 18f, contrast = 1.2f, saturation = 1.4f, hueShiftDeg = 45f, glowRadius = 8f)
        assertFalse(gradedFx.isDefault)

        val clip = SfxClip(filePath = "/tmp/pop.wav", displayName = "Pop", frameIndex = 3, volume = 0.8f)
        assertEquals(3, clip.frameIndex)
        assertEquals("Pop", clip.displayName)

        val sym = SymbolItem(
            name = "Wave Hand",
            elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.2f, 0.3f), NormalizedPoint(0.6f, 0.7f)))),
        )
        assertEquals("Wave Hand", sym.name)
        assertEquals(1, sym.elements.size)

        for (tpl in ProjectTemplate.entries) {
            val created = StarterProjects.createFromTemplate(tpl, "Test ${tpl.label}", tpl.defaultFps, 1f, 0xFFFFFFFF)
            assertEquals(tpl.defaultFrames, created.frameCount)
            assertEquals(2, created.layers.size)
            assertTrue(created.layers.all { it.frames.size == tpl.defaultFrames })
        }

        assertEquals(9f / 16f, ExportSocialPreset.TIKTOK_REEL.aspectOverride!!, 0.001f)
        assertEquals(16f / 9f, ExportSocialPreset.YOUTUBE_HD.aspectOverride!!, 0.001f)
        assertTrue(BottomBarCategory.entries.contains(BottomBarCategory.DRAW))
        assertTrue(BottomBarCategory.entries.contains(BottomBarCategory.STAGE))
    }

    @Test
    fun wave6_motionPathCurveOffsetsAndBaking() {
        assertEquals(0f, MotionPathEngine.evaluateSpeedCurve(0f, 0.4f, 0.4f), 0.001f)
        assertEquals(1f, MotionPathEngine.evaluateSpeedCurve(1f, 0.4f, 0.4f), 0.001f)

        val samples = MotionPathEngine.sampleCurve(0.5f, 0.5f, 12)
        assertEquals(13, samples.size)
        assertEquals(0f, samples.first().second, 0.001f)
        assertEquals(1f, samples.last().second, 0.001f)

        for (preset in MotionPathPreset.entries) {
            val mid = MotionPathEngine.evaluateOffsetForPreset(preset, 0.5f)
            assertTrue(mid.x.isFinite() && mid.y.isFinite())
        }

        val kfs = MotionPathEngine.generateCameraKeyframes(0, 4, MotionPathPreset.ARC_JUMP, 0.3f, 0.3f)
        assertEquals(5, kfs.size)
        assertEquals(0, kfs.first().frameIndex)
        assertEquals(4, kfs.last().frameIndex)

        val src = listOf(StrokeElement(points = listOf(NormalizedPoint(0.5f, 0.5f), NormalizedPoint(0.55f, 0.55f))))
        val frames = MutableList(5) { FrameData() }
        MotionPathEngine.applyPathToElements(src, frames, 0, 4, MotionPathPreset.LINEAR_SLIDE, 0.2f, 0.2f)
        assertTrue(frames.all { it.elements.isNotEmpty() })
        val firstX = frames.first().elements.first().points.first().x
        val lastX = frames.last().elements.first().points.first().x
        assertTrue(lastX > firstX)
    }

    @Test
    fun wave6_lipSyncVisemesShadowsClipMasksAndAspectFilters() {
        val noAudio = ProjectData(title = "Silent", frameCount = 6)
        val fallback = LipSyncEngine.suggestVisemesForProject(noAudio)
        assertEquals(6, fallback.size)

        val withAudio = ProjectData(
            title = "Talk",
            frameCount = 4,
            audioTrack = AudioTrackData(
                filePath = "/tmp/v.wav",
                displayName = "Voice",
                durationMs = 1000L,
                waveformPeaks = listOf(0.05f, 0.22f, 0.55f, 0.90f),
            ),
        )
        val mapped = LipSyncEngine.suggestVisemesForProject(withAudio)
        assertEquals(VisemeShape.REST, mapped[0])
        assertEquals(VisemeShape.M, mapped[1])
        assertEquals(VisemeShape.O, mapped[2])
        assertEquals(VisemeShape.A, mapped[3])

        for (shape in VisemeShape.entries) {
            assertTrue(LipSyncEngine.createMouthElements(shape).isNotEmpty())
        }

        val shadowFx = LayerEffectConfig(shadowOffsetX = 0.02f, shadowOffsetY = 0.02f, shadowBlur = 6f)
        assertTrue(shadowFx.hasShadow)
        assertFalse(shadowFx.isDefault)
        assertFalse(LayerData(name = "Mask").clipToLayerBelow)

        assertEquals(1f, AspectFilter.SQUARE.ratio!!, 0.001f)
        assertEquals(16f / 9f, AspectFilter.LANDSCAPE.ratio!!, 0.001f)
        assertEquals(9f / 16f, AspectFilter.PORTRAIT.ratio!!, 0.001f)
        assertEquals(4f / 3f, AspectFilter.CLASSIC.ratio!!, 0.001f)
    }
}
