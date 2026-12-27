package com.example.cloud

import androidx.annotation.Keep
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.BrushStyle
import com.example.data.model.BrushTuning
import com.example.data.model.CustomBrushPreset
import com.example.data.model.FrameData
import com.example.data.model.SymbolItem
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
    val frames: List<Map<String, Any?>> = emptyList(),
    val fps: Long = 12L,
    val transparentBg: Boolean = true,
    val pinned: Boolean = false,
    val bgArgb: Long? = null,
    val defaultTrackerTagId: String? = null,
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

    fun symbolToCloudAssetFields(sym: SymbolItem): Map<String, Any> {
        val elementsList = sym.elements.take(500).map {
            jsonObjectToMap(AnimationJsonSerializer.strokeToJsonPublic(it))
        }
        val framesList = sym.frames.take(60).map { frame ->
            val fEls = frame.elements.take(300).map {
                jsonObjectToMap(AnimationJsonSerializer.strokeToJsonPublic(it))
            }
            buildMap<String, Any> {
                put("id", frame.id.ifBlank { java.util.UUID.randomUUID().toString() })
                put("holdCount", frame.holdCount.coerceIn(1, 8).toLong())
                if (frame.label.isNotBlank()) put("label", frame.label.take(40))
                put("elements", fEls)
            }
        }
        return buildMap {
            put("name", sym.name.trim().ifBlank { "Asset" }.take(64))
            put("folder", sym.folder.trim().take(40))
            put("tags", sym.tags.trim().take(120))
            put("elementCount", elementsList.size.toLong())
            put("elements", elementsList)
            if (framesList.isNotEmpty()) put("frames", framesList)
            put("fps", sym.fps.coerceIn(1, 60).toLong())
            put("transparentBg", sym.isTransparentBg)
            put("pinned", sym.isPinned)
            sym.backgroundColorArgb?.let { put("bgArgb", it) }
            sym.defaultTrackerTagId?.trim()?.takeIf { it.isNotEmpty() }?.let {
                put("defaultTrackerTagId", it.take(64))
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun decodeCloudFrames(frameMaps: List<Map<String, Any?>>): List<FrameData> =
        frameMaps.mapNotNull { fm ->
            runCatching {
                val rawEls = (fm["elements"] as? List<*>) ?: emptyList<Any?>()
                val els = rawEls.mapNotNull { item ->
                    val elMap = item as? Map<String, Any?> ?: return@mapNotNull null
                    runCatching {
                        AnimationJsonSerializer.strokeFromJsonPublic(mapToJsonObject(elMap))
                    }.getOrNull()
                }
                val id = (fm["id"] as? String).orEmpty().ifBlank { java.util.UUID.randomUUID().toString() }
                val hold = ((fm["holdCount"] as? Number)?.toInt() ?: 1).coerceIn(1, 8)
                val label = (fm["label"] as? String).orEmpty().take(40)
                FrameData(
                    id = id,
                    elements = els,
                    holdCount = hold,
                    label = label,
                )
            }.getOrNull()
        }

    fun cloudAssetRecordToSymbol(rec: CloudAssetRecord): SymbolItem {
        val els = rec.elements.mapNotNull { elMap ->
            runCatching {
                AnimationJsonSerializer.strokeFromJsonPublic(mapToJsonObject(elMap))
            }.getOrNull()
        }
        val frames = decodeCloudFrames(rec.frames)
        val primaryEls = if (els.isNotEmpty()) els else frames.firstOrNull()?.elements.orEmpty()
        return SymbolItem(
            id = rec.id.ifBlank { java.util.UUID.randomUUID().toString() },
            name = rec.name.ifBlank { "Asset" },
            elements = primaryEls,
            createdAt = rec.updatedAt?.toDate()?.time ?: System.currentTimeMillis(),
            folder = rec.folder,
            tags = rec.tags,
            isPinned = rec.pinned,
            frames = frames,
            fps = rec.fps.toInt().coerceIn(1, 60),
            isTransparentBg = rec.transparentBg,
            backgroundColorArgb = rec.bgArgb,
            defaultTrackerTagId = rec.defaultTrackerTagId?.takeIf { it.isNotBlank() },
        )
    }
}
