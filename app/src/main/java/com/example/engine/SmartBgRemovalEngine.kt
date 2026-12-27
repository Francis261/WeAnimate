package com.example.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.model.NormalizedPoint
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.PriorityQueue
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class SmartBgMode(val label: String) {
    SMART_AI("Smart AI"),
    MULTI_SUBJECT("Subjects"),
    KEEP_CUT_BRUSH("Keep/Cut"),
    EDGE_TAP("Edge Tap"),
    COLOR_KEY("Color Key"),
}

enum class SmartBgPreviewBackdrop(val label: String) {
    CHECKER("Checker"),
    DARK("Dark"),
    LIGHT("Light"),
    CHROMA("Green"),
}

data class DetectedSubject(
    val id: Int,
    val label: String,
    val boundsNorm: NormRect,
    val areaFraction: Float,
    val mask: FloatArray,
    val maskW: Int,
    val maskH: Int,
    val selected: Boolean = true,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DetectedSubject) return false
        return id == other.id &&
            label == other.label &&
            boundsNorm == other.boundsNorm &&
            areaFraction == other.areaFraction &&
            maskW == other.maskW &&
            maskH == other.maskH &&
            selected == other.selected &&
            mask.contentEquals(other.mask)
    }

    override fun hashCode(): Int {
        var r = id
        r = 31 * r + label.hashCode()
        r = 31 * r + boundsNorm.hashCode()
        r = 31 * r + maskW
        r = 31 * r + maskH
        r = 31 * r + selected.hashCode()
        r = 31 * r + mask.contentHashCode()
        return r
    }
}

data class RefineStroke(
    val points: List<NormalizedPoint>,
    val radiusNorm: Float,
    val isKeep: Boolean,
)

data class SmartBgResult(
    val bitmap: Bitmap,
    val modeLabel: String,
    val usedMlKit: Boolean,
    val foregroundCoverage: Float,
    val detectedSubjects: List<DetectedSubject> = emptyList(),
)

/**
 * Multi-stage intelligent background removal engine built for cluttered, multi-object,
 * depth-layered photos:
 *  1. Optional on-device ML Kit Subject Segmentation returning per-object confidence masks.
 *  2. Pure-Kotlin fallback & refinement engine using perceptual CIE Lab color distance,
 *     Sobel edge-energy barriers, geodesic border flood (Dijkstra), connected-component
 *     cleanup, interactive Keep/Cut scribble propagation, joint-bilateral alpha feathering,
 *     interior hole filling, and border spill/halo color decontamination.
 */
object SmartBgRemovalEngine {

    private const val ANALYSIS_MAX_DIM = 180
    private const val MLKIT_TIMEOUT_MS = 12_000L

    /**
     * Tries ML Kit Subject Segmentation (multi-subject + foreground confidence mask).
     * Returns null safely if Play Services / model is unavailable, offline, or times out.
     */
    suspend fun tryMlKitSubjectSegmentation(src: Bitmap): List<DetectedSubject>? {
        return withTimeoutOrNull(MLKIT_TIMEOUT_MS) {
            runCatching {
                val inputImage = InputImage.fromBitmap(src, 0)
                val subjectOpts = SubjectSegmenterOptions.SubjectResultOptions.Builder()
                    .enableConfidenceMask()
                    .build()
                val options = SubjectSegmenterOptions.Builder()
                    .enableForegroundConfidenceMask()
                    .enableMultipleSubjects(subjectOpts)
                    .build()
                val client = SubjectSegmentation.getClient(options)
                val result = suspendCancellableCoroutine { cont ->
                    client.process(inputImage)
                        .addOnSuccessListener { res -> if (cont.isActive) cont.resume(res) }
                        .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                    cont.invokeOnCancellation { runCatching { client.close() } }
                }
                runCatching { client.close() }
                val res = result ?: return@runCatching null

                val totalW = src.width.coerceAtLeast(1)
                val totalH = src.height.coerceAtLeast(1)
                val subjects = ArrayList<DetectedSubject>()

                res.subjects.forEachIndexed { idx, subj ->
                    val buf = subj.confidenceMask ?: return@forEachIndexed
                    val sw = subj.width.coerceAtLeast(1)
                    val sh = subj.height.coerceAtLeast(1)
                    val startX = subj.startX.coerceIn(0, totalW - 1)
                    val startY = subj.startY.coerceIn(0, totalH - 1)
                    buf.rewind()
                    val fullW = min(totalW, ANALYSIS_MAX_DIM)
                    val fullH = max(1, ((totalH.toFloat() / totalW.toFloat()) * fullW).roundToInt()).coerceAtMost(ANALYSIS_MAX_DIM)
                    val mask = FloatArray(fullW * fullH)
                    var active = 0
                    val scaleX = totalW.toFloat() / fullW.toFloat()
                    val scaleY = totalH.toFloat() / fullH.toFloat()

                    val subjArr = FloatArray(sw * sh)
                    buf.get(subjArr, 0, min(buf.remaining(), subjArr.size))

                    var minNx = 1f
                    var minNy = 1f
                    var maxNx = 0f
                    var maxNy = 0f

                    for (my in 0 until fullH) {
                        val origY = (my * scaleY).toInt()
                        val sy = origY - startY
                        if (sy !in 0 until sh) continue
                        for (mx in 0 until fullW) {
                            val origX = (mx * scaleX).toInt()
                            val sx = origX - startX
                            if (sx !in 0 until sw) continue
                            val conf = subjArr[sy * sw + sx].coerceIn(0f, 1f)
                            mask[my * fullW + mx] = conf
                            if (conf >= 0.45f) {
                                active++
                                val nx = mx.toFloat() / fullW.toFloat()
                                val ny = my.toFloat() / fullH.toFloat()
                                if (nx < minNx) minNx = nx
                                if (nx > maxNx) maxNx = nx
                                if (ny < minNy) minNy = ny
                                if (ny > maxNy) maxNy = ny
                            }
                        }
                    }

                    val area = active.toFloat() / (fullW * fullH).toFloat()
                    if (area >= 0.008f) {
                        val bounds = NormRect(minNx, minNy, maxNx.coerceAtLeast(minNx + 0.04f), maxNy.coerceAtLeast(minNy + 0.04f)).clamped(0.04f)
                        subjects += DetectedSubject(
                            id = idx + 1,
                            label = "Obj ${subjects.size + 1}",
                            boundsNorm = bounds,
                            areaFraction = area,
                            mask = mask,
                            maskW = fullW,
                            maskH = fullH,
                            selected = true,
                        )
                    }
                }

                if (subjects.isNotEmpty()) {
                    subjects.sortedByDescending { it.areaFraction }
                        .mapIndexed { i, s -> s.copy(id = i + 1, label = "Obj ${i + 1}") }
                } else {
                    val fgBuf = res.foregroundConfidenceMask ?: return@runCatching null
                    fgBuf.rewind()
                    val fullW = min(totalW, ANALYSIS_MAX_DIM)
                    val fullH = max(1, ((totalH.toFloat() / totalW.toFloat()) * fullW).roundToInt()).coerceAtMost(ANALYSIS_MAX_DIM)
                    val raw = FloatArray(totalW * totalH)
                    if (fgBuf.remaining() >= raw.size) {
                        fgBuf.get(raw, 0, raw.size)
                        val down = downsampleMask(raw, totalW, totalH, fullW, fullH)
                        val cov = down.count { it >= 0.45f }.toFloat() / down.size.toFloat()
                        if (cov in 0.01f..0.985f) {
                            extractSubjectsFromMask(down, fullW, fullH)
                        } else null
                    } else null
                }
            }.getOrNull()
        }
    }

    /**
     * Full intelligent auto-cutout: tries ML Kit Subject Segmentation first, then falls back
     * seamlessly to the local perceptual CIE Lab + Sobel edge-barrier + geodesic solver.
     */
    suspend fun smartAutoRemoveBackground(
        src: Bitmap,
        sensitivity: Float = 0.36f,
        edgeSmooth: Float = 0.35f,
        feather: Float = 0.25f,
        fillHoles: Boolean = true,
        decontaminate: Boolean = true,
        tryMlKit: Boolean = true,
    ): SmartBgResult {
        if (tryMlKit) {
            val mlSubjects = tryMlKitSubjectSegmentation(src)
            if (!mlSubjects.isNullOrEmpty()) {
                val combined = combineSubjectMasks(mlSubjects)
                val out = applyMaskToBitmap(
                    src = src,
                    mask = combined.mask,
                    maskW = combined.width,
                    maskH = combined.height,
                    edgeSmooth = edgeSmooth,
                    feather = feather,
                    fillHoles = fillHoles,
                    decontaminate = decontaminate,
                )
                return SmartBgResult(
                    bitmap = out,
                    modeLabel = "AI Multi-Subject · ${mlSubjects.size} found",
                    usedMlKit = true,
                    foregroundCoverage = combined.coverage,
                    detectedSubjects = mlSubjects,
                )
            }
        }
        return runLocalSmartAuto(
            src = src,
            sensitivity = sensitivity,
            edgeSmooth = edgeSmooth,
            feather = feather,
            fillHoles = fillHoles,
            decontaminate = decontaminate,
        )
    }

    /**
     * Deterministic offline intelligent segmentation using perceptual CIE Lab clusters,
     * Sobel edge barriers, geodesic border distance, and connected-component cleanup.
     */
    fun runLocalSmartAuto(
        src: Bitmap,
        sensitivity: Float = 0.36f,
        edgeSmooth: Float = 0.35f,
        feather: Float = 0.25f,
        fillHoles: Boolean = true,
        decontaminate: Boolean = true,
    ): SmartBgResult {
        val (aw, ah) = computeAnalysisSize(src.width, src.height)
        val small = if (src.width == aw && src.height == ah) src else Bitmap.createScaledBitmap(src, aw, ah, true)
        val pixels = IntArray(aw * ah)
        small.getPixels(pixels, 0, aw, 0, 0, aw, ah)
        if (small !== src) small.recycle()

        val lab = buildLabBuffer(pixels)
        val edges = computeSobelEdgeMap(lab, aw, ah)
        val bgClusters = buildBorderBackgroundClusters(lab, aw, ah, maxClusters = 6)

        // Sensitivity maps cleanly: higher sensitivity removes more background aggressively
        val sens = sensitivity.coerceIn(0.08f, 0.85f)
        val maxBgCost = 14f + (1f - sens) * 62f // geodesic cost threshold in Lab ΔE + edge energy units
        val edgeBarrierWeight = 28f + edgeSmooth.coerceIn(0f, 1f) * 85f

        val bgDist = runGeodesicBorderFlood(
            lab = lab,
            edges = edges,
            w = aw,
            h = ah,
            bgClusters = bgClusters,
            edgeBarrierWeight = edgeBarrierWeight,
        )

        val mask = FloatArray(aw * ah)
        // Soft foreground probability combining geodesic separation + direct perceptual Lab contrast
        for (i in mask.indices) {
            val a = Color.alpha(pixels[i])
            if (a < 10) {
                mask[i] = 0f
                continue
            }
            val dCluster = minLabDistance(lab, i, bgClusters)
            val geo = bgDist[i]
            val x = i % aw
            val y = i / aw
            val cx = (x.toFloat() / aw - 0.5f) * 2f
            val cy = (y.toFloat() / ah - 0.5f) * 2f
            val radialCenter = (1f - sqrt(cx * cx + cy * cy).coerceIn(0f, 1.4f) / 1.4f)

            // Interior pixels walled off by Sobel edges get strong protection
            val geoScore = ((geo - maxBgCost * 0.55f) / (maxBgCost * 0.65f)).coerceIn(0f, 1f)
            val contrastScore = ((dCluster - (10f + (1f - sens) * 32f)) / 22f).coerceIn(0f, 1f)
            val priorBoost = radialCenter * 0.14f
            val combined = (geoScore * 0.68f + contrastScore * 0.32f + priorBoost).coerceIn(0f, 1f)
            mask[i] = if (combined < 0.25f) 0f else if (combined > 0.78f) 1f else (combined - 0.25f) / 0.53f
        }

        // Remove tiny stray specks & keep real prominent objects
        val cleaned = removeSmallIslands(mask, aw, ah, minAreaFraction = 0.008f)
        val subjects = extractSubjectsFromMask(cleaned, aw, ah)
        val finalMask = if (subjects.isNotEmpty()) {
            combineSubjectMasks(subjects).mask
        } else cleaned

        val out = applyMaskToBitmap(
            src = src,
            mask = finalMask,
            maskW = aw,
            maskH = ah,
            edgeSmooth = edgeSmooth,
            feather = feather,
            fillHoles = fillHoles,
            decontaminate = decontaminate,
        )
        val cov = finalMask.count { it >= 0.45f }.toFloat() / finalMask.size.toFloat()
        return SmartBgResult(
            bitmap = out,
            modeLabel = if (subjects.size > 1) "Edge-Aware Auto · ${subjects.size} objects" else "Edge-Aware Auto",
            usedMlKit = false,
            foregroundCoverage = cov,
            detectedSubjects = subjects,
        )
    }

    /**
     * Detects multiple selectable objects/regions from the current image using ML Kit first,
     * falling back to local edge-aware clustering when offline or unavailable.
     */
    suspend fun detectSelectableSubjects(
        src: Bitmap,
        sensitivity: Float = 0.36f,
        tryMlKit: Boolean = true,
    ): List<DetectedSubject> {
        if (tryMlKit) {
            val ml = tryMlKitSubjectSegmentation(src)
            if (!ml.isNullOrEmpty()) return ml
        }
        return runLocalSmartAuto(src, sensitivity = sensitivity, fillHoles = true, decontaminate = false).detectedSubjects
    }

    /**
     * Composites only the [selected] subjects into a clean cutout bitmap.
     */
    fun applySelectedSubjects(
        src: Bitmap,
        subjects: List<DetectedSubject>,
        edgeSmooth: Float = 0.35f,
        feather: Float = 0.25f,
        fillHoles: Boolean = true,
        decontaminate: Boolean = true,
    ): Bitmap {
        val active = subjects.filter { it.selected }
        if (active.isEmpty()) {
            return Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        }
        val combined = combineSubjectMasks(active)
        return applyMaskToBitmap(
            src = src,
            mask = combined.mask,
            maskW = combined.width,
            maskH = combined.height,
            edgeSmooth = edgeSmooth,
            feather = feather,
            fillHoles = fillHoles,
            decontaminate = decontaminate,
        )
    }

    /**
     * Interactive Keep/Cut scribble refinement: ideal for cluttered z-indexed photos where
     * objects overlap or touch. Green Keep strokes train foreground Lab clusters and red
     * Cut strokes train background Lab clusters; geodesic edge-barrier propagation spreads
     * decisions cleanly without crossing real Sobel object outlines.
     */
    fun applyRefineStrokes(
        originalSrc: Bitmap,
        currentCutout: Bitmap,
        strokes: List<RefineStroke>,
        edgeSmooth: Float = 0.35f,
        feather: Float = 0.22f,
        fillHoles: Boolean = false,
        decontaminate: Boolean = true,
    ): Bitmap {
        if (strokes.isEmpty()) return currentCutout
        val (aw, ah) = computeAnalysisSize(originalSrc.width, originalSrc.height)
        val origSmall = if (originalSrc.width == aw && originalSrc.height == ah) originalSrc else Bitmap.createScaledBitmap(originalSrc, aw, ah, true)
        val curSmall = if (currentCutout.width == aw && currentCutout.height == ah) currentCutout else Bitmap.createScaledBitmap(currentCutout, aw, ah, true)
        val origPixels = IntArray(aw * ah)
        val curPixels = IntArray(aw * ah)
        origSmall.getPixels(origPixels, 0, aw, 0, 0, aw, ah)
        curSmall.getPixels(curPixels, 0, aw, 0, 0, aw, ah)
        if (origSmall !== originalSrc) origSmall.recycle()
        if (curSmall !== currentCutout) curSmall.recycle()

        val lab = buildLabBuffer(origPixels)
        val edges = computeSobelEdgeMap(lab, aw, ah)

        val baseMask = FloatArray(aw * ah) { i -> Color.alpha(curPixels[i]) / 255f }
        // 0 = unknown, 1 = definite keep, -1 = definite cut
        val seeds = ByteArray(aw * ah)
        val fgSamples = ArrayList<FloatArray>()
        val bgSamples = ArrayList<FloatArray>()

        for (stroke in strokes) {
            val rPx = max(1, (stroke.radiusNorm * min(aw, ah)).roundToInt())
            val rSq = rPx * rPx
            for (pt in stroke.points) {
                val cx = (pt.x.coerceIn(0f, 1f) * (aw - 1)).roundToInt()
                val cy = (pt.y.coerceIn(0f, 1f) * (ah - 1)).roundToInt()
                val minX = (cx - rPx).coerceAtLeast(0)
                val maxX = (cx + rPx).coerceAtMost(aw - 1)
                val minY = (cy - rPx).coerceAtLeast(0)
                val maxY = (cy + rPx).coerceAtMost(ah - 1)
                for (y in minY..maxY) {
                    val dy = y - cy
                    for (x in minX..maxX) {
                        val dx = x - cx
                        if (dx * dx + dy * dy <= rSq) {
                            val idx = y * aw + x
                            seeds[idx] = if (stroke.isKeep) 1 else -1
                            if ((x + y) % 2 == 0) {
                                val sample = floatArrayOf(lab[idx * 3], lab[idx * 3 + 1], lab[idx * 3 + 2])
                                if (stroke.isKeep) fgSamples.add(sample) else bgSamples.add(sample)
                            }
                        }
                    }
                }
            }
        }

        // Seed extra weak samples from already kept/removed regions if one brush type wasn't painted
        if (fgSamples.isEmpty()) {
            for (i in baseMask.indices step 7) {
                if (baseMask[i] > 0.85f && seeds[i] == 0.toByte()) {
                    fgSamples.add(floatArrayOf(lab[i * 3], lab[i * 3 + 1], lab[i * 3 + 2]))
                }
            }
        }
        if (bgSamples.isEmpty()) {
            for (i in baseMask.indices step 7) {
                if (baseMask[i] < 0.1f && seeds[i] == 0.toByte()) {
                    bgSamples.add(floatArrayOf(lab[i * 3], lab[i * 3 + 1], lab[i * 3 + 2]))
                }
            }
        }

        val fgClusters = quantizeLabClusters(fgSamples, maxClusters = 8)
        val bgClusters = quantizeLabClusters(bgSamples, maxClusters = 8)

        val edgeBarrier = 36f + edgeSmooth.coerceIn(0f, 1f) * 90f
        val fgDist = if (fgClusters.isNotEmpty() && strokes.any { it.isKeep }) {
            runGeodesicFromSeedMask(lab, edges, aw, ah, seeds, targetSeed = 1, edgeBarrierWeight = edgeBarrier)
        } else null
        val bgDist = if (bgClusters.isNotEmpty() && strokes.any { !it.isKeep }) {
            runGeodesicFromSeedMask(lab, edges, aw, ah, seeds, targetSeed = -1, edgeBarrierWeight = edgeBarrier)
        } else null

        val refined = baseMask.copyOf()
        val influenceDist = 42f + (1f - edgeSmooth.coerceIn(0f, 1f)) * 45f

        for (i in refined.indices) {
            when (seeds[i]) {
                1.toByte() -> refined[i] = 1f
                (-1).toByte() -> refined[i] = 0f
                else -> {
                    val dFgCol = if (fgClusters.isNotEmpty()) minLabDistance(lab, i, fgClusters) else 999f
                    val dBgCol = if (bgClusters.isNotEmpty()) minLabDistance(lab, i, bgClusters) else 999f
                    val gFg = fgDist?.get(i) ?: Float.MAX_VALUE
                    val gBg = bgDist?.get(i) ?: Float.MAX_VALUE

                    val nearKeep = gFg < influenceDist
                    val nearCut = gBg < influenceDist

                    if (nearKeep && !nearCut) {
                        val colorBias = ((dBgCol - dFgCol) / 18f).coerceIn(-1f, 1f)
                        val w = (1f - (gFg / influenceDist)).coerceIn(0f, 1f)
                        val target = if (colorBias > -0.25f) 1f else baseMask[i]
                        refined[i] = lerp(baseMask[i], target, (w * 1.15f).coerceIn(0f, 1f))
                    } else if (nearCut && !nearKeep) {
                        val colorBias = ((dFgCol - dBgCol) / 18f).coerceIn(-1f, 1f)
                        val w = (1f - (gBg / influenceDist)).coerceIn(0f, 1f)
                        val target = if (colorBias > -0.25f) 0f else baseMask[i]
                        refined[i] = lerp(baseMask[i], target, (w * 1.15f).coerceIn(0f, 1f))
                    } else if (nearKeep && nearCut) {
                        val fgEnergy = gFg * 0.65f + dFgCol * 0.8f
                        val bgEnergy = gBg * 0.65f + dBgCol * 0.8f
                        val margin = (bgEnergy - fgEnergy) / 14f
                        refined[i] = (0.5f + margin * 0.5f).coerceIn(0f, 1f)
                    }
                }
            }
        }

        return applyMaskToBitmap(
            src = originalSrc,
            mask = refined,
            maskW = aw,
            maskH = ah,
            edgeSmooth = edgeSmooth,
            feather = feather,
            fillHoles = fillHoles,
            decontaminate = decontaminate,
        )
    }

    /**
     * Edge-aware perceptual CIE Lab region removal from a single tap. Stops cleanly at
     * strong Sobel boundaries so overlapping z-indexed objects remain intact.
     */
    fun edgeAwareTapRemove(
        src: Bitmap,
        seedXNorm: Float,
        seedYNorm: Float,
        toleranceFraction: Float = 0.24f,
        edgeSmooth: Float = 0.4f,
        feather: Float = 0.22f,
        decontaminate: Boolean = true,
    ): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        val sx = (seedXNorm.coerceIn(0f, 1f) * (w - 1)).roundToInt()
        val sy = (seedYNorm.coerceIn(0f, 1f) * (h - 1)).roundToInt()

        val (aw, ah) = computeAnalysisSize(w, h)
        val small = if (w == aw && h == ah) src else Bitmap.createScaledBitmap(src, aw, ah, true)
        val sPixels = IntArray(aw * ah)
        small.getPixels(sPixels, 0, aw, 0, 0, aw, ah)
        if (small !== src) small.recycle()

        val lab = buildLabBuffer(sPixels)
        val edges = computeSobelEdgeMap(lab, aw, ah)

        val asx = (seedXNorm.coerceIn(0f, 1f) * (aw - 1)).roundToInt()
        val asy = (seedYNorm.coerceIn(0f, 1f) * (ah - 1)).roundToInt()
        val seedIdx = asy * aw + asx
        val seedLab = floatArrayOf(lab[seedIdx * 3], lab[seedIdx * 3 + 1], lab[seedIdx * 3 + 2])

        val tolDeltaE = 10f + toleranceFraction.coerceIn(0.04f, 0.85f) * 62f
        val barrierStrength = 0.28f + (1f - edgeSmooth.coerceIn(0f, 1f)) * 0.35f

        val visited = BooleanArray(aw * ah)
        val removeMask = FloatArray(aw * ah)
        val queue = IntArray(aw * ah)
        var head = 0
        var tail = 0
        visited[seedIdx] = true
        queue[tail++] = seedIdx
        removeMask[seedIdx] = 1f

        val dxArr = intArrayOf(-1, 1, 0, 0)
        val dyArr = intArrayOf(0, 0, -1, 1)
        while (head < tail) {
            val idx = queue[head++]
            val x = idx % aw
            val y = idx / aw
            for (d in 0 until 4) {
                val nx = x + dxArr[d]
                val ny = y + dyArr[d]
                if (nx !in 0 until aw || ny !in 0 until ah) continue
                val nIdx = ny * aw + nx
                if (visited[nIdx]) continue
                if (Color.alpha(sPixels[nIdx]) < 8) {
                    visited[nIdx] = true
                    removeMask[nIdx] = 1f
                    queue[tail++] = nIdx
                    continue
                }
                val dSeed = labDistance(lab, nIdx, seedLab)
                val dLocal = labDistanceBetween(lab, idx, nIdx)
                val edge = edges[nIdx]
                val hardStop = edge > barrierStrength && dLocal > 7f
                if (!hardStop && dSeed <= tolDeltaE && dLocal <= max(14f, tolDeltaE * 0.65f)) {
                    visited[nIdx] = true
                    removeMask[nIdx] = if (dSeed <= tolDeltaE * 0.78f) 1f else {
                        ((tolDeltaE - dSeed) / (tolDeltaE * 0.22f)).coerceIn(0.25f, 1f)
                    }
                    queue[tail++] = nIdx
                }
            }
        }

        // Preserve any previously transparent pixels while removing the newly flooded region
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val upMask = upsampleMaskBilinear(removeMask, aw, ah, w, h)
        val softSpan = (feather.coerceIn(0f, 0.7f) * 0.45f).coerceAtLeast(0.02f)
        for (i in pixels.indices) {
            val p = pixels[i]
            val curA = Color.alpha(p)
            if (curA == 0) continue
            val rm = upMask[i]
            if (rm <= 0.01f) continue
            val keep = (1f - ((rm - (1f - softSpan) * 0.35f) / softSpan).coerceIn(0f, 1f))
            val newA = (curA * keep).roundToInt().coerceIn(0, curA)
            pixels[i] = (newA shl 24) or (p and 0x00FFFFFF)
        }
        if (decontaminate) {
            decontaminateEdgePixels(pixels, w, h, src.getPixel(sx, sy))
        }
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Applies a normalized foreground alpha mask onto [src] with optional hole fill,
     * edge-aware smoothing, feathering, and halo/spill color decontamination.
     */
    fun applyMaskToBitmap(
        src: Bitmap,
        mask: FloatArray,
        maskW: Int,
        maskH: Int,
        edgeSmooth: Float = 0.35f,
        feather: Float = 0.25f,
        fillHoles: Boolean = true,
        decontaminate: Boolean = true,
    ): Bitmap {
        var working = mask.copyOf()
        if (fillHoles) {
            working = fillInteriorMaskHoles(working, maskW, maskH, maxHoleFraction = 0.045f)
        }
        if (edgeSmooth > 0.05f) {
            val passes = (edgeSmooth * 2.5f).roundToInt().coerceIn(1, 3)
            working = boxSmoothMask(working, maskW, maskH, passes)
        }

        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val up = upsampleMaskBilinear(working, maskW, maskH, w, h)

        val featherWidth = (0.04f + feather.coerceIn(0f, 0.75f) * 0.38f)
        val low = (0.5f - featherWidth).coerceIn(0.02f, 0.48f)
        val high = (0.5f + featherWidth).coerceIn(0.52f, 0.98f)

        // Compute average border color for spill decontamination
        var br = 0L; var bg = 0L; var bb = 0L; var bc = 0L
        for (i in pixels.indices) {
            if (up[i] < 0.08f && Color.alpha(pixels[i]) > 180) {
                br += Color.red(pixels[i])
                bg += Color.green(pixels[i])
                bb += Color.blue(pixels[i])
                bc++
            }
        }
        val bgAvgColor = if (bc > 0L) {
            Color.rgb((br / bc).toInt(), (bg / bc).toInt(), (bb / bc).toInt())
        } else pixels[0]

        for (i in pixels.indices) {
            val p = pixels[i]
            val srcA = Color.alpha(p)
            if (srcA == 0) continue
            val m = up[i]
            val alphaF = when {
                m <= low -> 0f
                m >= high -> 1f
                else -> {
                    val t = (m - low) / (high - low)
                    // Smoothstep curve for crisp anti-aliased cutout edges
                    t * t * (3f - 2f * t)
                }
            }
            val newA = (srcA * alphaF).roundToInt().coerceIn(0, 255)
            pixels[i] = (newA shl 24) or (p and 0x00FFFFFF)
        }

        if (decontaminate) {
            decontaminateEdgePixels(pixels, w, h, bgAvgColor)
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    /** Removes color halo bleed from semi-transparent border pixels using nearest solid foreground color. */
    private fun decontaminateEdgePixels(pixels: IntArray, w: Int, h: Int, bgColor: Int) {
        val bR = Color.red(bgColor)
        val bG = Color.green(bgColor)
        val bB = Color.blue(bgColor)
        val copy = pixels.copyOf()
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val p = copy[idx]
                val a = Color.alpha(p)
                if (a !in 12..238) continue
                // Find strongest opaque foreground neighbor
                var bestR = -1; var bestG = -1; var bestB = -1; var bestA = 0
                for (dy in -1..1) {
                    val nRow = (y + dy) * w
                    for (dx in -1..1) {
                        val np = copy[nRow + x + dx]
                        val na = Color.alpha(np)
                        if (na > bestA) {
                            bestA = na
                            bestR = Color.red(np)
                            bestG = Color.green(np)
                            bestB = Color.blue(np)
                        }
                    }
                }
                if (bestA >= 240 && bestR >= 0) {
                    // Gently pull pixel away from background color toward core subject hue
                    val pr = Color.red(p)
                    val pg = Color.green(p)
                    val pb = Color.blue(p)
                    val distToBg = abs(pr - bR) + abs(pg - bG) + abs(pb - bB)
                    val spillFactor = (1f - (distToBg / 240f)).coerceIn(0f, 0.72f) * (1f - a / 255f)
                    val nr = lerp(pr.toFloat(), bestR.toFloat(), spillFactor).roundToInt().coerceIn(0, 255)
                    val ng = lerp(pg.toFloat(), bestG.toFloat(), spillFactor).roundToInt().coerceIn(0, 255)
                    val nb = lerp(pb.toFloat(), bestB.toFloat(), spillFactor).roundToInt().coerceIn(0, 255)
                    pixels[idx] = (a shl 24) or (nr shl 16) or (ng shl 8) or nb
                }
            }
        }
    }

    private fun extractSubjectsFromMask(mask: FloatArray, w: Int, h: Int): List<DetectedSubject> {
        val labels = IntArray(w * h)
        var nextLabel = 1
        val queue = IntArray(w * h)
        val subjects = ArrayList<DetectedSubject>()
        val minPixels = max(12, (w * h * 0.012f).roundToInt())

        for (i in mask.indices) {
            if (labels[i] != 0 || mask[i] < 0.42f) continue
            var head = 0
            var tail = 0
            val comp = ArrayList<Int>()
            queue[tail++] = i
            labels[i] = nextLabel
            var minX = w; var minY = h; var maxX = 0; var maxY = 0
            while (head < tail) {
                val idx = queue[head++]
                comp.add(idx)
                val x = idx % w
                val y = idx / w
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                if (x > 0 && labels[idx - 1] == 0 && mask[idx - 1] >= 0.36f) {
                    labels[idx - 1] = nextLabel; queue[tail++] = idx - 1
                }
                if (x + 1 < w && labels[idx + 1] == 0 && mask[idx + 1] >= 0.36f) {
                    labels[idx + 1] = nextLabel; queue[tail++] = idx + 1
                }
                if (y > 0 && labels[idx - w] == 0 && mask[idx - w] >= 0.36f) {
                    labels[idx - w] = nextLabel; queue[tail++] = idx - w
                }
                if (y + 1 < h && labels[idx + w] == 0 && mask[idx + w] >= 0.36f) {
                    labels[idx + w] = nextLabel; queue[tail++] = idx + w
                }
            }
            if (comp.size >= minPixels) {
                val objMask = FloatArray(w * h)
                for (pIdx in comp) objMask[pIdx] = mask[pIdx]
                val bounds = NormRect(
                    left = minX.toFloat() / w,
                    top = minY.toFloat() / h,
                    right = (maxX + 1).toFloat() / w,
                    bottom = (maxY + 1).toFloat() / h,
                ).clamped(0.04f)
                subjects.add(
                    DetectedSubject(
                        id = nextLabel,
                        label = "Obj ${subjects.size + 1}",
                        boundsNorm = bounds,
                        areaFraction = comp.size.toFloat() / (w * h).toFloat(),
                        mask = objMask,
                        maskW = w,
                        maskH = h,
                        selected = true,
                    )
                )
            }
            nextLabel++
        }
        return subjects.sortedByDescending { it.areaFraction }
            .take(8)
            .mapIndexed { idx, s -> s.copy(id = idx + 1, label = "Obj ${idx + 1}") }
    }

    private data class CombinedMask(val mask: FloatArray, val width: Int, val height: Int, val coverage: Float)

    private fun combineSubjectMasks(subjects: List<DetectedSubject>): CombinedMask {
        val w = subjects.first().maskW
        val h = subjects.first().maskH
        val out = FloatArray(w * h)
        for (s in subjects) {
            if (s.maskW == w && s.maskH == h) {
                for (i in out.indices) {
                    if (s.mask[i] > out[i]) out[i] = s.mask[i]
                }
            } else {
                val resampled = upsampleMaskBilinear(s.mask, s.maskW, s.maskH, w, h)
                for (i in out.indices) {
                    if (resampled[i] > out[i]) out[i] = resampled[i]
                }
            }
        }
        val cov = out.count { it >= 0.45f }.toFloat() / out.size.toFloat()
        return CombinedMask(out, w, h, cov)
    }

    private fun removeSmallIslands(mask: FloatArray, w: Int, h: Int, minAreaFraction: Float): FloatArray {
        val out = mask.copyOf()
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        val minCount = max(8, (w * h * minAreaFraction).roundToInt())
        for (i in out.indices) {
            if (visited[i] || out[i] < 0.42f) continue
            var head = 0
            var tail = 0
            val comp = ArrayList<Int>()
            queue[tail++] = i
            visited[i] = true
            while (head < tail) {
                val idx = queue[head++]
                comp.add(idx)
                val x = idx % w
                val y = idx / w
                if (x > 0 && !visited[idx - 1] && out[idx - 1] >= 0.35f) { visited[idx - 1] = true; queue[tail++] = idx - 1 }
                if (x + 1 < w && !visited[idx + 1] && out[idx + 1] >= 0.35f) { visited[idx + 1] = true; queue[tail++] = idx + 1 }
                if (y > 0 && !visited[idx - w] && out[idx - w] >= 0.35f) { visited[idx - w] = true; queue[tail++] = idx - w }
                if (y + 1 < h && !visited[idx + w] && out[idx + w] >= 0.35f) { visited[idx + w] = true; queue[tail++] = idx + w }
            }
            if (comp.size < minCount) {
                for (pIdx in comp) out[pIdx] = 0f
            }
        }
        return out
    }

    private fun fillInteriorMaskHoles(mask: FloatArray, w: Int, h: Int, maxHoleFraction: Float): FloatArray {
        val out = mask.copyOf()
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        val maxHole = (w * h * maxHoleFraction).roundToInt()

        for (i in out.indices) {
            if (visited[i] || out[i] >= 0.4f) continue
            var head = 0
            var tail = 0
            var touchesBorder = false
            val comp = ArrayList<Int>()
            visited[i] = true
            queue[tail++] = i
            while (head < tail) {
                val idx = queue[head++]
                comp.add(idx)
                val x = idx % w
                val y = idx / w
                if (x == 0 || y == 0 || x == w - 1 || y == h - 1) touchesBorder = true
                if (x > 0 && !visited[idx - 1] && out[idx - 1] < 0.4f) { visited[idx - 1] = true; queue[tail++] = idx - 1 }
                if (x + 1 < w && !visited[idx + 1] && out[idx + 1] < 0.4f) { visited[idx + 1] = true; queue[tail++] = idx + 1 }
                if (y > 0 && !visited[idx - w] && out[idx - w] < 0.4f) { visited[idx - w] = true; queue[tail++] = idx - w }
                if (y + 1 < h && !visited[idx + w] && out[idx + w] < 0.4f) { visited[idx + w] = true; queue[tail++] = idx + w }
            }
            if (!touchesBorder && comp.size <= maxHole) {
                for (pIdx in comp) out[pIdx] = 1f
            }
        }
        return out
    }

    private fun boxSmoothMask(mask: FloatArray, w: Int, h: Int, passes: Int): FloatArray {
        var src = mask.copyOf()
        var dst = FloatArray(w * h)
        repeat(passes) {
            for (y in 0 until h) {
                for (x in 0 until w) {
                    var sum = 0f
                    var cnt = 0
                    for (dy in -1..1) {
                        val ny = (y + dy).coerceIn(0, h - 1)
                        val row = ny * w
                        for (dx in -1..1) {
                            val nx = (x + dx).coerceIn(0, w - 1)
                            sum += src[row + nx]
                            cnt++
                        }
                    }
                    dst[y * w + x] = sum / cnt
                }
            }
            val tmp = src
            src = dst
            dst = tmp
        }
        return src
    }

    private fun runGeodesicBorderFlood(
        lab: FloatArray,
        edges: FloatArray,
        w: Int,
        h: Int,
        bgClusters: List<FloatArray>,
        edgeBarrierWeight: Float,
    ): FloatArray {
        val dist = FloatArray(w * h) { Float.MAX_VALUE }
        val pq = PriorityQueue<Long>(compareBy { java.lang.Float.intBitsToFloat((it ushr 32).toInt()) })
        fun push(idx: Int, d: Float) {
            if (d < dist[idx]) {
                dist[idx] = d
                pq.add((java.lang.Float.floatToRawIntBits(d).toLong() shl 32) or (idx.toLong() and 0xFFFFFFFFL))
            }
        }

        for (x in 0 until w) {
            val top = x
            val bot = (h - 1) * w + x
            push(top, minLabDistance(lab, top, bgClusters) * 0.4f)
            push(bot, minLabDistance(lab, bot, bgClusters) * 0.4f)
        }
        for (y in 1 until h - 1) {
            val left = y * w
            val right = y * w + (w - 1)
            push(left, minLabDistance(lab, left, bgClusters) * 0.4f)
            push(right, minLabDistance(lab, right, bgClusters) * 0.4f)
        }

        val dxArr = intArrayOf(-1, 1, 0, 0)
        val dyArr = intArrayOf(0, 0, -1, 1)
        while (pq.isNotEmpty()) {
            val packed = pq.poll() ?: break
            val curD = java.lang.Float.intBitsToFloat((packed ushr 32).toInt())
            val idx = packed.toInt()
            if (curD > dist[idx]) continue
            val x = idx % w
            val y = idx / w
            for (d in 0 until 4) {
                val nx = x + dxArr[d]
                val ny = y + dyArr[d]
                if (nx !in 0 until w || ny !in 0 until h) continue
                val nIdx = ny * w + nx
                val stepLab = labDistanceBetween(lab, idx, nIdx)
                val edgeCost = edges[nIdx] * edgeBarrierWeight
                val nextD = curD + stepLab * 0.65f + edgeCost + 0.12f
                if (nextD < dist[nIdx]) {
                    push(nIdx, nextD)
                }
            }
        }
        return dist
    }

    private fun runGeodesicFromSeedMask(
        lab: FloatArray,
        edges: FloatArray,
        w: Int,
        h: Int,
        seeds: ByteArray,
        targetSeed: Byte,
        edgeBarrierWeight: Float,
    ): FloatArray {
        val dist = FloatArray(w * h) { Float.MAX_VALUE }
        val pq = PriorityQueue<Long>(compareBy { java.lang.Float.intBitsToFloat((it ushr 32).toInt()) })
        fun push(idx: Int, d: Float) {
            if (d < dist[idx]) {
                dist[idx] = d
                pq.add((java.lang.Float.floatToRawIntBits(d).toLong() shl 32) or (idx.toLong() and 0xFFFFFFFFL))
            }
        }
        for (i in seeds.indices) {
            if (seeds[i] == targetSeed) push(i, 0f)
        }
        val dxArr = intArrayOf(-1, 1, 0, 0)
        val dyArr = intArrayOf(0, 0, -1, 1)
        while (pq.isNotEmpty()) {
            val packed = pq.poll() ?: break
            val curD = java.lang.Float.intBitsToFloat((packed ushr 32).toInt())
            val idx = packed.toInt()
            if (curD > dist[idx] || curD > 140f) continue
            val x = idx % w
            val y = idx / w
            for (d in 0 until 4) {
                val nx = x + dxArr[d]
                val ny = y + dyArr[d]
                if (nx !in 0 until w || ny !in 0 until h) continue
                val nIdx = ny * w + nx
                if (seeds[nIdx] != 0.toByte() && seeds[nIdx] != targetSeed) continue
                val step = labDistanceBetween(lab, idx, nIdx) * 0.6f + edges[nIdx] * edgeBarrierWeight + 0.15f
                val nd = curD + step
                if (nd < dist[nIdx]) push(nIdx, nd)
            }
        }
        return dist
    }

    private fun buildBorderBackgroundClusters(lab: FloatArray, w: Int, h: Int, maxClusters: Int): List<FloatArray> {
        val samples = ArrayList<FloatArray>()
        val stepX = max(1, w / 28)
        val stepY = max(1, h / 28)
        for (x in 0 until w step stepX) {
            val t = x; val b = (h - 1) * w + x
            samples.add(floatArrayOf(lab[t * 3], lab[t * 3 + 1], lab[t * 3 + 2]))
            samples.add(floatArrayOf(lab[b * 3], lab[b * 3 + 1], lab[b * 3 + 2]))
        }
        for (y in 0 until h step stepY) {
            val l = y * w; val r = y * w + (w - 1)
            samples.add(floatArrayOf(lab[l * 3], lab[l * 3 + 1], lab[l * 3 + 2]))
            samples.add(floatArrayOf(lab[r * 3], lab[r * 3 + 1], lab[r * 3 + 2]))
        }
        return quantizeLabClusters(samples, maxClusters)
    }

    private fun quantizeLabClusters(samples: List<FloatArray>, maxClusters: Int): List<FloatArray> {
        if (samples.isEmpty()) return emptyList()
        val clusters = ArrayList<FloatArray>(maxClusters)
        for (s in samples) {
            if (clusters.none { deltaE(it, s) < 13f }) {
                clusters.add(s)
                if (clusters.size >= maxClusters) break
            }
        }
        if (clusters.isEmpty()) clusters.add(samples.first())
        return clusters
    }

    private fun buildLabBuffer(pixels: IntArray): FloatArray {
        val out = FloatArray(pixels.size * 3)
        val tmp = FloatArray(3)
        for (i in pixels.indices) {
            rgbToLab(pixels[i], tmp)
            out[i * 3] = tmp[0]
            out[i * 3 + 1] = tmp[1]
            out[i * 3 + 2] = tmp[2]
        }
        return out
    }

    private fun computeSobelEdgeMap(lab: FloatArray, w: Int, h: Int): FloatArray {
        val out = FloatArray(w * h)
        var maxMag = 1f
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                var sum = 0f
                for (c in 0 until 3) {
                    val tl = lab[((y - 1) * w + (x - 1)) * 3 + c]
                    val tc = lab[((y - 1) * w + x) * 3 + c]
                    val tr = lab[((y - 1) * w + (x + 1)) * 3 + c]
                    val ml = lab[(y * w + (x - 1)) * 3 + c]
                    val mr = lab[(y * w + (x + 1)) * 3 + c]
                    val bl = lab[((y + 1) * w + (x - 1)) * 3 + c]
                    val bc = lab[((y + 1) * w + x) * 3 + c]
                    val br = lab[((y + 1) * w + (x + 1)) * 3 + c]
                    val gx = -tl + tr - 2f * ml + 2f * mr - bl + br
                    val gy = -tl - 2f * tc - tr + bl + 2f * bc + br
                    sum += hypot(gx, gy)
                }
                val mag = sum / 3f
                out[y * w + x] = mag
                if (mag > maxMag) maxMag = mag
            }
        }
        val inv = 1f / max(maxMag * 0.65f, 18f)
        for (i in out.indices) {
            out[i] = (out[i] * inv).coerceIn(0f, 1f)
        }
        return out
    }

    private fun computeAnalysisSize(w: Int, h: Int): Pair<Int, Int> {
        val largest = max(w, h).coerceAtLeast(1)
        if (largest <= ANALYSIS_MAX_DIM) return w.coerceAtLeast(1) to h.coerceAtLeast(1)
        val scale = ANALYSIS_MAX_DIM.toFloat() / largest.toFloat()
        return max(16, (w * scale).roundToInt()) to max(16, (h * scale).roundToInt())
    }

    private fun downsampleMask(src: FloatArray, sw: Int, sh: Int, dw: Int, dh: Int): FloatArray {
        val out = FloatArray(dw * dh)
        val sxScale = sw.toFloat() / dw.toFloat()
        val syScale = sh.toFloat() / dh.toFloat()
        for (y in 0 until dh) {
            val sy = (y * syScale).toInt().coerceIn(0, sh - 1)
            for (x in 0 until dw) {
                val sx = (x * sxScale).toInt().coerceIn(0, sw - 1)
                out[y * dw + x] = src[sy * sw + sx]
            }
        }
        return out
    }

    private fun upsampleMaskBilinear(src: FloatArray, sw: Int, sh: Int, dw: Int, dh: Int): FloatArray {
        if (sw == dw && sh == dh) return src
        val out = FloatArray(dw * dh)
        val xRatio = if (dw > 1) (sw - 1).toFloat() / (dw - 1).toFloat() else 0f
        val yRatio = if (dh > 1) (sh - 1).toFloat() / (dh - 1).toFloat() else 0f
        for (y in 0 until dh) {
            val fy = y * yRatio
            val y0 = fy.toInt().coerceIn(0, sh - 1)
            val y1 = (y0 + 1).coerceAtMost(sh - 1)
            val ty = fy - y0
            val r0 = y0 * sw
            val r1 = y1 * sw
            for (x in 0 until dw) {
                val fx = x * xRatio
                val x0 = fx.toInt().coerceIn(0, sw - 1)
                val x1 = (x0 + 1).coerceAtMost(sw - 1)
                val tx = fx - x0
                val top = lerp(src[r0 + x0], src[r0 + x1], tx)
                val bot = lerp(src[r1 + x0], src[r1 + x1], tx)
                out[y * dw + x] = lerp(top, bot, ty)
            }
        }
        return out
    }

    private fun labDistanceBetween(lab: FloatArray, i: Int, j: Int): Float {
        val dl = lab[i * 3] - lab[j * 3]
        val da = lab[i * 3 + 1] - lab[j * 3 + 1]
        val db = lab[i * 3 + 2] - lab[j * 3 + 2]
        return sqrt(dl * dl + da * da + db * db)
    }

    private fun labDistance(lab: FloatArray, i: Int, target: FloatArray): Float {
        val dl = lab[i * 3] - target[0]
        val da = lab[i * 3 + 1] - target[1]
        val db = lab[i * 3 + 2] - target[2]
        return sqrt(dl * dl + da * da + db * db)
    }

    private fun minLabDistance(lab: FloatArray, i: Int, clusters: List<FloatArray>): Float {
        var best = Float.MAX_VALUE
        for (c in clusters) {
            val d = labDistance(lab, i, c)
            if (d < best) best = d
        }
        return best
    }

    fun deltaE(a: FloatArray, b: FloatArray): Float {
        val dl = a[0] - b[0]
        val da = a[1] - b[1]
        val db = a[2] - b[2]
        return sqrt(dl * dl + da * da + db * db)
    }

    /** Perceptual sRGB -> CIE L*a*b* conversion (D65 reference white). */
    fun rgbToLab(argb: Int, out: FloatArray) {
        fun lin(v: Int): Double {
            val c = v / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val r = lin(Color.red(argb))
        val g = lin(Color.green(argb))
        val b = lin(Color.blue(argb))
        val x = (0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / 0.95047
        val y = (0.2126729 * r + 0.7151522 * g + 0.0721750 * b) / 1.00000
        val z = (0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / 1.08883
        fun f(t: Double): Double = if (t > 0.008856) Math.cbrt(t) else (7.787 * t) + (16.0 / 116.0)
        val fx = f(x); val fy = f(y); val fz = f(z)
        out[0] = (116.0 * fy - 16.0).toFloat()
        out[1] = (500.0 * (fx - fy)).toFloat()
        out[2] = (200.0 * (fy - fz)).toFloat()
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
