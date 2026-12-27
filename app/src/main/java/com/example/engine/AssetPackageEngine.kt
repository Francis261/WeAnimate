package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.data.model.AnimationJsonSerializer
import com.example.data.model.FrameData
import com.example.data.model.NormalizedPoint
import com.example.data.model.ProjectData
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID

/**
 * Portable animated/static asset converter, serializer, and importer (.weasset.json).
 * Supports removing background fill layers or saving with a transparent canvas backdrop.
 */
object AssetPackageEngine {

    const val ASSET_FILE_EXTENSION = "weasset.json"
    const val ASSET_SCHEMA_VERSION = 1

    /**
     * Converts either a full animation [project] or a specific set of [selectedCells]
     * into a reusable [SymbolItem] (static or multi-frame animated).
     * When [removeBackground] is true, background-fill layers and backdrop color are stripped
     * so the asset composites transparently over any canvas.
     */
    fun buildAssetFromProjectOrCells(
        project: ProjectData,
        name: String,
        removeBackground: Boolean,
        selectedCells: Set<TimelineCellRef> = emptySet(),
        frameRange: IntRange? = null,
        folder: String = "Animations",
    ): SymbolItem {
        val cleanName = name.trim().ifEmpty { "${project.title} Asset" }.take(36)
        val builtFrames: List<FrameData> = if (selectedCells.isNotEmpty()) {
            // Group selected cells chronologically by frameIndex and merge elements bottom-to-top
            val byFrame = selectedCells.groupBy { it.frameIndex }.toSortedMap()
            byFrame.values.map { refsInFrame ->
                val sortedRefs = refsInFrame.sortedBy { it.layerIndex }
                val mergedEls = buildList {
                    var maxHold = 1
                    for (ref in sortedRefs) {
                        val layer = project.layers.getOrNull(ref.layerIndex) ?: continue
                        if (!layer.isVisible) continue
                        if (removeBackground && layer.isBackgroundFill) continue
                        val f = layer.frames.getOrNull(ref.frameIndex) ?: continue
                        if (f.holdCount > maxHold) maxHold = f.holdCount
                        for (el in f.elements) {
                            add(el.copy(id = UUID.randomUUID().toString()))
                        }
                    }
                }
                val hold = refsInFrame.maxOfOrNull { ref ->
                    project.layers.getOrNull(ref.layerIndex)
                        ?.frames?.getOrNull(ref.frameIndex)?.holdCount ?: 1
                } ?: 1
                FrameData(
                    elements = mergedEls,
                    holdCount = hold.coerceIn(1, 8),
                )
            }
        } else {
            val range = frameRange ?: (0 until project.frameCount.coerceAtLeast(1))
            range.map { fIdx ->
                val mergedEls = buildList {
                    for (layer in project.layers) {
                        if (!layer.isVisible) continue
                        if (removeBackground && layer.isBackgroundFill) continue
                        val f = layer.frames.getOrNull(fIdx) ?: continue
                        for (el in f.elements) {
                            add(el.copy(id = UUID.randomUUID().toString()))
                        }
                    }
                }
                val hold = project.effectiveHoldForFrame(fIdx)
                FrameData(
                    elements = mergedEls,
                    holdCount = hold.coerceIn(1, 8),
                )
            }
        }

        val normalizedFrames = if (builtFrames.isEmpty()) listOf(FrameData()) else builtFrames
        // If not removing background and project has a solid background color, keep metadata
        // (we also leave elements clean so inserting onto canvas remains crisp and editable)
        val firstNonEmpty = normalizedFrames.firstOrNull { it.elements.isNotEmpty() } ?: normalizedFrames.first()
        val tags = buildList {
            if (normalizedFrames.size > 1) add("animated")
            if (removeBackground) add("transparent") else add("solid-bg")
            add("exported")
        }.joinToString(",")

        return SymbolItem(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            elements = firstNonEmpty.elements,
            folder = folder,
            tags = tags,
            frames = normalizedFrames,
            fps = project.fps.coerceIn(1, 60),
            isTransparentBg = removeBackground,
            backgroundColorArgb = if (removeBackground) null else project.backgroundColorArgb,
        )
    }

    /**
     * If [removeBackground] is true and a raster photo/sticker asset is exported,
     * runs edge-flood chroma/corner removal to produce a transparent PNG bitmap.
     */
    fun toPortableJson(
        asset: SymbolItem,
        removeBackground: Boolean = asset.isTransparentBg,
    ): String {
        val baseListJson = AnimationJsonSerializer.symbolsToJson(
            listOf(
                asset.copy(
                    isTransparentBg = removeBackground,
                    backgroundColorArgb = if (removeBackground) null else asset.backgroundColorArgb,
                )
            )
        )
        val arr = JSONArray(baseListJson)
        val assetObj = arr.optJSONObject(0) ?: JSONObject()

        // Optionally embed raster image as Base64 PNG for fully self-contained sharing
        val imgPath = asset.imagePath
        if (!imgPath.isNullOrBlank()) {
            val file = File(imgPath)
            if (file.exists() && file.length() <= 6 * 1024 * 1024L) {
                runCatching {
                    val bmp = BitmapFactory.decodeFile(file.absolutePath)
                    if (bmp != null) {
                        val processed = if (removeBackground) {
                            MediaEditEngine.removeBackground(
                                bmp,
                                mode = BgRemovalMode.AUTO_CORNERS,
                                toleranceFraction = 0.16f,
                            )
                        } else bmp
                        val baos = ByteArrayOutputStream()
                        processed.compress(Bitmap.CompressFormat.PNG, 92, baos)
                        assetObj.put("imageBase64", Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP))
                        if (processed !== bmp) processed.recycle()
                        bmp.recycle()
                    }
                }
            }
        }

        val envelope = JSONObject().apply {
            put("type", "weanimate_asset")
            put("version", ASSET_SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("asset", assetObj)
        }
        return envelope.toString()
    }

    /**
     * Writes [asset] to a portable `.weasset.json` file inside [outputDir].
     */
    fun exportAssetToFile(
        asset: SymbolItem,
        outputDir: File,
        removeBackground: Boolean = asset.isTransparentBg,
    ): File {
        if (!outputDir.exists()) outputDir.mkdirs()
        val safeName = asset.name.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifEmpty { "asset" }
            .take(28)
        val outFile = File(outputDir, "${safeName}_${System.currentTimeMillis() % 100000}.$ASSET_FILE_EXTENSION")
        outFile.writeText(toPortableJson(asset, removeBackground))
        return outFile
    }

    /**
     * Parses a `.weasset.json` payload (or a raw SymbolItem JSON array) into a [SymbolItem].
     * Extracts embedded Base64 PNGs into [imagesDir] if provided.
     */
    fun parseImportedAssetJson(
        rawJson: String,
        imagesDir: File? = null,
        fallbackName: String = "Imported Asset",
    ): SymbolItem? = runCatching {
        val trimmed = rawJson.trim()
        val assetObj: JSONObject = when {
            trimmed.startsWith("[") -> JSONArray(trimmed).optJSONObject(0) ?: return null
            else -> {
                val root = JSONObject(trimmed)
                root.optJSONObject("asset") ?: root
            }
        }
        val list = AnimationJsonSerializer.symbolsFromJson(JSONArray().put(assetObj).toString())
        val base = list.firstOrNull() ?: return null

        var resolvedImgPath = base.imagePath?.takeIf { File(it).exists() }
        val b64 = assetObj.optString("imageBase64", "")
        if (b64.isNotBlank() && imagesDir != null) {
            if (!imagesDir.exists()) imagesDir.mkdirs()
            val bytes = Base64.decode(b64, Base64.DEFAULT)
            val target = File(imagesDir, "imp_asset_${System.currentTimeMillis()}.png")
            target.writeBytes(bytes)
            resolvedImgPath = target.absolutePath
        }

        // Re-stamp IDs so importing the same asset twice never collides
        val freshFrames = base.frames.map { f ->
            f.copy(
                id = UUID.randomUUID().toString(),
                elements = f.elements.map { it.copy(id = UUID.randomUUID().toString()) },
            )
        }
        val freshElements = base.elements.map { it.copy(id = UUID.randomUUID().toString()) }

        base.copy(
            id = UUID.randomUUID().toString(),
            name = base.name.ifBlank { fallbackName },
            elements = if (freshElements.isNotEmpty()) freshElements else freshFrames.firstOrNull()?.elements.orEmpty(),
            frames = freshFrames,
            imagePath = resolvedImgPath,
            createdAt = System.currentTimeMillis(),
            folder = base.folder.ifBlank { "Imported" },
        )
    }.getOrNull()

    fun importAssetFromStream(
        context: Context,
        input: InputStream,
        imagesDir: File,
        fallbackName: String = "Imported Asset",
    ): SymbolItem? = runCatching {
        val text = input.bufferedReader().use { it.readText() }
        parseImportedAssetJson(text, imagesDir, fallbackName)
    }.getOrNull()

    /**
     * Helper to test/validate asset element bounding box centering when inserting.
     */
    fun normalizeElementsIfEmpty(elements: List<StrokeElement>): List<StrokeElement> =
        elements.filter { it.points.isNotEmpty() || !it.textContent.isNullOrBlank() || it.shapeKind != null }
            .ifEmpty {
                listOf(
                    StrokeElement(
                        points = listOf(NormalizedPoint(0.5f, 0.5f)),
                        colorArgb = 0xFFFF1F71L,
                    )
                )
            }
}
