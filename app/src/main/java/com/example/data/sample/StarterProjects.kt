package com.example.data.sample

import com.example.data.model.BrushStyle
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.NormalizedPoint
import com.example.data.model.OnionSkinConfig
import com.example.data.model.ProjectData
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object StarterProjects {

    fun allStarters(): List<ProjectData> {
        val now = System.currentTimeMillis()
        return listOf(
            createRunCycle(now - 1000),
            createBouncingBall(now - 2000),
            createCuteCatNap(now - 3000),
            createSunsetVibes(now - 4000),
        )
    }

    fun createFromTemplate(templateKey: String, title: String, fps: Int): ProjectData {
        val now = System.currentTimeMillis()
        val base = when (templateKey) {
            "run_cycle" -> createRunCycle(now)
            "bouncing_ball" -> createBouncingBall(now)
            "cute_cat" -> createCuteCatNap(now)
            "sunset_vibes" -> createSunsetVibes(now)
            else -> createBlankProject(title, fps, 1f, 0xFFFFFFFF)
        }
        return base.copy(
            id = java.util.UUID.randomUUID().toString(),
            title = title.ifBlank { base.title },
            fps = fps,
            createdAt = now,
            updatedAt = now,
        )
    }

    fun createFromTemplate(
        template: com.example.data.model.ProjectTemplate,
        title: String,
        fps: Int,
        aspectRatio: Float,
        backgroundColorArgb: Long,
        frameCount: Int = template.defaultFrames,
    ): ProjectData {
        val now = System.currentTimeMillis()
        val fc = frameCount.coerceIn(1, 120)
        val guideColor = 0xFF94A3B8
        val accentGuide = 0xFF00A6FF

        val guideElements: List<StrokeElement> = when (template) {
            com.example.data.model.ProjectTemplate.BLANK -> emptyList()
            com.example.data.model.ProjectTemplate.WALK_CYCLE -> listOf(
                line(0.06f, 0.80f, 0.94f, 0.80f, guideColor, 0.008f), // Ground line
                line(0.50f, 0.14f, 0.50f, 0.84f, 0xFFCBD5E1, 0.005f), // Center plumb line
                line(0.20f, 0.28f, 0.80f, 0.28f, 0xFFCBD5E1, 0.004f), // Head height
                line(0.20f, 0.54f, 0.80f, 0.54f, 0xFFCBD5E1, 0.004f), // Hip height
                text("Contact · Down · Pass · High", 0.16f, 0.88f, accentGuide, 0.036f),
            )
            com.example.data.model.ProjectTemplate.LIP_SYNC -> listOf(
                oval(0.50f, 0.44f, 0.26f, 0.30f, guideColor, false, 0.007f),
                line(0.24f, 0.42f, 0.76f, 0.42f, 0xFFCBD5E1, 0.004f),
                line(0.32f, 0.58f, 0.68f, 0.58f, accentGuide, 0.005f),
                text("A · E · O · M · F · L", 0.22f, 0.86f, accentGuide, 0.042f),
            )
            com.example.data.model.ProjectTemplate.BOUNCE_ARC -> listOf(
                line(0.06f, 0.84f, 0.94f, 0.84f, guideColor, 0.008f),
                oval(0.28f, 0.52f, 0.22f, 0.32f, 0xFFCBD5E1, false, 0.004f),
                oval(0.68f, 0.64f, 0.18f, 0.20f, 0xFFCBD5E1, false, 0.004f),
                text("Squash on Impact", 0.28f, 0.92f, accentGuide, 0.036f),
            )
            com.example.data.model.ProjectTemplate.TITLE_CARD -> listOf(
                rect(0.10f, 0.12f, 0.90f, 0.88f, 0xFFCBD5E1, false, 0.005f),
                rect(0.16f, 0.20f, 0.84f, 0.80f, accentGuide, false, 0.004f),
                text("YOUR TITLE", 0.27f, 0.52f, guideColor, 0.072f),
            )
        }

        val guideLayer = LayerData(
            name = if (template == com.example.data.model.ProjectTemplate.BLANK) "BG" else "Guide",
            isLocked = template != com.example.data.model.ProjectTemplate.BLANK,
            opacity = if (template == com.example.data.model.ProjectTemplate.BLANK) 1f else 0.72f,
            frames = List(fc) { FrameData(elements = guideElements) },
        )
        val drawLayer = LayerData(
            name = "Character",
            frames = List(fc) { FrameData() },
        )

        return ProjectData(
            title = title.ifBlank { template.label },
            fps = fps.coerceIn(1, 60),
            frameCount = fc,
            aspectRatio = aspectRatio,
            backgroundColorArgb = backgroundColorArgb,
            showGrid = template == com.example.data.model.ProjectTemplate.BLANK,
            onionSkin = OnionSkinConfig(enabled = true, prevFrames = 2, nextFrames = 1, opacity = 0.30f),
            layers = listOf(guideLayer, drawLayer),
            createdAt = now,
            updatedAt = now,
        )
    }

    fun createBlankProject(
        title: String,
        fps: Int,
        aspectRatio: Float,
        backgroundColorArgb: Long,
        frameCount: Int = 8,
    ): ProjectData {
        val now = System.currentTimeMillis()
        return ProjectData(
            title = title.ifBlank { "Untitled" },
            fps = fps.coerceIn(1, 60),
            frameCount = frameCount.coerceIn(1, 120),
            aspectRatio = aspectRatio,
            backgroundColorArgb = backgroundColorArgb,
            showGrid = true,
            onionSkin = OnionSkinConfig(enabled = true, prevFrames = 2, nextFrames = 1, opacity = 0.30f),
            layers = listOf(
                LayerData(
                    name = "BG",
                    frames = List(frameCount) { FrameData() },
                ),
                LayerData(
                    name = "Character",
                    frames = List(frameCount) { FrameData() },
                ),
            ),
            createdAt = now,
            updatedAt = now,
        )
    }

    private fun pt(x: Float, y: Float) = NormalizedPoint(x, y)

    private fun line(x1: Float, y1: Float, x2: Float, y2: Float, color: Long, width: Float = 0.022f): StrokeElement {
        return StrokeElement(
            points = listOf(pt(x1, y1), pt(x2, y2)),
            colorArgb = color,
            strokeWidthNorm = width,
            brushStyle = BrushStyle.PEN,
        )
    }

    private fun oval(cx: Float, cy: Float, rx: Float, ry: Float, color: Long, filled: Boolean, width: Float = 0.022f): StrokeElement {
        return StrokeElement(
            points = listOf(pt(cx - rx, cy - ry), pt(cx + rx, cy + ry)),
            colorArgb = color,
            strokeWidthNorm = width,
            shapeKind = ShapeKind.OVAL,
            shapeFilled = filled,
        )
    }

    private fun rect(x1: Float, y1: Float, x2: Float, y2: Float, color: Long, filled: Boolean, width: Float = 0.02f): StrokeElement {
        return StrokeElement(
            points = listOf(pt(x1, y1), pt(x2, y2)),
            colorArgb = color,
            strokeWidthNorm = width,
            shapeKind = ShapeKind.RECT,
            shapeFilled = filled,
        )
    }

    private fun text(label: String, x: Float, y: Float, color: Long, size: Float = 0.08f): StrokeElement {
        return StrokeElement(
            points = listOf(pt(x, y)),
            colorArgb = color,
            textContent = label,
            textSizeNorm = size,
        )
    }

    // 1. Dynamic 12-frame Cartoon Run Cycle
    private fun createRunCycle(timestamp: Long): ProjectData {
        val frameCount = 12
        val ink = 0xFF16161D
        val hoodie = 0xFFEF4444
        val skin = 0xFFFAD3B4
        val shoe = 0xFFFF1F71
        val speedLine = 0xFF94A3B8

        val bgFrames = List(frameCount) { f ->
            val shift = (f * 0.09f) % 0.36f
            FrameData(
                elements = listOf(
                    line(0.05f, 0.80f, 0.95f, 0.80f, 0xFFCBD5E1, 0.014f),
                    line(0.22f - shift * 0.6f, 0.84f, 0.38f - shift * 0.6f, 0.84f, 0xFFE2E8F0, 0.012f),
                    line(0.62f - shift * 0.6f, 0.84f, 0.82f - shift * 0.6f, 0.84f, 0xFFE2E8F0, 0.012f),
                    // Dynamic speed lines drifting left
                    line(0.18f - (f % 4) * 0.02f, 0.36f, 0.28f - (f % 4) * 0.02f, 0.36f, speedLine, 0.008f),
                    line(0.10f - (f % 3) * 0.03f, 0.48f, 0.24f - (f % 3) * 0.03f, 0.48f, speedLine, 0.008f),
                    line(0.16f - (f % 4) * 0.02f, 0.60f, 0.26f - (f % 4) * 0.02f, 0.60f, speedLine, 0.008f),
                )
            )
        }

        val charFrames = List(frameCount) { f ->
            val phase = (f.toFloat() / frameCount) * (2f * PI.toFloat())
            val bounce = -kotlin.math.abs(sin(phase)) * 0.05f
            val hipX = 0.50f
            val hipY = 0.55f + bounce
            val shoulderX = 0.55f
            val shoulderY = 0.39f + bounce
            val headX = 0.57f
            val headY = 0.27f + bounce

            // Leg 1
            val a1 = sin(phase) * 0.95f
            val k1x = hipX + sin(a1) * 0.13f
            val k1y = hipY + cos(a1) * 0.13f
            val f1x = k1x + sin(a1 - 0.55f) * 0.13f
            val f1y = (k1y + cos(a1 - 0.55f) * 0.13f).coerceAtMost(0.79f)

            // Leg 2 (opposite phase)
            val a2 = sin(phase + PI.toFloat()) * 0.95f
            val k2x = hipX + sin(a2) * 0.13f
            val k2y = hipY + cos(a2) * 0.13f
            val f2x = k2x + sin(a2 - 0.55f) * 0.13f
            val f2y = (k2y + cos(a2 - 0.55f) * 0.13f).coerceAtMost(0.79f)

            // Arms
            val ar1 = sin(phase + PI.toFloat()) * 0.85f
            val e1x = shoulderX + sin(ar1) * 0.10f
            val e1y = shoulderY + cos(ar1) * 0.10f
            val h1x = e1x + 0.08f
            val h1y = e1y - 0.04f

            val ar2 = sin(phase) * 0.85f
            val e2x = shoulderX + sin(ar2) * 0.10f
            val e2y = shoulderY + cos(ar2) * 0.10f
            val h2x = e2x + 0.08f
            val h2y = e2y - 0.04f

            FrameData(
                elements = listOf(
                    // Ground contact shadow
                    oval(0.50f, 0.80f, 0.14f - kotlin.math.abs(bounce) * 0.6f, 0.024f, 0xFFE2E8F0, true),
                    // Back arm & leg
                    line(shoulderX, shoulderY, e2x, e2y, 0xFFB91C1C, 0.045f),
                    line(e2x, e2y, h2x, h2y, 0xFFB91C1C, 0.038f),
                    line(hipX, hipY, k2x, k2y, 0xFF334155, 0.046f),
                    line(k2x, k2y, f2x, f2y, 0xFF334155, 0.040f),
                    oval(f2x + 0.02f, f2y, 0.036f, 0.018f, shoe, true),
                    // Torso hoodie
                    line(hipX, hipY, shoulderX, shoulderY, hoodie, 0.11f),
                    // Front leg
                    line(hipX, hipY, k1x, k1y, ink, 0.048f),
                    line(k1x, k1y, f1x, f1y, ink, 0.042f),
                    oval(f1x + 0.02f, f1y, 0.038f, 0.02f, shoe, true),
                    // Head
                    oval(headX, headY, 0.092f, 0.092f, skin, true),
                    oval(headX, headY, 0.092f, 0.092f, ink, false, 0.014f),
                    // Hair tuft
                    StrokeElement(
                        points = listOf(
                            pt(headX - 0.09f, headY - 0.01f),
                            pt(headX - 0.11f, headY - 0.09f),
                            pt(headX - 0.03f, headY - 0.12f),
                            pt(headX + 0.06f, headY - 0.10f),
                            pt(headX + 0.09f, headY - 0.04f),
                        ),
                        colorArgb = 0xFF451A03,
                        strokeWidthNorm = 0.055f,
                    ),
                    // Eye
                    oval(headX + 0.045f, headY - 0.005f, 0.013f, 0.018f, ink, true),
                    // Front arm
                    line(shoulderX, shoulderY, e1x, e1y, hoodie, 0.048f),
                    line(e1x, e1y, h1x, h1y, hoodie, 0.040f),
                    oval(h1x, h1y, 0.024f, 0.024f, skin, true),
                )
            )
        }

        return ProjectData(
            id = "starter_run_cycle",
            title = "Run Cycle",
            fps = 12,
            frameCount = frameCount,
            aspectRatio = 1f,
            backgroundColorArgb = 0xFFFFFFFF,
            showGrid = true,
            onionSkin = OnionSkinConfig(enabled = true, prevFrames = 2, nextFrames = 1, opacity = 0.28f),
            layers = listOf(
                LayerData(id = "rc_bg", name = "Speed FX", frames = bgFrames),
                LayerData(id = "rc_char", name = "Runner", frames = charFrames),
            ),
            createdAt = timestamp,
            updatedAt = timestamp,
        )
    }

    // 2. Classic Squash & Stretch Bouncing Ball
    private fun createBouncingBall(timestamp: Long): ProjectData {
        val frameCount = 12
        val ballHeights = listOf(0.22f, 0.25f, 0.33f, 0.46f, 0.62f, 0.76f, 0.78f, 0.62f, 0.46f, 0.33f, 0.25f, 0.22f)
        val squashX = listOf(0.11f, 0.105f, 0.095f, 0.088f, 0.082f, 0.11f, 0.155f, 0.095f, 0.085f, 0.095f, 0.105f, 0.11f)
        val squashY = listOf(0.11f, 0.115f, 0.125f, 0.135f, 0.145f, 0.105f, 0.068f, 0.128f, 0.135f, 0.125f, 0.115f, 0.11f)

        val bgFrames = List(frameCount) {
            FrameData(
                elements = listOf(
                    line(0.08f, 0.85f, 0.92f, 0.85f, 0xFFCBD5E1, 0.016f),
                    oval(0.50f, 0.50f, 0.012f, 0.012f, 0xFFE2E8F0, true),
                    oval(0.50f, 0.36f, 0.012f, 0.012f, 0xFFE2E8F0, true),
                    oval(0.50f, 0.64f, 0.012f, 0.012f, 0xFFE2E8F0, true),
                )
            )
        }

        val ballFrames = List(frameCount) { f ->
            val cy = ballHeights[f]
            val rx = squashX[f]
            val ry = squashY[f]
            val shadowScale = (cy / 0.78f).coerceIn(0.35f, 1.25f)
            FrameData(
                elements = listOf(
                    oval(0.50f, 0.85f, 0.12f * shadowScale, 0.024f, 0xFFD6DCE8, true),
                    oval(0.50f, cy, rx, ry, 0xFFFF1F71, true),
                    oval(0.50f, cy, rx, ry, 0xFF880E4F, false, 0.016f),
                    // Specular shine
                    oval(0.50f - rx * 0.32f, cy - ry * 0.35f, rx * 0.25f, ry * 0.2f, 0xFFFFB3CE, true),
                )
            )
        }

        return ProjectData(
            id = "starter_bounce_ball",
            title = "Bouncing Ball",
            fps = 12,
            frameCount = frameCount,
            aspectRatio = 1f,
            backgroundColorArgb = 0xFFFFFBF2,
            showGrid = true,
            onionSkin = OnionSkinConfig(enabled = true, prevFrames = 2, nextFrames = 1, opacity = 0.32f),
            layers = listOf(
                LayerData(id = "bb_bg", name = "Guides", frames = bgFrames),
                LayerData(id = "bb_ball", name = "Ball", frames = ballFrames),
            ),
            createdAt = timestamp,
            updatedAt = timestamp,
        )
    }

    // 3. Cozy Cute Cat Nap
    private fun createCuteCatNap(timestamp: Long): ProjectData {
        val frameCount = 10
        val ginger = 0xFFF4A261
        val cream = 0xFFFFF1E6
        val ink = 0xFF2B2D42

        val bgFrames = List(frameCount) { f ->
            val drift = (f.toFloat() / frameCount) * 0.22f
            FrameData(
                elements = listOf(
                    // Fluffy pillow
                    oval(0.50f, 0.72f, 0.38f, 0.15f, 0xFFE2E8F0, true),
                    oval(0.50f, 0.72f, 0.38f, 0.15f, 0xFF94A3B8, false, 0.014f),
                    // Floating Zzz rising
                    text("Z", 0.68f + drift * 0.25f, 0.34f - drift * 0.7f, 0xFFCBD5E1, 0.075f),
                    text("z", 0.77f + drift * 0.15f, 0.44f - drift * 0.55f, 0xFFE2E8F0, 0.055f),
                    text("z", 0.60f, 0.24f - drift * 0.3f, 0xFF94A3B8, 0.045f),
                )
            )
        }

        val catFrames = List(frameCount) { f ->
            val breath = sin((f.toFloat() / frameCount) * 2f * PI.toFloat()) * 0.022f
            FrameData(
                elements = listOf(
                    // Curled body
                    oval(0.51f, 0.62f - breath * 0.4f, 0.28f, 0.17f + breath, ginger, true),
                    oval(0.51f, 0.62f - breath * 0.4f, 0.28f, 0.17f + breath, ink, false, 0.016f),
                    // Cream tummy spot
                    oval(0.57f, 0.66f, 0.14f, 0.09f + breath * 0.6f, cream, true),
                    // Stripes on back
                    line(0.54f, 0.47f - breath, 0.55f, 0.55f, 0xFFD97706, 0.026f),
                    line(0.62f, 0.48f - breath, 0.63f, 0.56f, 0xFFD97706, 0.026f),
                    // Head
                    oval(0.36f, 0.54f, 0.15f, 0.135f, cream, true),
                    oval(0.36f, 0.54f, 0.15f, 0.135f, ink, false, 0.016f),
                    // Ears
                    StrokeElement(
                        points = listOf(pt(0.24f, 0.46f), pt(0.26f, 0.36f), pt(0.33f, 0.42f)),
                        colorArgb = ginger,
                        strokeWidthNorm = 0.02f,
                        shapeKind = ShapeKind.TRIANGLE,
                        shapeFilled = true,
                    ),
                    StrokeElement(
                        points = listOf(pt(0.38f, 0.42f), pt(0.45f, 0.35f), pt(0.48f, 0.46f)),
                        colorArgb = ginger,
                        strokeWidthNorm = 0.02f,
                        shapeKind = ShapeKind.TRIANGLE,
                        shapeFilled = true,
                    ),
                    // Sleeping closed eyes
                    line(0.28f, 0.54f, 0.33f, 0.56f, ink, 0.013f),
                    line(0.39f, 0.56f, 0.44f, 0.54f, ink, 0.013f),
                    // Cute pink nose
                    oval(0.36f, 0.59f, 0.016f, 0.011f, 0xFFFF7AA8, true),
                    // Cheek blush
                    oval(0.27f, 0.59f, 0.022f, 0.013f, 0xFFFFB3CE, true),
                    oval(0.45f, 0.59f, 0.022f, 0.013f, 0xFFFFB3CE, true),
                )
            )
        }

        return ProjectData(
            id = "starter_cute_cat",
            title = "Cute Cat Nap",
            fps = 8,
            frameCount = frameCount,
            aspectRatio = 1f,
            backgroundColorArgb = 0xFFFFFFFF,
            showGrid = false,
            onionSkin = OnionSkinConfig(enabled = true, prevFrames = 1, nextFrames = 1, opacity = 0.25f),
            layers = listOf(
                LayerData(
                    id = "cat_bg",
                    name = "Pillow & Zzz",
                    frames = bgFrames,
                    backgroundGradientTopArgb = 0xFF23253B,
                    backgroundGradientBottomArgb = 0xFF3E3B5B,
                ),
                LayerData(id = "cat_main", name = "Cat", frames = catFrames),
            ),
            createdAt = timestamp,
            updatedAt = timestamp,
        )
    }

    // 4. Sunset Vibes (Shimmering lake + flying birds)
    private fun createSunsetVibes(timestamp: Long): ProjectData {
        val frameCount = 12
        val skyFrames = List(frameCount) { f ->
            val bob = sin((f.toFloat() / frameCount) * 2f * PI.toFloat()) * 0.015f
            FrameData(
                elements = listOf(
                    // Glowing sun
                    oval(0.50f, 0.44f + bob, 0.19f, 0.19f, 0xFFFFB703, true),
                    oval(0.50f, 0.44f + bob, 0.14f, 0.14f, 0xFFFFE599, true),
                    // Distant purple mountains
                    StrokeElement(
                        points = listOf(pt(-0.08f, 0.28f), pt(0.52f, 0.62f)),
                        colorArgb = 0xFF5A189A,
                        shapeKind = ShapeKind.TRIANGLE,
                        shapeFilled = true,
                    ),
                    StrokeElement(
                        points = listOf(pt(0.42f, 0.34f), pt(1.08f, 0.62f)),
                        colorArgb = 0xFF3C096C,
                        shapeKind = ShapeKind.TRIANGLE,
                        shapeFilled = true,
                    ),
                    // Lake surface
                    rect(0f, 0.58f, 1f, 1f, 0xFF240046, true),
                )
            )
        }

        val fxFrames = List(frameCount) { f ->
            val phase = (f.toFloat() / frameCount) * 2f * PI.toFloat()
            val wing = sin(phase * 2f) * 0.025f
            val birdX = 0.20f + (f.toFloat() / frameCount) * 0.55f
            val ripShift = sin(phase) * 0.03f
            FrameData(
                elements = listOf(
                    // Shimmering lake sun reflections
                    line(0.36f + ripShift, 0.64f, 0.64f + ripShift, 0.64f, 0xFFFFB703, 0.018f),
                    line(0.32f - ripShift, 0.70f, 0.68f - ripShift, 0.70f, 0xFFFB8500, 0.016f),
                    line(0.38f + ripShift, 0.77f, 0.62f + ripShift, 0.77f, 0xFFFF1F71, 0.014f),
                    line(0.42f - ripShift, 0.84f, 0.58f - ripShift, 0.84f, 0xFFFF7AA8, 0.012f),
                    line(0.45f + ripShift, 0.90f, 0.55f + ripShift, 0.90f, 0xFFFFD166, 0.010f),
                    // Flying bird silhouette 1
                    line(birdX - 0.04f, 0.26f + wing, birdX, 0.24f, 0xFF1A0033, 0.011f),
                    line(birdX, 0.24f, birdX + 0.04f, 0.26f + wing, 0xFF1A0033, 0.011f),
                    // Bird 2
                    line(birdX - 0.14f, 0.31f - wing, birdX - 0.11f, 0.295f, 0xFF1A0033, 0.009f),
                    line(birdX - 0.11f, 0.295f, birdX - 0.08f, 0.31f - wing, 0xFF1A0033, 0.009f),
                )
            )
        }

        return ProjectData(
            id = "starter_sunset_vibes",
            title = "Sunset Vibes",
            fps = 12,
            frameCount = frameCount,
            aspectRatio = 1f,
            backgroundColorArgb = 0xFFFF6D00,
            showGrid = false,
            onionSkin = OnionSkinConfig(enabled = false, prevFrames = 1, nextFrames = 1, opacity = 0.25f),
            layers = listOf(
                LayerData(
                    id = "sun_bg",
                    name = "Sky & Lake",
                    frames = skyFrames,
                    backgroundGradientTopArgb = 0xFF7209B7,
                    backgroundGradientBottomArgb = 0xFFFF5E7E,
                ),
                LayerData(id = "sun_fx", name = "Ripples & Birds", frames = fxFrames),
            ),
            createdAt = timestamp,
            updatedAt = timestamp,
        )
    }
}
