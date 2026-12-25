package com.example.cloud

import androidx.annotation.Keep
import com.example.data.model.BrushStyle
import com.example.data.model.BrushTuning
import com.example.data.model.CustomBrushPreset
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONArray
import org.json.JSONObject

@Keep
@IgnoreExtraProperties
data class CloudProjectRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val fps: Long = 12L,
    val frameCount: Long = 12L,
    val aspectRatio: Double = 1.0,
    val layerCount: Long = 1L,
    val payload: Map<String, Any?> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudAssetRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val folder: String = "",
    val tags: String = "",
    val elementCount: Long = 0L,
    val elements: List<Map<String, Any?>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CloudStudioPrefs(
    @DocumentId val id: String = "",
    val userId: String = "",
    val favoriteBrushes: List<String> = emptyList(),
    val recentBrushes: List<String> = emptyList(),
    val brushPresets: List<Map<String, Any?>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

object FirestoreCodec {
    fun jsonObjectToMap(obj: JSONObject): Map<String, Any> {
        val result = linkedMapOf<String, Any>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.opt(k)
            if (v != null && v != JSONObject.NULL) {
                result[k] = jsonValueToNative(v)
            }
        }
        return result
    }

    fun jsonArrayToList(arr: JSONArray): List<Any> = buildList {
        for (i in 0 until arr.length()) {
            val v = arr.opt(i)
            if (v != null && v != JSONObject.NULL) {
                add(jsonValueToNative(v))
            }
        }
    }

    private fun jsonValueToNative(v: Any): Any = when (v) {
        is JSONObject -> jsonObjectToMap(v)
        is JSONArray -> jsonArrayToList(v)
        is Boolean, is String, is Long, is Double -> v
        is Int -> v.toLong()
        is Float -> v.toDouble()
        is Number -> v.toDouble()
        else -> v.toString()
    }

    fun mapToJsonObject(map: Map<String, Any?>): JSONObject {
        val obj = JSONObject()
        for ((k, v) in map) {
            if (v != null) obj.put(k, nativeToJsonValue(v))
        }
        return obj
    }

    fun listToJsonArray(list: List<Any?>): JSONArray {
        val arr = JSONArray()
        for (v in list) {
            if (v != null) arr.put(nativeToJsonValue(v))
        }
        return arr
    }

    @Suppress("UNCHECKED_CAST")
    private fun nativeToJsonValue(v: Any): Any = when (v) {
        is Map<*, *> -> mapToJsonObject(v as Map<String, Any?>)
        is List<*> -> listToJsonArray(v)
        is Boolean, is String, is Int, is Long, is Double, is Float -> v
        is Number -> v.toDouble()
        else -> v.toString()
    }

    fun presetToMap(p: CustomBrushPreset): Map<String, Any> {
        val t = p.tuning.clamped()
        return mapOf(
            "id" to p.id,
            "name" to p.name.take(28),
            "baseStyle" to p.baseStyle.name,
            "createdAt" to p.createdAt,
            "spacing" to t.spacing.toDouble(),
            "jitter" to t.jitter.toDouble(),
            "taper" to t.taper.toDouble(),
            "pressure" to t.pressureResponse.toDouble(),
            "flow" to t.flow.toDouble(),
        )
    }

    fun mapToPreset(data: Map<String, Any?>): CustomBrushPreset? {
        val name = (data["name"] as? String)?.trim().orEmpty()
        if (name.isEmpty()) return null
        val styleRaw = (data["baseStyle"] as? String).orEmpty()
        val baseStyle = enumValues<BrushStyle>().firstOrNull { it.name == styleRaw } ?: BrushStyle.PEN
        val tuning = BrushTuning(
            spacing = (data["spacing"] as? Number)?.toFloat() ?: 1f,
            jitter = (data["jitter"] as? Number)?.toFloat() ?: 0f,
            taper = (data["taper"] as? Number)?.toFloat() ?: 0.35f,
            pressureResponse = (data["pressure"] as? Number)?.toFloat() ?: 1f,
            flow = (data["flow"] as? Number)?.toFloat() ?: 1f,
        ).clamped()
        return CustomBrushPreset(
            id = (data["id"] as? String).orEmpty().ifBlank { java.util.UUID.randomUUID().toString() },
            name = name.take(28),
            baseStyle = baseStyle,
            tuning = tuning,
            createdAt = (data["createdAt"] as? Number)?.toLong() ?: System.currentTimeMillis(),
        )
    }

    fun sanitizeDocId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120).ifBlank { "item_${System.currentTimeMillis()}" }
}
