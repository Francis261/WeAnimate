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
import com.example.engine.AudioMixerEngine
import com.example.engine.CanvasRenderer
import com.example.engine.GuideSnapEngine
import com.example.engine.LipSyncEngine
import com.example.engine.MotionPathEngine
import com.example.engine.TimelapseEngine
import com.example.engine.TweenEngine
import com.example.ui.components.BottomBarCategory
import com.example.ui.components.ScreenFormFactor
import com.example.ui.components.classifyFormFactor
import androidx.compose.ui.unit.dp
import com.example.data.model.HarmonyMode
import com.example.data.model.LayerRigConfig
import com.example.data.model.ParticlePreset
import com.example.data.model.ActionBurstPreset
import com.example.data.model.ModelSheetPreset
import com.example.data.model.ScreenOverlayConfig
import com.example.data.model.ScreenOverlayMode
import com.example.engine.ActionBurstEngine
import com.example.engine.BeatSyncEngine
import com.example.engine.ColorHarmonyEngine
import com.example.engine.LayerCleanupEngine
import com.example.engine.LoopCheckerEngine
import com.example.engine.ParticleFxEngine
import com.example.engine.ProjectStatsEngine
import com.example.engine.RigEngine
import com.example.data.model.CelShadeMode
import com.example.data.model.CyclePreset
import com.example.data.model.LetterboxPreset
import com.example.data.model.SafeZoneMode
import com.example.data.model.SquashStretchPreset
import com.example.data.model.TransitionPreset
import com.example.engine.CelShadeEngine
import com.example.engine.CycleGuideEngine
import com.example.engine.SquashStretchEngine
import com.example.engine.StrokeCleanupEngine
import com.example.ai.AiAnimationAssistant
import com.example.ai.artist.AiArtistNativeToolExecutor
import com.example.ai.artist.ArtistElementSpec
import com.example.ai.artist.ArtistFrameSpec
import com.example.ai.artist.ArtistNativeToolCall
import com.example.ai.artist.ArtistNativeToolKind
import com.example.ai.artist.ArtistPoint
import com.example.ai.artist.ArtistTaskState
import com.example.data.model.KeyframeEasing
import com.example.data.model.SceneTransition
import com.example.engine.SceneSequenceEngine
import com.example.engine.TimelineCellEngine
import com.example.engine.TimelineCellRef
import com.example.engine.TransitionEngine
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

    @Test
    fun wave7_particlesHarmoniesRecolorBeatsStatsAndRig() {
        for (preset in ParticlePreset.entries) {
            val frames = ParticleFxEngine.generateParticleFrames(preset, frameCount = 8, density = 14)
            assertEquals(8, frames.size)
            assertTrue(frames.any { it.elements.isNotEmpty() })
        }

        for (mode in HarmonyMode.entries) {
            val colors = ColorHarmonyEngine.generateHarmony(0xFFFF1F71L, mode)
            assertEquals(5, colors.size)
        }
        val orig = listOf(StrokeElement(colorArgb = 0xFFFF1F71L, points = listOf(NormalizedPoint(0.2f, 0.2f))))
        val (swapped, count) = ColorHarmonyEngine.recolorElements(orig, 0xFFFF1F71L, 0xFF00D4FFL)
        assertEquals(1, count)
        assertEquals(0xFF00D4FFL, swapped.first().colorArgb)

        assertEquals(6f, BeatSyncEngine.bpmToFramesPerBeat(120, 12), 0.01f)
        assertEquals(120, BeatSyncEngine.estimateBpmFromTaps(listOf(0L, 500L, 1000L, 1500L)))
        val beats = BeatSyncEngine.generateBeatMarkers(frameCount = 24, fps = 12, bpm = 120)
        assertEquals(4, beats.size)
        assertEquals("B1", beats.first().name)

        val statsProj = ProjectData(
            title = "Stats",
            frameCount = 3,
            fps = 12,
            layers = listOf(
                LayerData(
                    name = "Main",
                    parallaxDepth = 1.4f,
                    frames = listOf(
                        FrameData(elements = orig),
                        FrameData(),
                        FrameData(elements = swapped),
                    ),
                )
            ),
        )
        val stats = ProjectStatsEngine.computeStats(statsProj)
        assertEquals(2, stats.totalStrokes)
        assertEquals(listOf(1), stats.blankFrameIndices)
        assertEquals(1.4f, statsProj.layers.first().parallaxDepth, 0.001f)

        val rig = LayerRigConfig(enabled = true, pivotX = 0.5f, pivotY = 0.7f, swingStartDeg = -30f, swingEndDeg = 30f)
        val rigFrames = MutableList(5) { FrameData() }
        RigEngine.bakeSwingAnimation(rigFrames, rig, 0, 4, easeInOut = false, pingPong = false)
        assertEquals(-30f, rigFrames.first().transform.rotationDeg, 0.01f)
        assertEquals(0f, rigFrames[2].transform.rotationDeg, 0.01f)
        assertEquals(30f, rigFrames.last().transform.rotationDeg, 0.01f)
    }

    @Test
    fun wave8_actionBurstsLoopCheckerCleanupAndFinishing() {
        for (preset in ActionBurstPreset.entries) {
            val frames = ActionBurstEngine.generateBurstFrames(
                preset = preset,
                frameCount = 3,
                intensity = 0.8f,
                colorArgb = 0xFF16161DL,
                accentColorArgb = 0xFFFFFFFFL,
            )
            assertEquals(3, frames.size)
            assertTrue(frames.any { it.elements.isNotEmpty() })
        }

        val matchingStroke = StrokeElement(points = listOf(NormalizedPoint(0.3f, 0.3f), NormalizedPoint(0.4f, 0.4f)))
        val farStroke = StrokeElement(points = listOf(NormalizedPoint(0.85f, 0.85f), NormalizedPoint(0.95f, 0.95f)))

        val smoothLoop = ProjectData(
            title = "Smooth Loop",
            frameCount = 2,
            layers = listOf(LayerData(name = "Main", frames = listOf(FrameData(elements = listOf(matchingStroke)), FrameData(elements = listOf(matchingStroke))))),
        )
        val roughLoop = ProjectData(
            title = "Rough Loop",
            frameCount = 2,
            layers = listOf(LayerData(name = "Main", frames = listOf(FrameData(elements = listOf(matchingStroke)), FrameData(elements = listOf(farStroke))))),
        )
        val smoothReport = LoopCheckerEngine.evaluateLoopSeam(smoothLoop)
        val roughReport = LoopCheckerEngine.evaluateLoopSeam(roughLoop)
        assertTrue(smoothReport.scorePercent >= roughReport.scorePercent)

        val bridged = LoopCheckerEngine.bridgeLoop(roughLoop, bridgeCount = 2)
        assertEquals(4, bridged.frameCount)
        assertTrue(bridged.layers.all { it.frames.size == 4 })

        val multiLayer = ProjectData(
            title = "Cleanup",
            frameCount = 4,
            layers = listOf(
                LayerData(name = "Bottom", frames = listOf(FrameData(elements = listOf(matchingStroke)), FrameData(), FrameData(), FrameData())),
                LayerData(name = "Top", frames = listOf(FrameData(elements = listOf(farStroke)), FrameData(), FrameData(), FrameData())),
            ),
        )
        val merged = LayerCleanupEngine.mergeLayerDown(multiLayer, 1)
        assertEquals(1, merged.layers.size)
        assertEquals(2, merged.layers.first().frames.first().elements.size)

        val flattened = LayerCleanupEngine.flattenVisibleLayers(multiLayer)
        assertEquals(1, flattened.layers.size)
        assertEquals(2, flattened.layers.first().frames.first().elements.size)

        val spread = LayerCleanupEngine.spreadFrameToAll(multiLayer.layers.first(), 4, 0)
        assertTrue(spread.frames.all { it.elements.isNotEmpty() })

        val (trimmed, removed) = LayerCleanupEngine.trimBlankTailFrames(multiLayer)
        assertEquals(2, removed)
        assertEquals(2, trimmed.frameCount)

        val overlay = ScreenOverlayConfig(mode = ScreenOverlayMode.FILM_GRAIN, intensity = 0.65f)
        assertEquals(ScreenOverlayMode.FILM_GRAIN, overlay.mode)
        assertTrue(ModelSheetPreset.entries.contains(ModelSheetPreset.CHIBI_3))
        assertTrue(ModelSheetPreset.entries.contains(ModelSheetPreset.HEROIC_75))
    }

    @Test
    fun wave9_squashCyclesCelShadeStrokeCleanupAndTransitions() {
        val baseStroke = StrokeElement(
            points = listOf(
                NormalizedPoint(0.1f, 0.5f),
                NormalizedPoint(0.2f, 0.502f),
                NormalizedPoint(0.3f, 0.499f),
                NormalizedPoint(0.4f, 0.501f),
                NormalizedPoint(0.5f, 0.5f),
                NormalizedPoint(0.6f, 0.501f),
                NormalizedPoint(0.7f, 0.5f),
            ),
            strokeWidthNorm = 0.012f,
        )
        val baseFrames = List(6) { FrameData(elements = listOf(baseStroke)) }

        // Squash & stretch preserves rough volume and smear creates ghosts
        val bounced = SquashStretchEngine.applyPresetToFrames(
            frames = baseFrames,
            startFrame = 0,
            endFrame = 5,
            preset = SquashStretchPreset.BOUNCE_SQUASH,
            intensity = 0.8f,
        )
        assertTrue(bounced.any { it.transform.scaleX != 1f || it.transform.scaleY != 1f })
        val smeared = SquashStretchEngine.applyPresetToFrames(
            frames = baseFrames,
            startFrame = 0,
            endFrame = 2,
            preset = SquashStretchPreset.SPEED_SMEAR,
            intensity = 0.7f,
        )
        assertEquals(3, smeared.first().elements.size)

        // Procedural cycle guide frames exist for every preset
        for (preset in CyclePreset.entries) {
            val frames = CycleGuideEngine.generateCycleFrames(preset, frameCount = 8)
            assertEquals(8, frames.size)
            assertTrue(frames.all { it.elements.isNotEmpty() })
        }

        // Cel-shade pass clips to layer below and doubles elements for DUAL_TONE
        val srcLayer = LayerData(name = "Ink", frames = baseFrames)
        val celLayer = CelShadeEngine.generateCelPassLayer(srcLayer, CelShadeMode.DUAL_TONE)
        assertTrue(celLayer.clipToLayerBelow)
        assertEquals(2, celLayer.frames.first().elements.size)

        // Stroke cleanup simplifies colinear wobble points and scales stroke width
        val (cleaned, removedPts) = StrokeCleanupEngine.cleanupLayer(
            layer = srcLayer,
            onlyFrameIndex = 0,
            smoothPasses = 2,
            simplifyTolerance = 0.01f,
            widthMultiplier = 1.5f,
            taperOverride = true,
        )
        assertTrue(removedPts > 0)
        val polishedEl = cleaned.frames.first().elements.first()
        assertEquals(0.018f, polishedEl.strokeWidthNorm, 0.001f)
        assertTrue(polishedEl.tapered)

        // Transitions & impact shake
        for (preset in TransitionPreset.entries) {
            if (preset == TransitionPreset.IMPACT_SHAKE) {
                val shake = TransitionEngine.generateImpactShakeKeyframes(emptyList(), 12, startFrame = 2, durationFrames = 5)
                assertEquals(6, shake.size)
                assertEquals(1f, shake.last().zoom, 0.001f)
            } else {
                val fx = TransitionEngine.generateTransitionLayer(preset, 12, startFrame = 1, durationFrames = 4)
                assertEquals(12, fx.frames.size)
                assertTrue(fx.frames.any { it.elements.isNotEmpty() })
            }
        }

        // Framing enums & defaults
        assertEquals(SafeZoneMode.OFF, ProjectData(title = "Default").safeZoneMode)
        assertEquals(LetterboxPreset.OFF, ProjectData(title = "Default").letterboxPreset)
    }

    @Test
    fun aiAssistant_parsesHexColorsSafely() {
        assertEquals(0xFFFF1F71L, AiAnimationAssistant.parseHexColorRgb("FF1F71"))
        assertEquals(0xFF00D4FFL, AiAnimationAssistant.parseHexColorRgb("00d4ff"))
        assertEquals(null, AiAnimationAssistant.parseHexColorRgb("ZZZ"))
        assertEquals(null, AiAnimationAssistant.parseHexColorRgb("#123456"))
    }

    @Test
    fun aiAgent_convertsVectorSpecsAndExecutesToolBatch() {
        assertEquals(0xFFFF1F71L, AiArtistNativeToolExecutor.parseHexColor("#FF1F71"))
        assertEquals(0xFF00D4FFL, AiArtistNativeToolExecutor.parseHexColor("00d4ff"))
        assertEquals(null, AiArtistNativeToolExecutor.parseHexColor("#12"))

        val ovalEl = AiArtistNativeToolExecutor.toNativeStrokeElement(
            ArtistElementSpec(
                shape = "OVAL",
                colorHex = "#FF1F71",
                filled = true,
                points = listOf(ArtistPoint(0.2f, 0.2f), ArtistPoint(0.6f, 0.6f)),
            )
        )
        assertEquals(ShapeKind.OVAL, ovalEl?.shapeKind)
        assertTrue(ovalEl?.shapeFilled == true)

        val pathEl = AiArtistNativeToolExecutor.toNativeStrokeElement(
            ArtistElementSpec(
                shape = "PATH",
                colorHex = "#00D4FF",
                smoothCurve = false,
                points = listOf(ArtistPoint(0.1f, 0.5f), ArtistPoint(0.5f, 0.2f), ArtistPoint(0.9f, 0.5f)),
            )
        )
        assertEquals(null, pathEl?.shapeKind)
        assertEquals(3, pathEl?.points?.size)

        val textEl = AiArtistNativeToolExecutor.toNativeStrokeElement(
            ArtistElementSpec(
                shape = "TEXT",
                colorHex = "#FFFFFF",
                points = listOf(ArtistPoint(0.5f, 0.15f)),
                text = "BOOM!",
            )
        )
        assertEquals("BOOM!", textEl?.textContent)

        val baseProject = ProjectData(
            title = "AI Test",
            frameCount = 6,
            fps = 12,
            layers = listOf(LayerData(name = "Base", frames = List(6) { FrameData() })),
        )
        val starSpec = ArtistElementSpec(
            shape = "STAR",
            colorHex = "#FFD166",
            filled = true,
            points = listOf(ArtistPoint(0.3f, 0.3f), ArtistPoint(0.7f, 0.7f)),
        )
        val outcome = AiArtistNativeToolExecutor.executeBatch(
            initialProject = baseProject,
            initialTask = ArtistTaskState(originalRequest = "AI Test", mainObjective = "AI Test"),
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.DRAW_ELEMENTS,
                    layerName = "Hero Star",
                    elements = listOf(starSpec),
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.CREATE_PRODUCTION,
                    layerName = "Rocket Run",
                    frameCount = 10,
                    fps = 16,
                    gradientBottomHex = "#0E1020",
                    frames = listOf(
                        ArtistFrameSpec(frameIndex = 0, elements = listOf(starSpec), offsetY = 0.2f),
                        ArtistFrameSpec(frameIndex = 9, elements = listOf(starSpec), offsetY = -0.2f),
                    ),
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SAVE_TO_ASSET_LIBRARY,
                    assetName = "Gold Star",
                    elements = listOf(starSpec),
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SET_PALETTE,
                    assetName = "Midnight",
                    hexColors = listOf("#0E1020", "#1E2238", "#FF1F71", "#00D4FF", "#FFD166"),
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.ADD_PARTICLES,
                    preset = "EMBERS",
                    intensity = 0.6f,
                ),
                ArtistNativeToolCall(
                    tool = ArtistNativeToolKind.SET_DIRECTOR_STYLE,
                    overlayMode = "FILM_GRAIN",
                    letterbox = "CINEMA_235",
                ),
            ),
        )

        assertEquals(10, outcome.updatedProject.frameCount)
        assertEquals(16, outcome.updatedProject.fps)
        assertEquals(0xFF0E1020L, outcome.updatedProject.backgroundColorArgb)
        // Base + Hero Star + Rocket Run + FX Embers
        assertEquals(4, outcome.updatedProject.layers.size)
        assertEquals(1, outcome.newSymbols.size)
        assertEquals("Gold Star", outcome.newSymbols.first().name)
        assertEquals(1, outcome.newPalettes.size)
        assertEquals(5, outcome.newPalettes.first().second.size)
        assertEquals(ScreenOverlayMode.FILM_GRAIN, outcome.updatedProject.screenOverlay.mode)
        assertEquals(LetterboxPreset.CINEMA_235, outcome.updatedProject.letterboxPreset)
        assertTrue(outcome.errors.isEmpty())
    }

    @Test
    fun multiScene_addSwitchDuplicateReorderDeleteAndExpand() {
        val initialStroke = StrokeElement(points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.5f, 0.5f)))
        var proj = ProjectData(
            title = "Walk Into Room",
            fps = 12,
            frameCount = 6,
            backgroundColorArgb = 0xFFEBF5FFL,
            layers = listOf(
                LayerData(
                    name = "Outside",
                    frames = List(6) { i ->
                        if (i == 0) FrameData(elements = listOf(initialStroke), tag = FrameTag.KEY, label = "Stand") else FrameData()
                    },
                )
            ),
        )
        assertEquals(1, proj.totalSceneCount)
        assertEquals("Scene 1", proj.activeSceneName)

        // Add Scene 2 with different timeline length & background color
        proj = proj.addScene(
            name = "Enters Room",
            newFrameCount = 10,
            newFps = 16,
            newBackgroundColorArgb = 0xFF2B221EL,
        )
        assertEquals(2, proj.totalSceneCount)
        assertEquals(1, proj.activeSceneIndex)
        assertEquals("Enters Room", proj.activeSceneName)
        assertEquals(10, proj.frameCount)
        assertEquals(16, proj.fps)
        assertEquals(0xFF2B221EL, proj.backgroundColorArgb)
        assertEquals(16, proj.totalFramesAcrossAllScenes)

        // Switch back to Scene 1 and confirm its timeline & strokes were preserved
        proj = proj.switchToScene(0)
        assertEquals(0, proj.activeSceneIndex)
        assertEquals(6, proj.frameCount)
        assertEquals(12, proj.fps)
        assertEquals(0xFFEBF5FFL, proj.backgroundColorArgb)
        assertEquals(1, proj.layers.first().frames.first().elements.size)
        assertEquals("Stand", proj.layers.first().frames.first().label)

        // Rename & duplicate
        proj = proj.renameScene(0, "Outside Street")
        assertEquals("Outside Street", proj.activeSceneName)
        proj = proj.duplicateScene(0)
        assertEquals(3, proj.totalSceneCount)
        assertEquals("Outside Street Copy", proj.activeSceneName)

        // Move & delete
        proj = proj.moveScene(fromIndex = 2, toIndex = 0)
        assertEquals("Enters Room", proj.normalizedScenes().first().name)
        proj = proj.deleteScene(0)
        assertEquals(2, proj.totalSceneCount)

        // Expand across all scenes for continuous export
        val expanded = proj.expandAllSceneFrames()
        assertEquals(12, expanded.size)
    }

    @Test
    fun wave10_easingInterpolationHierarchyRigAndAiMultiSceneTools() {
        // Easing curves stay bounded & honor endpoints / HOLD
        assertEquals(0f, SceneSequenceEngine.evaluateEasing(KeyframeEasing.LINEAR, 0f), 0.001f)
        assertEquals(0.5f, SceneSequenceEngine.evaluateEasing(KeyframeEasing.LINEAR, 0.5f), 0.001f)
        assertEquals(1f, SceneSequenceEngine.evaluateEasing(KeyframeEasing.LINEAR, 1f), 0.001f)
        assertEquals(0f, SceneSequenceEngine.evaluateEasing(KeyframeEasing.HOLD, 0.9f), 0.001f)
        assertEquals(1f, SceneSequenceEngine.evaluateEasing(KeyframeEasing.HOLD, 1f), 0.001f)
        assertTrue(SceneSequenceEngine.evaluateEasing(KeyframeEasing.BOUNCE, 0.7f) in 0f..1.05f)
        assertEquals(0.5f, SceneSequenceEngine.evaluateEasing(KeyframeEasing.SMOOTH, 0.5f), 0.001f)

        // Auto-interpolation between FrameTag.KEY poses fills intermediate frames
        val keyFrames = listOf(
            FrameData(tag = FrameTag.KEY, keyframeEasing = KeyframeEasing.LINEAR, transform = LayerTransform(offsetX = 0f, rotationDeg = 0f)),
            FrameData(),
            FrameData(),
            FrameData(tag = FrameTag.KEY, transform = LayerTransform(offsetX = 0.3f, rotationDeg = 90f)),
        )
        val (baked, updatedCount) = SceneSequenceEngine.interpolateBetweenKeyframes(keyFrames)
        assertEquals(2, updatedCount)
        assertEquals(0.1f, baked[1].transform.offsetX, 0.001f)
        assertEquals(30f, baked[1].transform.rotationDeg, 0.01f)
        assertEquals(0.2f, baked[2].transform.offsetX, 0.001f)
        assertEquals(60f, baked[2].transform.rotationDeg, 0.01f)

        // Parent-child puppet transform composition & cycle safety
        val body = LayerData(id = "body", name = "Body", frames = listOf(FrameData(transform = LayerTransform(offsetX = 0.2f, offsetY = 0.1f, scale = 1.5f))))
        val arm = LayerData(id = "arm", name = "Arm", parentLayerId = "body", frames = listOf(FrameData(transform = LayerTransform(offsetX = 0.1f, rotationDeg = 20f))))
        val layers = listOf(body, arm)
        val armResolved = SceneSequenceEngine.resolveHierarchyTransform(layers, 1, 0)
        assertEquals(0.35f, armResolved.offsetX, 0.001f)
        assertEquals(0.1f, armResolved.offsetY, 0.001f)
        assertEquals(20f, armResolved.rotationDeg, 0.01f)
        assertTrue(SceneSequenceEngine.wouldCreateCycle(layers, "body", "arm"))
        assertTrue(SceneSequenceEngine.wouldCreateCycle(layers, "body", "body"))
        assertFalse(SceneSequenceEngine.wouldCreateCycle(layers, "arm", "body"))

        // AI Multi-Scene Director tools
        val base = ProjectData(title = "Film", frameCount = 6, fps = 12, layers = listOf(LayerData(name = "Hero", frames = List(6) { FrameData() })))
        val out = AiArtistNativeToolExecutor.executeBatch(
            initialProject = base,
            initialTask = ArtistTaskState(originalRequest = "Film", mainObjective = "Film"),
            frameIndex = 0,
            initialActiveLayerIndex = 0,
            calls = listOf(
                ArtistNativeToolCall(tool = ArtistNativeToolKind.ADD_SCENE, assetName = "Inside Room", frameCount = 8, fps = 16, gradientBottomHex = "#1E1B2E", transition = "CROSSFADE", durationFrames = 5),
                ArtistNativeToolCall(tool = ArtistNativeToolKind.ADD_KEYFRAME, frameIndex = 3, assetName = "Step", offsetX = 0.25f, easing = "BOUNCE"),
                ArtistNativeToolCall(tool = ArtistNativeToolKind.SWITCH_SCENE, sceneIndex = 0),
            ),
        )
        assertEquals(2, out.updatedProject.totalSceneCount)
        assertEquals(0, out.updatedProject.activeSceneIndex)
        assertEquals(SceneTransition.CROSSFADE, out.updatedProject.transitionOut)
        assertEquals(5, out.updatedProject.transitionFrames)
        val room = out.updatedProject.switchToScene(1)
        assertEquals("Inside Room", room.activeSceneName)
        assertEquals(FrameTag.KEY, room.layers.first().frames[3].tag)
        assertEquals(KeyframeEasing.BOUNCE, room.layers.first().frames[3].keyframeEasing)
        assertEquals(0.25f, room.layers.first().frames[3].transform.offsetX, 0.001f)
    }

    @Test
    fun wave11_audioMixerAndAdaptiveFormFactors() {
        // Fade envelope math
        assertEquals(0f, AudioMixerEngine.computeFadeGain(0L, 1000L, 200L, 200L), 0.001f)
        assertEquals(0.5f, AudioMixerEngine.computeFadeGain(100L, 1000L, 200L, 200L), 0.001f)
        assertEquals(1f, AudioMixerEngine.computeFadeGain(500L, 1000L, 200L, 200L), 0.001f)
        assertEquals(0.5f, AudioMixerEngine.computeFadeGain(900L, 1000L, 200L, 200L), 0.001f)
        assertEquals(0f, AudioMixerEngine.computeFadeGain(1000L, 1000L, 200L, 200L), 0.001f)

        // PCM mixing into master mix buffer
        val master = FloatArray(1000)
        val clip = FloatArray(200) { 0.5f }
        AudioMixerEngine.mixPcmInto(master, clip, startSampleIndex = 100, volume = 0.8f)
        assertEquals(0f, master[50], 0.001f)
        assertEquals(0.4f, master[150], 0.001f)
        assertEquals(0f, master[350], 0.001f)

        // Multi-scene schedule with transition duration + SFX master volume scaling
        val track1 = AudioTrackData(filePath = "/tmp/s1.m4a", displayName = "S1", durationMs = 1000L, volume = 0.9f)
        val sfx1 = SfxClip(filePath = "/tmp/pop.wav", displayName = "Pop", frameIndex = 2, volume = 0.5f)
        val base = ProjectData(
            title = "MultiAudio",
            frameCount = 6,
            fps = 12,
            audioTrack = track1,
            sfxClips = listOf(sfx1),
        ).updateSceneAudioMix(0, fadeInMs = 150L, fadeOutMs = 200L, sfxMasterVolume = 0.6f)
            .updateSceneTransition(0, SceneTransition.CROSSFADE, durationFrames = 4)
            .addScene("Scene 2", newFrameCount = 6, newFps = 12, newBackgroundColorArgb = 0xFF101020L)
            .copy(audioTrack = AudioTrackData(filePath = "/tmp/s2.m4a", displayName = "S2", durationMs = 500L, volume = 1f))

        val (clips, totalMs) = AudioMixerEngine.buildSchedule(base, exportFps = 12, exportAllScenes = true, loopCount = 1)
        assertEquals(3, clips.size)
        // Scene 1 track at 0ms with fade in/out
        assertEquals(0L, clips[0].startMs)
        assertEquals(150L, clips[0].fadeInMs)
        assertEquals(200L, clips[0].fadeOutMs)
        // SFX scaled by 0.6 master volume
        assertEquals(0.3f, clips[1].volume, 0.001f)
        // Scene 2 track offset by 6 frames + 4 transition frames = 10 frames at 12fps = 833ms
        assertEquals((10 * 1000L) / 12, clips[2].startMs)
        assertTrue(totalMs > 1200L)

        // Adaptive screen form factor breakpoints (phone, foldable, tablet, desktop/TV)
        assertEquals(ScreenFormFactor.COMPACT, classifyFormFactor(390.dp))
        assertFalse(ScreenFormFactor.COMPACT.isWideScreen)
        assertEquals(ScreenFormFactor.MEDIUM, classifyFormFactor(720.dp))
        assertTrue(ScreenFormFactor.MEDIUM.isWideScreen)
        assertFalse(ScreenFormFactor.MEDIUM.showLabeledLeftRail)
        assertEquals(ScreenFormFactor.EXPANDED, classifyFormFactor(1024.dp))
        assertTrue(ScreenFormFactor.EXPANDED.showLabeledLeftRail)
        assertEquals(ScreenFormFactor.TV_DESKTOP, classifyFormFactor(1440.dp))
        assertEquals(368.dp, ScreenFormFactor.TV_DESKTOP.rightInspectorWidth)
    }

    @Test
    fun timelineCellEngine_isolatesPerLayerEditsAndSupportsMultiSelectMoves() {
        fun taggedFrame(label: String): FrameData = FrameData(
            label = label,
            elements = listOf(StrokeElement(points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.4f, 0.4f)))),
        )

        val base = ProjectData(
            title = "Isolation",
            frameCount = 4,
            layers = listOf(
                LayerData(name = "Snow FX", frames = listOf(taggedFrame("S0"), taggedFrame("S1"), taggedFrame("S2"), taggedFrame("S3"))),
                LayerData(name = "Lip-Sync", frames = listOf(taggedFrame("L0"), taggedFrame("L1"), taggedFrame("L2"), taggedFrame("L3"))),
                LayerData(name = "Rain FX", frames = listOf(taggedFrame("R0"), taggedFrame("R1"), taggedFrame("R2"), taggedFrame("R3"))),
            ),
        )

        // 1. Add blank frame on Rain FX (layer 2) after frame 0 -> ONLY Rain FX shifts
        val (afterAdd, addedIdx) = TimelineCellEngine.addBlankFrameOnLayer(base, layerIndex = 2, afterFrameIndex = 0)
        assertEquals(1, addedIdx)
        assertEquals(5, afterAdd.frameCount)
        assertEquals(listOf("R0", "", "R1", "R2", "R3"), afterAdd.layers[2].frames.map { it.label })
        // Lip-Sync & Snow FX keep exact original positions
        assertEquals(listOf("L0", "L1", "L2", "L3", ""), afterAdd.layers[1].frames.map { it.label })
        assertEquals(listOf("S0", "S1", "S2", "S3", ""), afterAdd.layers[0].frames.map { it.label })

        // 2. Duplicate frame on Rain FX only
        val (afterDup, dupIdx) = TimelineCellEngine.duplicateFrameOnLayer(base, layerIndex = 2, frameIndex = 1)
        assertEquals(2, dupIdx)
        assertEquals(5, afterDup.frameCount)
        assertEquals(listOf("R0", "R1", "R1", "R2", "R3"), afterDup.layers[2].frames.map { it.label })
        assertEquals(listOf("L0", "L1", "L2", "L3", ""), afterDup.layers[1].frames.map { it.label })

        // 3. Delete frame on Rain FX only (trailing blank column across all layers trimmed on afterAdd)
        val (afterDel, nextIdx) = TimelineCellEngine.deleteFrameOnLayer(afterAdd, layerIndex = 2, frameIndex = 1)
        assertEquals(1, nextIdx)
        assertEquals(4, afterDel.frameCount)
        assertEquals(listOf("R0", "R1", "R2", "R3"), afterDel.layers[2].frames.map { it.label })
        assertEquals(listOf("L0", "L1", "L2", "L3"), afterDel.layers[1].frames.map { it.label })

        // Append blank frame after the last frame on Lip-Sync (layer 1)
        val (afterAppend, appendIdx) = TimelineCellEngine.addBlankFrameOnLayer(base, layerIndex = 1, afterFrameIndex = base.frameCount - 1)
        assertEquals(4, appendIdx)
        assertEquals(5, afterAppend.frameCount)
        assertEquals(listOf("L0", "L1", "L2", "L3", ""), afterAppend.layers[1].frames.map { it.label })
        assertEquals(listOf("R0", "R1", "R2", "R3", ""), afterAppend.layers[2].frames.map { it.label })

        // 4. Same-layer reorder on Rain FX does NOT affect Lip-Sync or Snow FX
        val reordered = TimelineCellEngine.moveSingleCell(base, fromLayer = 2, fromFrame = 0, toLayer = 2, toFrame = 2)
        assertEquals(listOf("R1", "R2", "R0", "R3"), reordered.layers[2].frames.map { it.label })
        assertEquals(listOf("L0", "L1", "L2", "L3"), reordered.layers[1].frames.map { it.label })
        assertEquals(listOf("S0", "S1", "S2", "S3"), reordered.layers[0].frames.map { it.label })

        // 5. Cross-layer drag swap between non-empty cells
        val swapped = TimelineCellEngine.moveSingleCell(base, fromLayer = 2, fromFrame = 1, toLayer = 0, toFrame = 2)
        assertEquals("R1", swapped.layers[0].frames[2].label)
        assertEquals("S2", swapped.layers[2].frames[1].label)

        // 6. Cross-layer drag move into empty slot leaves blank slot behind
        val sparse = base.copy(
            layers = listOf(
                base.layers[0].copy(frames = listOf(FrameData(), FrameData(), FrameData(), FrameData())),
                base.layers[1],
                base.layers[2],
            ),
        )
        val movedToEmpty = TimelineCellEngine.moveSingleCell(sparse, fromLayer = 2, fromFrame = 2, toLayer = 0, toFrame = 1)
        assertEquals("R2", movedToEmpty.layers[0].frames[1].label)
        assertEquals("", movedToEmpty.layers[2].frames[2].label)
        assertEquals(0, movedToEmpty.layers[2].frames[2].elements.size)

        // 7. Multi-select move & pack contiguously from different rows onto target layer 0
        val selection = setOf(TimelineCellRef(2, 0), TimelineCellRef(1, 2))
        val packedMove = TimelineCellEngine.moveOrCopySelectedCells(
            project = base,
            cells = selection,
            targetLayer = 0,
            startFrame = 1,
            packContiguously = true,
            copyMode = false,
        )
        assertEquals("R0", packedMove.layers[0].frames[1].label)
        assertEquals("L2", packedMove.layers[0].frames[2].label)
        assertEquals("", packedMove.layers[2].frames[0].label)
        assertEquals("", packedMove.layers[1].frames[2].label)
        // Unselected cells remain untouched
        assertEquals("R1", packedMove.layers[2].frames[1].label)
        assertEquals("L0", packedMove.layers[1].frames[0].label)

        // 8. Multi-select copy keeps original source frames intact
        val packedCopy = TimelineCellEngine.moveOrCopySelectedCells(
            project = base,
            cells = selection,
            targetLayer = 0,
            startFrame = 0,
            packContiguously = true,
            copyMode = true,
        )
        assertEquals("R0", packedCopy.layers[0].frames[0].label)
        assertEquals("L2", packedCopy.layers[0].frames[1].label)
        assertEquals("R0", packedCopy.layers[2].frames[0].label)
        assertEquals("L2", packedCopy.layers[1].frames[2].label)

        // 9. Multi-select keep-column mode merges elements if two selected cells share the same column
        val sameColSelection = setOf(TimelineCellRef(2, 1), TimelineCellRef(1, 1))
        val mergedMove = TimelineCellEngine.moveOrCopySelectedCells(
            project = base,
            cells = sameColSelection,
            targetLayer = 0,
            packContiguously = false,
            copyMode = false,
        )
        assertEquals(2, mergedMove.layers[0].frames[1].elements.size)
        assertEquals("", mergedMove.layers[2].frames[1].label)
        assertEquals("", mergedMove.layers[1].frames[1].label)

        // 10. Clear selected cells leaves unrelated frames intact
        val cleared = TimelineCellEngine.clearSelectedCells(base, setOf(TimelineCellRef(2, 3), TimelineCellRef(0, 3)))
        assertEquals("", cleared.layers[2].frames[3].label)
        assertEquals("", cleared.layers[0].frames[3].label)
        assertEquals("L3", cleared.layers[1].frames[3].label)
        assertEquals("R2", cleared.layers[2].frames[2].label)
    }
}
