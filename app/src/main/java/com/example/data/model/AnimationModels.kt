package com.example.data.model

import java.util.UUID

enum class DrawingTool(val label: String) {
    DRAW("Draw"),
    SELECT("Select"),
    SHAPES("Shapes"),
    TEXT("Text"),
    FILL("Fill"),
    EYEDROPPER("Pick"),
    ERASER("Eraser"),
    LAYERS("Layers"),
    ONION("Onion"),
    CAMERA("Camera"),
    GUIDES("Guides"),
    AUDIO("Audio"),
    MEDIA("Media"),
}

enum class BrushStyle(val label: String) {
    PEN("Pen"),
    INK("Ink"),
    MARKER("Marker"),
    PENCIL("Pencil"),
    AIRBRUSH("Airbrush"),
    CRAYON("Crayon"),
    GLOW("Glow"),
    SMUDGE("Smudge"),
}

enum class GuideMode(val label: String) {
    OFF("Off"),
    RULER("Ruler"),
    ELLIPSE("Ellipse"),
    PERSPECTIVE_1PT("1-Pt Persp"),
    PERSPECTIVE_2PT("2-Pt Persp"),
}

enum class GradientStyle(val label: String) {
    NONE("Solid"),
    LINEAR("Linear"),
    RADIAL("Radial"),
}

enum class FrameTag(val label: String, val shortLabel: String, val colorArgb: Long) {
    NONE("None", "", 0x00000000),
    KEY("Key", "K", 0xFFFF1F71),
    BREAKDOWN("Breakdown", "B", 0xFF00A6FF),
    INBETWEEN("In-Between", "I", 0xFF06D6A0),
}

enum class ShapeKind(val label: String) {
    OVAL("Circle"),
    RECT("Square"),
    LINE("Line"),
    TRIANGLE("Triangle"),
    STAR("Star"),
    ARROW("Arrow"),
}

enum class SymmetryMode(val label: String) {
    OFF("Off"),
    HORIZONTAL("Mirror |"),
    VERTICAL("Mirror —"),
    QUAD("Quad +"),
}

enum class LayerBlendMode(val label: String) {
    NORMAL("Normal"),
    MULTIPLY("Multiply"),
    SCREEN("Screen"),
    OVERLAY("Overlay"),
    DARKEN("Darken"),
    ADD("Add"),
}

enum class TweenEasing(val label: String) {
    LINEAR("Linear"),
    EASE_IN_OUT("Smooth"),
    BOUNCE("Bounce"),
}

enum class FillMode(val label: String) {
    BUCKET("Bucket"),
    LAYER("Whole Layer"),
}

enum class SelectMode(val label: String) {
    STROKE("Stroke"),
    LASSO("Lasso"),
    LAYER("Layer"),
}

enum class SpriteSheetLayout(val label: String) {
    GRID("Grid Sheet"),
    STRIP("Horizontal Strip"),
}

enum class CanvasPreset(
    val label: String,
    val aspectRatio: Float, // width / height
    val defaultWidth: Int,
    val defaultHeight: Int,
) {
    SQUARE("1:1 Square", 1f, 720, 720),
    LANDSCAPE("16:9 HD", 16f / 9f, 1280, 720),
    PORTRAIT("9:16 Reel", 9f / 16f, 720, 1280),
    CLASSIC("4:3 Cartoon", 4f / 3f, 960, 720),
}

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    GIF("Animated GIF", "gif", "image/gif"),
    MP4("MP4 Video", "mp4", "video/mp4"),
    SPRITE_SHEET("Sprite Sheet", "png", "image/png"),
    TIMELAPSE("Timelapse MP4", "mp4", "video/mp4"),
}

enum class ExportResolution(val label: String, val shortEdge: Int) {
    SD_480("480p", 480),
    HD_720("720p", 720),
    FHD_1080("1080p", 1080),
}

enum class ProjectTemplate(val label: String, val subtitle: String, val defaultFps: Int, val defaultFrames: Int) {
    BLANK("Blank", "Fresh canvas", 12, 8),
    WALK_CYCLE("Walk Cycle", "Stride & ground guides", 12, 12),
    LIP_SYNC("Lip-Sync", "Mouth & phoneme chart", 12, 12),
    BOUNCE_ARC("Bounce Arc", "Squash & stretch path", 12, 12),
    TITLE_CARD("Title Card", "Safe frame & intro", 24, 24),
}

enum class ExportSocialPreset(
    val label: String,
    val format: ExportFormat?,
    val resolution: ExportResolution?,
    val aspectOverride: Float?,
    val fpsOverride: Int?,
) {
    CUSTOM("Custom", null, null, null, null),
    TIKTOK_REEL("TikTok / Reels", ExportFormat.MP4, ExportResolution.FHD_1080, 9f / 16f, 24),
    YOUTUBE_HD("YouTube 16:9", ExportFormat.MP4, ExportResolution.FHD_1080, 16f / 9f, null),
    DISCORD_GIF("Discord GIF", ExportFormat.GIF, ExportResolution.SD_480, null, null),
}

data class NormalizedPoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 1f,
)

data class StrokeElement(
    val id: String = UUID.randomUUID().toString(),
    val points: List<NormalizedPoint> = emptyList(),
    val colorArgb: Long = 0xFF16161D,
    val strokeWidthNorm: Float = 0.012f,
    val opacity: Float = 1f,
    val brushStyle: BrushStyle = BrushStyle.PEN,
    val isEraser: Boolean = false,
    val shapeKind: ShapeKind? = null,
    val shapeFilled: Boolean = false,
    val textContent: String? = null,
    val textSizeNorm: Float = 0.08f,
    val fillColorArgb: Long? = null,
    val fillBitmapPath: String? = null,
    val gradientStyle: GradientStyle = GradientStyle.NONE,
    val gradientEndColorArgb: Long? = null,
    val tapered: Boolean = false,
    val alphaClipped: Boolean = false,
)

data class LayerTransform(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
)

data class CameraKeyframe(
    val frameIndex: Int,
    val centerX: Float = 0.5f, // 0..1 normalized focal point
    val centerY: Float = 0.5f,
    val zoom: Float = 1f,      // 1.0..3.0
    val rotationDeg: Float = 0f, // -45..45
)

data class GuideConfig(
    val mode: GuideMode = GuideMode.OFF,
    val snapEnabled: Boolean = true,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val angleDeg: Float = 0f,
    val radiusX: Float = 0.28f,
    val radiusY: Float = 0.16f,
    val horizonY: Float = 0.45f,
    val vp1X: Float = 0.5f,
    val vp2X: Float = 0.88f,
)

data class SceneMarker(
    val frameIndex: Int,
    val name: String,
    val colorArgb: Long = 0xFFFFD166,
)

data class FrameData(
    val id: String = UUID.randomUUID().toString(),
    val elements: List<StrokeElement> = emptyList(),
    val transform: LayerTransform = LayerTransform(),
    val backgroundImagePath: String? = null,
    val holdCount: Int = 1,
    val tag: FrameTag = FrameTag.NONE,
    val label: String = "",
)

enum class VisemeShape(val label: String, val code: String) {
    REST("Rest", "—"),
    M("M / B / P", "M"),
    A("A / Ah", "A"),
    E("E / Ee", "E"),
    O("O / Oo", "O"),
    F("F / V", "F"),
}

enum class MotionPathPreset(val label: String) {
    ARC_JUMP("Arc Jump"),
    S_WAVE("S-Wave"),
    LINEAR_SLIDE("Linear Slide"),
    ORBIT("Orbit Loop"),
}

data class LayerEffectConfig(
    val brightness: Float = 0f,       // -100..100
    val contrast: Float = 1f,         // 0.2..2.2
    val saturation: Float = 1f,       // 0.0..2.2
    val hueShiftDeg: Float = 0f,      // -180..180
    val glowRadius: Float = 0f,       // 0..24 px normalized at 720p
    val glowColorArgb: Long = 0xFFFF1F71,
    val shadowOffsetX: Float = 0f,    // -0.08..0.08 normalized
    val shadowOffsetY: Float = 0f,    // -0.08..0.08 normalized
    val shadowBlur: Float = 0f,       // 0..24 px normalized at 720p
    val shadowColorArgb: Long = 0x99000000,
) {
    val hasShadow: Boolean
        get() = shadowBlur > 0.2f || shadowOffsetX != 0f || shadowOffsetY != 0f

    val isDefault: Boolean
        get() = brightness == 0f && contrast == 1f && saturation == 1f && hueShiftDeg == 0f &&
            glowRadius == 0f && !hasShadow
}

data class LayerData(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val isVisible: Boolean = true,
    val isLocked: Boolean = false,
    val opacity: Float = 1f,
    val blendMode: LayerBlendMode = LayerBlendMode.NORMAL,
    val alphaLock: Boolean = false,
    val clipToLayerBelow: Boolean = false,
    val frames: List<FrameData> = emptyList(),
    val staticImagePath: String? = null,
    val isBackgroundFill: Boolean = false,
    val backgroundGradientTopArgb: Long? = null,
    val backgroundGradientBottomArgb: Long? = null,
    val effects: LayerEffectConfig = LayerEffectConfig(),
)

data class OnionSkinConfig(
    val enabled: Boolean = true,
    val prevFrames: Int = 2,
    val nextFrames: Int = 1,
    val opacity: Float = 0.32f,
    val opacityFalloff: Float = 0.35f,
    val prevColorArgb: Long = 0xFF00A6FF,
    val nextColorArgb: Long = 0xFF00C96E,
    val drawOnTop: Boolean = false,
)

data class AudioTrackData(
    val filePath: String,
    val displayName: String,
    val durationMs: Long,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val waveformPeaks: List<Float> = emptyList(),
)

data class SfxClip(
    val id: String = UUID.randomUUID().toString(),
    val filePath: String,
    val displayName: String,
    val frameIndex: Int,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
)

data class SymbolItem(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val elements: List<StrokeElement>,
    val createdAt: Long = System.currentTimeMillis(),
)

data class ProjectData(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val fps: Int = 12,
    val frameCount: Int = 8,
    val aspectRatio: Float = 1f,
    val backgroundColorArgb: Long = 0xFFFFFFFF,
    val showGrid: Boolean = true,
    val layers: List<LayerData> = emptyList(),
    val onionSkin: OnionSkinConfig = OnionSkinConfig(),
    val symmetryMode: SymmetryMode = SymmetryMode.OFF,
    val audioTrack: AudioTrackData? = null,
    val sfxClips: List<SfxClip> = emptyList(),
    val cameraKeyframes: List<CameraKeyframe> = emptyList(),
    val loopInFrame: Int? = null,
    val loopOutFrame: Int? = null,
    val sceneMarkers: List<SceneMarker> = emptyList(),
    val referenceImagePath: String? = null,
    val guideConfig: GuideConfig = GuideConfig(),
    val updatedAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
) {
    val effectiveLoopStart: Int
        get() = (loopInFrame ?: 0).coerceIn(0, (frameCount - 1).coerceAtLeast(0))

    val effectiveLoopEnd: Int
        get() {
            val end = (loopOutFrame ?: (frameCount - 1)).coerceIn(0, (frameCount - 1).coerceAtLeast(0))
            return end.coerceAtLeast(effectiveLoopStart)
        }

    val hasLoopRange: Boolean
        get() = loopInFrame != null || loopOutFrame != null

    /**
     * Smoothly evaluates virtual CineCam state at any frame index using surrounding keyframes.
     */
    fun evaluateCamera(frameIndex: Int): CameraKeyframe {
        if (cameraKeyframes.isEmpty()) return CameraKeyframe(frameIndex = frameIndex)
        val sorted = cameraKeyframes.sortedBy { it.frameIndex }
        if (frameIndex <= sorted.first().frameIndex) return sorted.first().copy(frameIndex = frameIndex)
        if (frameIndex >= sorted.last().frameIndex) return sorted.last().copy(frameIndex = frameIndex)

        var prev = sorted.first()
        var next = sorted.last()
        for (i in 0 until sorted.size - 1) {
            if (frameIndex in sorted[i].frameIndex..sorted[i + 1].frameIndex) {
                prev = sorted[i]
                next = sorted[i + 1]
                break
            }
        }
        val span = (next.frameIndex - prev.frameIndex).coerceAtLeast(1)
        val rawT = (frameIndex - prev.frameIndex).toFloat() / span.toFloat()
        // Smoothstep easing for cinematic camera drift
        val t = rawT * rawT * (3f - 2f * rawT)
        return CameraKeyframe(
            frameIndex = frameIndex,
            centerX = prev.centerX + (next.centerX - prev.centerX) * t,
            centerY = prev.centerY + (next.centerY - prev.centerY) * t,
            zoom = prev.zoom + (next.zoom - prev.zoom) * t,
            rotationDeg = prev.rotationDeg + (next.rotationDeg - prev.rotationDeg) * t,
        )
    }

    val hasAnimatedCamera: Boolean
        get() = cameraKeyframes.any { it.zoom != 1f || it.centerX != 0.5f || it.centerY != 0.5f || it.rotationDeg != 0f }

    fun effectiveHoldForFrame(frameIndex: Int): Int {
        if (layers.isEmpty()) return 1
        var maxHold = 1
        for (l in layers) {
            val h = l.frames.getOrNull(frameIndex)?.holdCount ?: 1
            if (h > maxHold) maxHold = h
        }
        return maxHold.coerceIn(1, 8)
    }

    val totalExpandedFrames: Int
        get() {
            var total = 0
            for (i in 0 until frameCount) total += effectiveHoldForFrame(i)
            return total.coerceAtLeast(1)
        }

    fun startExpandedIndexOf(frameIndex: Int): Int {
        var total = 0
        for (i in 0 until frameIndex.coerceIn(0, frameCount)) total += effectiveHoldForFrame(i)
        return total
    }

    val durationSeconds: Float
        get() = if (fps > 0) totalExpandedFrames.toFloat() / fps.toFloat() else 0f

    fun formattedDuration(): String {
        val totalSecs = durationSeconds
        val mins = (totalSecs / 60).toInt()
        val secs = (totalSecs % 60).toInt()
        val tenths = ((totalSecs - totalSecs.toInt()) * 10).toInt()
        return if (mins > 0) "%02d:%02d".format(mins, secs) else "00:%02d.%d".format(secs, tenths)
    }

    fun formattedShortDuration(): String {
        val totalSecs = durationSeconds
        val mins = (totalSecs / 60).toInt()
        val secs = kotlin.math.ceil(totalSecs.toDouble()).toInt().coerceAtLeast(1)
        return "%02d:%02d".format(mins, secs % 60)
    }
}

data class ExportedMovie(
    val id: String = UUID.randomUUID().toString(),
    val projectId: String,
    val title: String,
    val format: ExportFormat,
    val filePath: String,
    val thumbnailPath: String?,
    val width: Int,
    val height: Int,
    val fps: Int,
    val frameCount: Int,
    val fileSizeBytes: Long,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun formattedSize(): String {
        return when {
            fileSizeBytes < 1024 -> "$fileSizeBytes B"
            fileSizeBytes < 1024 * 1024 -> "${"%.1f".format(fileSizeBytes / 1024f)} KB"
            else -> "${"%.2f".format(fileSizeBytes / (1024f * 1024f))} MB"
        }
    }

    fun formattedDuration(): String {
        val secs = if (fps > 0) frameCount.toFloat() / fps else 0f
        return "00:%02d".format(kotlin.math.ceil(secs.toDouble()).toInt().coerceAtLeast(1))
    }
}

data class ProjectSummary(
    val id: String,
    val title: String,
    val fps: Int,
    val frameCount: Int,
    val aspectRatio: Float,
    val backgroundColorArgb: Long,
    val thumbnailPath: String?,
    val updatedAt: Long,
    val createdAt: Long,
) {
    val durationSeconds: Float
        get() = if (fps > 0) frameCount.toFloat() / fps.toFloat() else 0f

    fun formattedDurationBadge(): String {
        val secs = durationSeconds
        val mins = (secs / 60).toInt()
        val s = kotlin.math.round(secs.toDouble()).toInt().coerceAtLeast(1)
        return "%02d:%02d · %d fps".format(mins, s % 60, fps)
    }
}
