package com.example.ai

import android.graphics.Bitmap
import android.util.Log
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

private const val TAG = "AiAnimationAssistant"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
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

data class AiStoryboardBeat(
    val frameNumber: Int,
    val label: String,
    val note: String,
)

data class AiStoryboardResult(
    val summary: String,
    val beats: List<AiStoryboardBeat>,
)

data class AiPaletteResult(
    val name: String,
    val moodNote: String,
    val colorsArgb: List<Long>,
)

/**
 * Gemini-powered animation studio assistant backed by Firebase AI Logic (`Firebase.ai`)
 * with lazy initialization, explicit thinking configs, streaming, and split-timeout failover.
 */
object AiAnimationAssistant {

    private val storyboardSchema = Schema.obj(
        properties = mapOf(
            "summary" to Schema.string(description = "One-sentence summary of the animation plan"),
            "beats" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "frameNumber" to Schema.integer(description = "1-based frame index within the timeline"),
                        "label" to Schema.string(description = "Short 1-3 word marker label"),
                        "note" to Schema.string(description = "Concise action, pose, or camera direction note"),
                    ),
                ),
                description = "Ordered shot breakdown beats matching the requested frame count",
            ),
        ),
    )

    private val paletteSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Short evocative palette name"),
            "moodNote" to Schema.string(description = "Brief note explaining how to use the colors for foreground/background/accent"),
            "hexColors" to Schema.array(
                items = Schema.string(description = "6-digit uppercase hex color starting with # such as #FF1F71"),
                description = "Exactly 5 harmonious hex colors",
            ),
        ),
    )

    private fun textModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                text(
                    "You are a concise 2D animation director and motion coach inside a frame-by-frame animation studio. " +
                        "Give practical, actionable feedback focused on silhouette clarity, staging, line of action, spacing, timing, " +
                        "anticipation, squash-and-stretch, and color contrast. Keep replies structured and under 160 words."
                )
            },
        )

    private fun schemaModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        systemHint: String,
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 8_192
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = content { text(systemHint) },
    )

    private val primaryCoachModel by lazy { textModel(PRIMARY_MODEL, ThinkingLevel.LOW) }
    private val fallbackCoachModel by lazy { textModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL) }

    private val primaryStoryboardModel by lazy {
        schemaModel(
            modelName = PRIMARY_MODEL,
            level = ThinkingLevel.LOW,
            schema = storyboardSchema,
            systemHint = "You are a 2D animation storyboard planner. Return concise shot beats aligned to the project's frame count.",
        )
    }
    private val fallbackStoryboardModel by lazy {
        schemaModel(
            modelName = FALLBACK_MODEL,
            level = ThinkingLevel.MINIMAL,
            schema = storyboardSchema,
            systemHint = "You are a 2D animation storyboard planner. Return concise shot beats aligned to the project's frame count.",
        )
    }

    private val primaryPaletteModel by lazy {
        schemaModel(
            modelName = PRIMARY_MODEL,
            level = ThinkingLevel.LOW,
            schema = paletteSchema,
            systemHint = "You are a color designer for 2D cartoons and anime. Return exactly 5 cohesive #RRGGBB colors.",
        )
    }
    private val fallbackPaletteModel by lazy {
        schemaModel(
            modelName = FALLBACK_MODEL,
            level = ThinkingLevel.MINIMAL,
            schema = paletteSchema,
            systemHint = "You are a color designer for 2D cartoons and anime. Return exactly 5 cohesive #RRGGBB colors.",
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    /**
     * Generates a structured shot breakdown from a one-line prompt.
     */
    suspend fun generateStoryboard(
        idea: String,
        frameCount: Int,
        fps: Int,
    ): AiStoryboardResult {
        val prompt = "Plan a $frameCount-frame animation at $fps FPS for this idea: \"$idea\". " +
            "Provide 4 to 6 key shot beats with 1-based frameNumber between 1 and $frameCount."
        val jsonRaw = try {
            runWithFallback(primaryStoryboardModel, fallbackStoryboardModel) { model ->
                val buf = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buf.append(chunk.text.orEmpty())
                }
                buf.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!e.isMaxTokenStop()) throw e
            Log.w(TAG, "Storyboard hit max tokens; retrying compactly", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val buf = StringBuilder()
                fallbackStoryboardModel.generateContentStream(
                    "Plan a concise 4-beat storyboard for a $frameCount-frame animation ($fps FPS): \"${idea.take(120)}\"."
                ).collect { chunk -> buf.append(chunk.text.orEmpty()) }
                buf.toString()
            }
        }
        if (jsonRaw.isBlank()) throw IllegalStateException("AI returned an empty storyboard response.")
        return parseStoryboardJson(jsonRaw, frameCount)
    }

    /**
     * Parses raw structured JSON directly (no markdown fence stripping).
     */
    fun parseStoryboardJson(jsonString: String, maxFrameCount: Int): AiStoryboardResult {
        val obj = JSONObject(jsonString)
        val summary = obj.optString("summary", "Shot plan ready").trim()
        val beatsArr = obj.optJSONArray("beats") ?: error("Missing beats array in AI response.")
        val beats = mutableListOf<AiStoryboardBeat>()
        for (i in 0 until beatsArr.length()) {
            val item = beatsArr.getJSONObject(i)
            val fn = item.optInt("frameNumber", 1).coerceIn(1, maxFrameCount.coerceAtLeast(1))
            val label = item.optString("label", "Beat ${i + 1}").trim().take(24)
            val note = item.optString("note", "").trim()
            beats.add(AiStoryboardBeat(frameNumber = fn, label = label, note = note))
        }
        return AiStoryboardResult(summary = summary, beats = beats.sortedBy { it.frameNumber })
    }

    /**
     * Streams a multimodal frame critique & motion coach response using the live canvas bitmap.
     */
    suspend fun critiqueFrameStream(
        frameBitmap: Bitmap,
        frameNumber: Int,
        totalFrames: Int,
        fps: Int,
        question: String,
        onChunk: (String) -> Unit,
    ): String {
        val userPrompt = question.trim().ifEmpty {
            "Critique this animation frame for staging, silhouette clarity, contrast, and next motion tip."
        }
        val promptContent = content {
            image(frameBitmap)
            text(
                "This is frame $frameNumber of $totalFrames ($fps FPS). $userPrompt " +
                    "Give 3 crisp bullet points: What works, What to refine, and Next-frame motion tip."
            )
        }
        return runWithFallback(primaryCoachModel, fallbackCoachModel) { model ->
            val buf = StringBuilder()
            model.generateContentStream(promptContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buf.append(delta)
                    onChunk(buf.toString())
                }
            }
            buf.toString()
        }
    }

    /**
     * Generates a cohesive 5-color palette from a mood or style prompt.
     */
    suspend fun generatePalette(moodPrompt: String): AiPaletteResult {
        val prompt = "Create a cohesive 5-color 2D animation palette inspired by: \"$moodPrompt\". " +
            "Include distinct background, midtone, shadow, main ink/subject, and pop accent colors as #RRGGBB hex strings."
        val jsonRaw = try {
            runWithFallback(primaryPaletteModel, fallbackPaletteModel) { model ->
                val buf = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buf.append(chunk.text.orEmpty())
                }
                buf.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!e.isMaxTokenStop()) throw e
            Log.w(TAG, "Palette hit max tokens; retrying compactly", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val buf = StringBuilder()
                fallbackPaletteModel.generateContentStream(
                    "Return exactly 5 #RRGGBB colors in compact JSON for: \"${moodPrompt.take(100)}\"."
                ).collect { chunk -> buf.append(chunk.text.orEmpty()) }
                buf.toString()
            }
        }
        if (jsonRaw.isBlank()) throw IllegalStateException("AI returned an empty palette response.")
        return parsePaletteJson(jsonRaw)
    }

    /**
     * Parses raw palette JSON directly into ARGB Long swatches.
     */
    fun parsePaletteJson(jsonString: String): AiPaletteResult {
        val obj = JSONObject(jsonString)
        val name = obj.optString("name", "AI Palette").trim().take(28)
        val note = obj.optString("moodNote", "").trim()
        val arr = obj.optJSONArray("hexColors") ?: error("Missing hexColors array in AI response.")
        val colors = mutableListOf<Long>()
        for (i in 0 until arr.length()) {
            val raw = arr.getString(i).trim().removePrefix("#")
            val parsed = parseHexColorRgb(raw)
            if (parsed != null) colors.add(parsed)
        }
        if (colors.isEmpty()) throw IllegalStateException("No valid hex colors returned by AI.")
        return AiPaletteResult(name = name, moodNote = note, colorsArgb = colors.take(5))
    }

    fun parseHexColorRgb(hexNoHash: String): Long? {
        val clean = hexNoHash.trim()
        if (clean.length != 6) return null
        val rgb = clean.toLongOrNull(16) ?: return null
        return 0xFF000000L or rgb
    }
}
