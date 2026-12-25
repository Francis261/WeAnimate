package com.example.ai

import android.util.Log
import com.example.data.model.TextAnimationKind
import com.example.data.model.TextEffectKind
import com.example.data.model.TextFontFamily
import com.example.data.model.TextStylePreset
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TEXT_FX_TAG = "AiTextFxAgent"
private const val TEXT_FX_PRIMARY_MODEL = "gemini-4-hydrogen"
private const val TEXT_FX_FALLBACK_MODEL = "gemini-3.5-flash-lite"

data class AiTextFxStyle(
    val displayText: String,
    val font: TextFontFamily,
    val style: TextStylePreset,
    val effect: TextEffectKind,
    val animation: TextAnimationKind,
    val textColorArgb: Long,
    val effectColorArgb: Long,
    val letterSpacing: Float,
    val rotationDeg: Float,
    val sizeScale: Float,
    val tip: String,
)

/**
 * Gemini-powered AI Text FX designer backed by Firebase AI Logic (`Firebase.ai`).
 * Transforms a user's creative prompt (e.g., "Neon Cyberpunk Title", "Comic POW!")
 * into real typography, color, FX, and kinetic animation settings applied directly on canvas.
 */
object AiTextFxAgent {

    private val fxSchema = Schema.obj(
        properties = mapOf(
            "displayText" to Schema.string(description = "Keep user text or suggest a punchy short animated title (max 36 chars)"),
            "font" to Schema.enumeration(
                values = TextFontFamily.entries.map { it.name },
                description = "Font family preset",
            ),
            "style" to Schema.enumeration(
                values = TextStylePreset.entries.map { it.name },
                description = "Text weight/box/neon style preset",
            ),
            "effect" to Schema.enumeration(
                values = TextEffectKind.entries.map { it.name },
                description = "Text visual effect preset",
            ),
            "animation" to Schema.enumeration(
                values = TextAnimationKind.entries.map { it.name },
                description = "Recommended kinetic animation",
            ),
            "textColorHex" to Schema.string(description = "#RRGGBB main text color"),
            "effectColorHex" to Schema.string(description = "#RRGGBB shadow/glow/outline/gradient accent color"),
            "letterSpacing" to Schema.double(description = "Normalized letter spacing between -0.04 and 0.25"),
            "rotationDeg" to Schema.double(description = "Stylistic tilt angle in degrees between -20 and 20"),
            "sizeScale" to Schema.double(description = "Relative text scale factor between 0.7 and 1.5"),
            "tip" to Schema.string(description = "Short 1-sentence creative summary"),
        ),
    )

    suspend fun generateTextFx(
        prompt: String,
        currentText: String?,
    ): Result<AiTextFxStyle> {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) {
            return Result.failure(IllegalArgumentException("Describe the text vibe or effect you want."))
        }
        val textContext = currentText?.trim()?.takeIf { it.isNotEmpty() }
        val userMessage = buildString {
            append("Design a stylized animated typography preset for this vibe: \"$cleanPrompt\".")
            if (textContext != null) {
                append(" Preserve this exact text unless the prompt asks to rewrite it: \"$textContext\".")
            } else {
                append(" Suggest a short punchy display phrase that fits the vibe.")
            }
            append(" Return vivid high-contrast colors that look great on an animation frame.")
        }

        val models = listOf(TEXT_FX_PRIMARY_MODEL, TEXT_FX_FALLBACK_MODEL)
        var lastError: Throwable? = null
        for (modelName in models) {
            try {
                val model = Firebase.ai.generativeModel(
                    modelName = modelName,
                    generationConfig = generationConfig {
                        responseMimeType = "application/json"
                        responseSchema = fxSchema
                    },
                    systemInstruction = content {
                        text(
                            "You are a motion-graphics typography director. Return strictly valid JSON matching the schema with striking colors, suitable font/style/effect, and dynamic animation."
                        )
                    },
                )
                val response = withTimeout(22_000L) {
                    model.generateContent(userMessage)
                }
                val raw = response.text?.trim().orEmpty()
                if (raw.isNotEmpty()) {
                    return Result.success(parseResponseJson(raw, textContext ?: "POW!"))
                }
            } catch (ce: CancellationException) {
                if (ce is TimeoutCancellationException) {
                    lastError = ce
                } else {
                    throw ce
                }
            } catch (t: Throwable) {
                Log.w(TEXT_FX_TAG, "AI Text FX call failed on $modelName", t)
                lastError = t
            }
        }
        return Result.failure(lastError ?: IllegalStateException("AI Text FX could not respond right now."))
    }

    internal fun parseResponseJson(rawJson: String, fallbackText: String): AiTextFxStyle {
        val cleaned = rawJson.removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val obj = JSONObject(cleaned)
        val display = obj.optString("displayText").trim().ifEmpty { fallbackText }.take(40)
        val font = runCatching { TextFontFamily.valueOf(obj.optString("font").uppercase()) }
            .getOrDefault(TextFontFamily.SANS)
        val style = runCatching { TextStylePreset.valueOf(obj.optString("style").uppercase()) }
            .getOrDefault(TextStylePreset.BOLD)
        val effect = runCatching { TextEffectKind.valueOf(obj.optString("effect").uppercase()) }
            .getOrDefault(TextEffectKind.GLOW)
        val anim = runCatching { TextAnimationKind.valueOf(obj.optString("animation").uppercase()) }
            .getOrDefault(TextAnimationKind.ZOOM_POP)
        val mainColor = parseHexColor(obj.optString("textColorHex"), 0xFFFF1F71L)
        val fxColor = parseHexColor(obj.optString("effectColorHex"), 0xFF00D4FFL)
        val spacing = obj.optDouble("letterSpacing", 0.0).toFloat().coerceIn(-0.04f, 0.25f)
        val rotation = obj.optDouble("rotationDeg", 0.0).toFloat().coerceIn(-20f, 20f)
        val sizeScale = obj.optDouble("sizeScale", 1.0).toFloat().coerceIn(0.7f, 1.5f)
        val tip = obj.optString("tip").trim().ifEmpty { "Applied AI text styling!" }
        return AiTextFxStyle(
            displayText = display,
            font = font,
            style = style,
            effect = effect,
            animation = anim,
            textColorArgb = mainColor,
            effectColorArgb = fxColor,
            letterSpacing = spacing,
            rotationDeg = rotation,
            sizeScale = sizeScale,
            tip = tip,
        )
    }

    private fun parseHexColor(raw: String, fallback: Long): Long {
        val hex = raw.trim().removePrefix("#")
        return when (hex.length) {
            6 -> runCatching { 0xFF000000L or hex.toLong(16) }.getOrDefault(fallback)
            8 -> runCatching { hex.toLong(16) }.getOrDefault(fallback)
            else -> fallback
        }
    }
}
