package com.example.ai

import android.util.Log
import com.example.data.model.BrushStyle
import com.example.data.model.GradientStyle
import com.example.data.model.NormalizedPoint
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.engine.AssetCategory
import com.example.engine.LibraryAssetItem
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

private const val TAG = "AiAssetAgent"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

/**
 * Gemini-powered vector asset generator backed by Firebase AI Logic (`Firebase.ai`).
 * Synthesizes editable layered [StrokeElement] art directly usable on the canvas
 * and savable to My Assets.
 */
object AiAssetAgent {

    private val pointSchema = Schema.obj(
        properties = mapOf(
            "x" to Schema.double(description = "Normalized X coordinate 0.05..0.95"),
            "y" to Schema.double(description = "Normalized Y coordinate 0.05..0.95"),
        ),
    )

    private val elementSchema = Schema.obj(
        properties = mapOf(
            "kind" to Schema.enumeration(
                values = listOf("OVAL", "RECT", "TRIANGLE", "STAR", "LINE", "ARROW", "PATH", "BG"),
                description = "Vector primitive type. BG fills full frame with gradient.",
            ),
            "colorHex" to Schema.string(description = "#RRGGBB primary fill or stroke color"),
            "gradientEndHex" to Schema.string(description = "Optional #RRGGBB gradient end color", nullable = true),
            "filled" to Schema.boolean(description = "True for filled shape, false for outline stroke"),
            "strokeWidth" to Schema.double(description = "Normalized stroke width 0.012..0.06"),
            "opacity" to Schema.double(description = "Opacity 0.25..1.0"),
            "points" to Schema.array(
                items = pointSchema,
                description = "2 points [topLeft, bottomRight] for shapes/BG/LINE/ARROW, or 3..12 points for PATH",
            ),
        ),
        optionalProperties = listOf("gradientEndHex"),
    )

    private val assetSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Short descriptive asset title (2-4 words)"),
            "prefersDarkPreview" to Schema.boolean(description = "True if asset uses white/neon/glowing colors best viewed on dark background"),
            "elements" to Schema.array(
                items = elementSchema,
                description = "10 to 20 layered vector elements drawn back-to-front (silhouette, base gradient fill, shadow pass, rim highlight, eyes/details, crisp outline)",
            ),
        ),
    )

    private fun buildModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = assetSchema
                maxOutputTokens = 16_384
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are a senior 2D animation character and prop illustrator. Given a prompt and category, " +
                        "compose a recognizable, charming, production-quality layered illustration using 10 to 20 vector elements " +
                        "ordered back-to-front inside normalized coordinates [0.08..0.92]. " +
                        "Always build proper cel-shaded form: soft translucent ground shadow (for characters/objects), base filled shapes with subtle gradientEndHex shading, " +
                        "darker shadow shapes, bright specular/rim highlights, crisp outlines where appropriate, and expressive details (eyes, gleam dots, textures). " +
                        "Keep silhouettes bold and uncluttered. Only use kind=BG for BACKGROUNDS category assets."
                )
            },
        )

    private val primaryModel by lazy { buildModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackModel by lazy { buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generateAsset(
        prompt: String,
        category: AssetCategory,
    ): LibraryAssetItem {
        val cleanPrompt = prompt.trim()
        require(cleanPrompt.isNotEmpty()) { "Describe the asset you want to generate." }

        val userMsg = "Create a 2D animation vector asset for category \"${category.label}\": \"$cleanPrompt\"."
        val rawJson = try {
            runWithFallback { model ->
                val buf = StringBuilder()
                model.generateContentStream(userMsg).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) buf.append(delta)
                }
                buf.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!e.isMaxTokenStop()) throw e
            Log.w(TAG, "Asset generator hit max tokens; retrying compactly", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val buf = StringBuilder()
                fallbackModel.generateContentStream(
                    "Create a compact vector asset (8 to 10 shapes, max 6 points per PATH) for category \"${category.label}\": \"$cleanPrompt\"."
                ).collect { chunk ->
                    chunk.text?.let { buf.append(it) }
                }
                buf.toString()
            }
        }
        if (rawJson.isBlank()) {
            throw IllegalStateException("AI returned an empty asset response.")
        }
        return runCatching { parseAssetJson(rawJson, category, cleanPrompt) }.getOrElse {
            Log.w(TAG, "Asset JSON truncated; retrying compactly", it)
            val retryJson = withTimeout(FALLBACK_TIMEOUT_MS) {
                val buf = StringBuilder()
                fallbackModel.generateContentStream(
                    "Return valid compact JSON for a 6-8 shape vector asset in category \"${category.label}\": \"$cleanPrompt\"."
                ).collect { chunk ->
                    chunk.text?.let { buf.append(it) }
                }
                buf.toString()
            }
            parseAssetJson(retryJson, category, cleanPrompt)
        }
    }

    internal fun parseAssetJson(
        rawJson: String,
        category: AssetCategory,
        fallbackName: String,
    ): LibraryAssetItem {
        val root = JSONObject(rawJson)
        val name = root.optString("name").trim().ifBlank { fallbackName }.take(28)
        val darkPreview = root.optBoolean("prefersDarkPreview", category == AssetCategory.BACKGROUNDS || category == AssetCategory.FX)
        val arr = root.getJSONArray("elements")
        val elements = mutableListOf<StrokeElement>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val kind = obj.optString("kind").uppercase()
            val color = parseHexColor(obj.optString("colorHex"), 0xFFFF1F71L)
            val gradHex = if (obj.isNull("gradientEndHex")) null else obj.optString("gradientEndHex").takeIf { it.isNotBlank() }
            val gradEnd = gradHex?.let { parseHexColorOrNull(it) }
            val filled = obj.optBoolean("filled", true)
            val width = obj.optDouble("strokeWidth", 0.022).toFloat().coerceIn(0.008f, 0.09f)
            val opacity = obj.optDouble("opacity", 1.0).toFloat().coerceIn(0.2f, 1f)
            val ptsArr = obj.optJSONArray("points")
            val pts = mutableListOf<NormalizedPoint>()
            if (ptsArr != null) {
                for (j in 0 until ptsArr.length()) {
                    val pObj = ptsArr.optJSONObject(j) ?: continue
                    val x = pObj.optDouble("x", 0.5).toFloat().coerceIn(0f, 1f)
                    val y = pObj.optDouble("y", 0.5).toFloat().coerceIn(0f, 1f)
                    pts.add(NormalizedPoint(x, y, 1f))
                }
            }
            if (kind == "BG") {
                elements.add(
                    StrokeElement(
                        id = UUID.randomUUID().toString(),
                        points = listOf(NormalizedPoint(0f, 0f), NormalizedPoint(1f, 1f)),
                        colorArgb = color,
                        fillColorArgb = color,
                        gradientEndColorArgb = gradEnd ?: color,
                        gradientStyle = GradientStyle.LINEAR,
                        opacity = opacity,
                    ),
                )
                continue
            }
            if (pts.size < 2) continue
            val shapeKind = when (kind) {
                "OVAL" -> ShapeKind.OVAL
                "RECT" -> ShapeKind.RECT
                "TRIANGLE" -> ShapeKind.TRIANGLE
                "STAR" -> ShapeKind.STAR
                "LINE" -> ShapeKind.LINE
                "ARROW" -> ShapeKind.ARROW
                else -> null
            }
            elements.add(
                StrokeElement(
                    id = UUID.randomUUID().toString(),
                    points = if (shapeKind != null) listOf(pts.first(), pts.last()) else pts,
                    colorArgb = color,
                    strokeWidthNorm = width,
                    opacity = opacity,
                    brushStyle = BrushStyle.PEN,
                    shapeKind = shapeKind,
                    shapeFilled = shapeKind != null && filled && shapeKind != ShapeKind.LINE && shapeKind != ShapeKind.ARROW,
                    gradientEndColorArgb = if (shapeKind != null && filled) gradEnd else null,
                    gradientStyle = if (shapeKind != null && filled && gradEnd != null) GradientStyle.LINEAR else GradientStyle.NONE,
                ),
            )
        }
        if (elements.isEmpty()) {
            throw IllegalStateException("AI did not return any valid vector shapes for this asset.")
        }
        return LibraryAssetItem(
            id = "ai_${UUID.randomUUID()}",
            name = name,
            category = category,
            elements = elements,
            tags = "ai generated ${category.label.lowercase()}",
            prefersDarkPreview = darkPreview,
        )
    }

    private fun parseHexColor(raw: String, fallback: Long): Long =
        parseHexColorOrNull(raw) ?: fallback

    private fun parseHexColorOrNull(raw: String): Long? {
        val hex = raw.trim().removePrefix("#")
        return when (hex.length) {
            6 -> runCatching { 0xFF000000L or hex.toLong(16) }.getOrNull()
            8 -> runCatching { hex.toLong(16) }.getOrNull()
            else -> null
        }
    }
}
