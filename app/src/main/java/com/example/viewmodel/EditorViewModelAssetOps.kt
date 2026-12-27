package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.DrawingTool
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.SelectMode
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.engine.AssetPackageEngine
import com.example.engine.AssetSignature
import com.example.engine.CanvasRenderer
import com.example.engine.LassoEngine
import com.example.engine.SceneSequenceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

internal fun EditorViewModel.saveSelectionAsSymbolImpl(name: String) {
    val state = _uiState.value
    val project = state.project ?: return
    val frameIdx = state.currentFrameIndex
    val selIds = currentSelectionIds(state)
    val sourceEls = if (selIds.isNotEmpty()) {
        val gathered = mutableListOf<StrokeElement>()
        project.layers.forEachIndexed { idx, layer ->
            if (!isLayerSelectable(state, idx, layer, project.frameCount)) return@forEachIndexed
            val f = layer.frames.getOrNull(frameIdx) ?: return@forEachIndexed
            val expanded = expandIdsForState(state, f, selIds)
            val resolvedT = SceneSequenceEngine.resolveHierarchyTransform(project.layers, idx, frameIdx)
            f.elements.filter { it.id in expanded }.forEach { el ->
                val pts = if (project.layers.size > 1) {
                    el.points.map { LassoEngine.transformPointToCanvas(it, resolvedT) }
                } else el.points
                gathered.add(el.copy(points = pts))
            }
        }
        gathered
    } else {
        val frame = project.layers.getOrNull(state.activeLayerIndex)?.frames?.getOrNull(frameIdx) ?: return
        frame.elements.filter { !it.isEraser && it.fillBitmapPath == null && it.fillColorArgb == null }
    }
    if (sourceEls.isEmpty()) {
        showStatus("Draw or select strokes first")
        return
    }
    val sym = SymbolItem(
        name = name.trim().ifBlank { "Pose ${_uiState.value.symbols.size + 1}" }.take(24),
        elements = sourceEls.map { it.copy(id = UUID.randomUUID().toString()) },
    )
    val updated = listOf(sym) + state.symbols
    repository.saveSymbols(updated)
    _uiState.update { it.copy(symbols = updated) }
    showStatus("Saved symbol \"${sym.name}\"")
}

internal fun EditorViewModel.saveSelectedDrawingToMyAssetsImpl() {
    val state = _uiState.value
    val project = state.project ?: return
    val frame = project.layers.getOrNull(state.activeLayerIndex)?.frames?.getOrNull(state.currentFrameIndex) ?: return
    val selIds = currentSelectionIds(state)
    val selectedEls = frame.elements.filter { it.id in selIds }
    if (selectedEls.isEmpty()) {
        showStatus("Select a drawing or grouped items first")
        return
    }
    val distinctGroups = selectedEls.mapNotNull { it.groupId }.distinct()
    val isSingleGroup = selectedEls.size > 1 && distinctGroups.size == 1 && selectedEls.all { it.groupId == distinctGroups.first() }
    if (selectedEls.size > 1 && !isSingleGroup) {
        showStatus("Group selected items first to save as an asset")
        return
    }
    if (AssetSignature.isAlreadySaved(selectedEls, state.symbols.map { it.elements })) {
        showStatus("Already saved to My Assets")
        return
    }
    val nextNum = state.symbols.size + 1
    val autoName = if (isSingleGroup) {
        "Group (${selectedEls.size}) #$nextNum"
    } else {
        val base = AssetSignature.describeElement(selectedEls.first())
            .substringBefore(" (")
            .take(16)
        "$base #$nextNum"
    }.take(24)
    val symGroupId = if (isSingleGroup) "grp_${UUID.randomUUID().toString().take(8)}" else null
    val sym = SymbolItem(
        name = autoName,
        elements = selectedEls.map {
            it.copy(
                id = UUID.randomUUID().toString(),
                groupId = symGroupId,
                isLocked = false,
            )
        },
    )
    val updated = listOf(sym) + state.symbols
    repository.saveSymbols(updated)
    _uiState.update {
        it.copy(
            symbols = updated,
            lastLinkedAssetId = sym.id,
            lastLinkedSelectionIds = selectedEls.map { el -> el.id }.toSet(),
            lastSavedNewAssetId = sym.id,
        )
    }
    showStatus("Saved \"$autoName\" to My Assets")
}

internal fun EditorViewModel.clearLastSavedNewAssetIdImpl() {
    _uiState.update { it.copy(lastSavedNewAssetId = null) }
}

internal fun EditorViewModel.renameAndMoveSymbolImpl(symbolId: String, newName: String, folder: String) {
    val cleanName = newName.trim().ifBlank { return }.take(28)
    val cleanFolder = folder.trim().take(24)
    val updated = _uiState.value.symbols.map {
        if (it.id == symbolId) it.copy(name = cleanName, folder = cleanFolder) else it
    }
    repository.saveSymbols(updated)
    _uiState.update { it.copy(symbols = updated, lastSavedNewAssetId = null) }
    showStatus(if (cleanFolder.isEmpty()) "Saved as \"$cleanName\"" else "Saved \"$cleanName\" in $cleanFolder")
}

internal fun EditorViewModel.updateSymbolElementsFromSelectionImpl(symbolId: String) {
    val state = _uiState.value
    val project = state.project ?: return
    val existing = state.symbols.firstOrNull { it.id == symbolId } ?: run {
        saveSelectedDrawingToMyAssets()
        return
    }
    val frame = project.layers.getOrNull(state.activeLayerIndex)?.frames?.getOrNull(state.currentFrameIndex) ?: return
    val selIds = currentSelectionIds(state)
    val selectedEls = frame.elements.filter { it.id in selIds }
    if (selectedEls.isEmpty()) return
    val distinctGroups = selectedEls.mapNotNull { it.groupId }.distinct()
    val isSingleGroup = selectedEls.size > 1 && distinctGroups.size == 1 && selectedEls.all { it.groupId == distinctGroups.first() }
    if (selectedEls.size > 1 && !isSingleGroup) {
        showStatus("Group selected items first to update asset")
        return
    }
    val symGroupId = if (isSingleGroup) "grp_${UUID.randomUUID().toString().take(8)}" else null
    val updatedSym = existing.copy(
        elements = selectedEls.map {
            it.copy(
                id = UUID.randomUUID().toString(),
                groupId = symGroupId,
                isLocked = false,
            )
        },
    )
    val updatedList = state.symbols.map { if (it.id == symbolId) updatedSym else it }
    repository.saveSymbols(updatedList)
    _uiState.update {
        it.copy(
            symbols = updatedList,
            lastLinkedAssetId = updatedSym.id,
            lastLinkedSelectionIds = selectedEls.map { el -> el.id }.toSet(),
        )
    }
    showStatus("Updated \"${updatedSym.name}\" in My Assets")
}

internal fun EditorViewModel.reorderElementInSymbolImpl(symbolId: String, fromIndex: Int, toIndex: Int) {
    val state = _uiState.value
    val target = state.symbols.firstOrNull { it.id == symbolId } ?: return
    if (fromIndex !in target.elements.indices || toIndex !in target.elements.indices || fromIndex == toIndex) return
    val mutable = target.elements.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(toIndex, moved)
    val updated = state.symbols.map { if (it.id == symbolId) it.copy(elements = mutable) else it }
    repository.saveSymbols(updated)
    _uiState.update { it.copy(symbols = updated) }
}

internal fun EditorViewModel.removeElementFromSymbolImpl(symbolId: String, elementIndex: Int) {
    val state = _uiState.value
    val target = state.symbols.firstOrNull { it.id == symbolId } ?: return
    if (elementIndex !in target.elements.indices) return
    val remaining = target.elements.toMutableList().apply { removeAt(elementIndex) }
    val updated = if (remaining.isEmpty()) {
        state.symbols.filterNot { it.id == symbolId }
    } else {
        val singleGroupId = if (remaining.size == 1) null else remaining.firstNotNullOfOrNull { it.groupId }
        val normalized = if (remaining.size == 1) remaining.map { it.copy(groupId = null) }
        else remaining.map { it.copy(groupId = singleGroupId ?: it.groupId) }
        state.symbols.map { if (it.id == symbolId) it.copy(elements = normalized) else it }
    }
    repository.saveSymbols(updated)
    val msg = if (remaining.isEmpty()) "Deleted empty asset \"${target.name}\"" else "Removed item from \"${target.name}\""
    _uiState.update {
        it.copy(
            symbols = updated,
            pendingAssetUndoSnapshot = state.symbols,
            pendingAssetUndoLabel = msg,
        )
    }
    showStatus(msg)
}

internal fun EditorViewModel.extractElementAsNewSymbolImpl(symbolId: String, elementIndex: Int) {
    val state = _uiState.value
    val target = state.symbols.firstOrNull { it.id == symbolId } ?: return
    val el = target.elements.getOrNull(elementIndex) ?: return
    val nextNum = state.symbols.size + 1
    val base = AssetSignature.describeElement(el).substringBefore(" (").take(14)
    val name = "$base #$nextNum".take(24)
    val extracted = SymbolItem(
        name = name,
        elements = listOf(el.copy(id = UUID.randomUUID().toString(), groupId = null, isLocked = false)),
        folder = target.folder,
    )
    val updated = listOf(extracted) + state.symbols
    repository.saveSymbols(updated)
    _uiState.update { it.copy(symbols = updated) }
    showStatus("Saved \"$name\" as a single asset")
}

internal fun EditorViewModel.insertSymbolImpl(symbol: SymbolItem) {
    if (!symbol.imagePath.isNullOrBlank()) {
        commitMutation(recordUndo = true, historyLabel = "Insert Photo Asset") { p ->
            val photoLayer = LayerData(
                name = symbol.name.take(24),
                frames = List(p.frameCount) { FrameData() },
                staticImagePath = symbol.imagePath,
                trackerTagId = symbol.defaultTrackerTagId,
            )
            p.copy(layers = p.layers + photoLayer)
        }
        _uiState.update {
            it.copy(
                activeLayerIndex = (_uiState.value.project?.layers?.lastIndex ?: 0).coerceAtLeast(0),
                showAssetLibrarySheet = false,
            )
        }
        showStatus("Added \"${symbol.name}\" to canvas")
        return
    }
    if (symbol.isAnimated) {
        val state = _uiState.value
        val project = state.project ?: return
        val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
        if (layer.isLocked) {
            showStatus("Layer \"${layer.name}\" is locked")
            return
        }
        val startFrame = state.currentFrameIndex
        val neededFrames = (startFrame + symbol.frames.size).coerceAtLeast(project.frameCount)
        commitMutation(recordUndo = true, historyLabel = "Insert Animated Asset") { p ->
            val updatedLayers = p.layers.toMutableList()
            val targetLayer = updatedLayers[state.activeLayerIndex]
            val frames = ensureFrameListSize(targetLayer.frames, neededFrames)
            symbol.frames.forEachIndexed { offset, assetFrame ->
                val dstIdx = startFrame + offset
                if (dstIdx in frames.indices) {
                    val existing = frames[dstIdx]
                    val groupId = if (assetFrame.elements.size > 1) "grp_${UUID.randomUUID().toString().take(8)}" else null
                    val freshEls = assetFrame.elements.map { el ->
                        el.copy(
                            id = UUID.randomUUID().toString(),
                            groupId = el.groupId ?: groupId,
                            isLocked = false,
                            trackerTagId = el.trackerTagId ?: symbol.defaultTrackerTagId,
                        )
                    }
                    frames[dstIdx] = existing.copy(
                        elements = existing.elements + freshEls,
                        holdCount = existing.holdCount.coerceAtLeast(assetFrame.holdCount),
                    )
                }
            }
            updatedLayers[state.activeLayerIndex] = targetLayer.copy(frames = frames)
            val bgUpdated = if (!symbol.isTransparentBg && symbol.backgroundColorArgb != null) {
                symbol.backgroundColorArgb
            } else p.backgroundColorArgb
            p.copy(
                layers = updatedLayers,
                frameCount = neededFrames,
                backgroundColorArgb = bgUpdated,
            )
        }
        _uiState.update { it.copy(showAssetLibrarySheet = false) }
        val bgLabel = if (symbol.isTransparentBg) " (transparent)" else ""
        showStatus("Inserted \"${symbol.name}\" (${symbol.frames.size}f)$bgLabel at F${startFrame + 1}")
        return
    }
    val taggedElements = if (!symbol.defaultTrackerTagId.isNullOrBlank()) {
        symbol.elements.map { it.copy(trackerTagId = it.trackerTagId ?: symbol.defaultTrackerTagId) }
    } else symbol.elements
    insertElementsToCanvas(
        elements = taggedElements,
        label = symbol.name,
        closeSheets = true,
        sourceSymbolId = symbol.id,
    )
}

internal fun EditorViewModel.saveAnimationOrCellsAsAssetImpl(
    name: String,
    removeBackground: Boolean,
    selectedCellsOnly: Boolean,
    exportFile: Boolean,
    onExportedFile: (File) -> Unit = {},
) {
    val state = _uiState.value
    val project = state.project ?: return
    val cells = if (selectedCellsOnly) state.selectedTimelineCells else emptySet()
    if (selectedCellsOnly && cells.isEmpty()) {
        showStatus("Select timeline frames first")
        return
    }
    val asset = AssetPackageEngine.buildAssetFromProjectOrCells(
        project = project,
        name = name,
        removeBackground = removeBackground,
        selectedCells = cells,
        folder = "Animations",
    )
    val updated = listOf(asset) + _uiState.value.symbols
    _uiState.update {
        it.copy(
            symbols = updated,
            selectedTimelineCells = if (selectedCellsOnly) emptySet() else it.selectedTimelineCells,
        )
    }
    repository.saveSymbols(updated)

    if (exportFile) {
        val outDir = File(getApplication<Application>().cacheDir, "exported_assets")
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            val exported = withContext(Dispatchers.IO) {
                runCatching {
                    AssetPackageEngine.exportAssetToFile(asset, outDir, removeBackground)
                }.getOrNull()
            }
            _uiState.update { it.copy(isBusy = false) }
            if (exported != null) {
                showStatus("Saved & exported \"${asset.name}\" (${asset.frames.size}f)")
                onExportedFile(exported)
            } else {
                val bgHint = if (removeBackground) "no BG" else "with BG"
                showStatus("Saved \"${asset.name}\" (${asset.frames.size}f · $bgHint), export failed")
            }
        }
        return
    }
    val bgHint = if (removeBackground) "no BG" else "with BG"
    showStatus("Saved \"${asset.name}\" (${asset.frames.size}f · $bgHint) to My Assets")
}

internal fun EditorViewModel.exportSymbolAsPackageImpl(
    symbol: SymbolItem,
    onExportedFile: (File) -> Unit,
) {
    val outDir = File(getApplication<Application>().cacheDir, "exported_assets")
    _uiState.update { it.copy(isBusy = true) }
    viewModelScope.launch {
        val exported = withContext(Dispatchers.IO) {
            runCatching {
                AssetPackageEngine.exportAssetToFile(symbol, outDir, symbol.isTransparentBg)
            }.getOrNull()
        }
        _uiState.update { it.copy(isBusy = false) }
        if (exported != null) {
            showStatus("Exported \"${symbol.name}\" (.weasset.json)")
            onExportedFile(exported)
        } else {
            showStatus("Could not export asset file")
        }
    }
}

internal fun EditorViewModel.importAssetPackageFromUriImpl(uri: Uri) {
    viewModelScope.launch {
        val ctx = getApplication<Application>()
        val imported = withContext(Dispatchers.IO) {
            val imgDir = File(ctx.filesDir, "imported_assets")
            ctx.contentResolver.openInputStream(uri)?.use { stream ->
                AssetPackageEngine.importAssetFromStream(ctx, stream, imgDir, "Imported Asset")
            }
        }
        if (imported != null) {
            val updated = listOf(imported) + _uiState.value.symbols
            _uiState.update { it.copy(symbols = updated) }
            repository.saveSymbols(updated)
            val info = if (imported.isAnimated) "${imported.frames.size}f" else "${imported.elements.size} items"
            showStatus("Imported \"${imported.name}\" ($info) to My Assets")
        } else {
            showStatus("Invalid asset file — choose a .weasset.json export")
        }
    }
}

internal fun EditorViewModel.insertElementsToCanvasImpl(
    elements: List<StrokeElement>,
    label: String,
    closeSheets: Boolean = true,
    sourceSymbolId: String? = null,
) {
    if (elements.isEmpty()) return
    val state = _uiState.value
    val project = state.project ?: return
    val layer = project.layers.getOrNull(state.activeLayerIndex) ?: return
    if (layer.isLocked) {
        showStatus("Layer \"${layer.name}\" is locked")
        return
    }
    val assetGroupId = if (elements.size > 1) "grp_${UUID.randomUUID().toString().take(8)}" else null
    val stamped = elements.map {
        it.copy(
            id = UUID.randomUUID().toString(),
            groupId = assetGroupId,
            isLocked = false,
        )
    }
    commitMutation(recordUndo = true) { p ->
        val updated = p.layers.toMutableList()
        val target = updated[state.activeLayerIndex]
        val frames = ensureFrameListSize(target.frames, p.frameCount)
        val frame = frames[state.currentFrameIndex]
        frames[state.currentFrameIndex] = frame.copy(elements = frame.elements + stamped)
        updated[state.activeLayerIndex] = target.copy(frames = frames)
        p.copy(layers = updated)
    }
    val stampedIds = stamped.map { el -> el.id }.toSet()
    _uiState.update {
        it.copy(
            activeTool = DrawingTool.SELECT,
            selectMode = if (it.selectMode == SelectMode.LAYER) SelectMode.STROKE else it.selectMode,
            selectedElementId = if (stamped.size == 1) stamped.first().id else null,
            selectedElementIds = if (stamped.size > 1) stampedIds else emptySet(),
            lastLinkedAssetId = sourceSymbolId,
            lastLinkedSelectionIds = if (sourceSymbolId != null) stampedIds else emptySet(),
            showSymbolDialog = if (closeSheets) false else it.showSymbolDialog,
            showAssetLibrarySheet = if (closeSheets) false else it.showAssetLibrarySheet,
        )
    }
    showStatus(
        if (stamped.size > 1) "Inserted \"$label\" (grouped — drag to move)"
        else "Inserted \"$label\""
    )
}

internal fun EditorViewModel.deleteSymbolImpl(symbolId: String) {
    val prev = _uiState.value.symbols
    val removed = prev.firstOrNull { it.id == symbolId } ?: return
    val updated = prev.filterNot { it.id == symbolId }
    repository.saveSymbols(updated)
    val msg = "Deleted \"${removed.name}\""
    _uiState.update {
        it.copy(
            symbols = updated,
            pendingAssetUndoSnapshot = prev,
            pendingAssetUndoLabel = msg,
        )
    }
    showStatus(msg)
}

internal fun EditorViewModel.undoLastAssetMutationImpl() {
    val snapshot = _uiState.value.pendingAssetUndoSnapshot ?: return
    repository.saveSymbols(snapshot)
    _uiState.update {
        it.copy(
            symbols = snapshot,
            pendingAssetUndoSnapshot = null,
            pendingAssetUndoLabel = null,
        )
    }
    showStatus("Restored asset")
}

internal fun EditorViewModel.clearPendingAssetUndoImpl() {
    _uiState.update {
        it.copy(
            pendingAssetUndoSnapshot = null,
            pendingAssetUndoLabel = null,
        )
    }
}

internal fun EditorViewModel.togglePinSymbolImpl(symbolId: String) {
    val target = _uiState.value.symbols.firstOrNull { it.id == symbolId } ?: return
    val nextPinned = !target.isPinned
    val updated = _uiState.value.symbols.map {
        if (it.id == symbolId) it.copy(isPinned = nextPinned) else it
    }
    repository.saveSymbols(updated)
    _uiState.update { it.copy(symbols = updated) }
    showStatus(if (nextPinned) "Pinned \"${target.name}\"" else "Unpinned \"${target.name}\"")
}

internal fun EditorViewModel.mergeSelectedSymbolsImpl(symbolIds: Set<String>, name: String, folder: String = "") {
    val state = _uiState.value
    val toMerge = state.symbols.filter { it.id in symbolIds }
    val merged = AssetSignature.mergeSymbols(toMerge, name, folder) ?: run {
        showStatus("Select at least 2 assets to merge")
        return
    }
    val updated = listOf(merged) + state.symbols
    repository.saveSymbols(updated)
    _uiState.update { it.copy(symbols = updated) }
    showStatus("Merged ${toMerge.size} assets into \"${merged.name}\"")
}

internal fun EditorViewModel.renameSymbolImpl(symbolId: String, newName: String) {
    val clean = newName.trim().ifBlank { return }.take(28)
    val updated = _uiState.value.symbols.map { if (it.id == symbolId) it.copy(name = clean) else it }
    repository.saveSymbols(updated)
    _uiState.update { it.copy(symbols = updated) }
    showStatus("Renamed asset to \"$clean\"")
}

internal fun EditorViewModel.updateSymbolFolderImpl(symbolId: String, folder: String) {
    val clean = folder.trim().take(24)
    val updated = _uiState.value.symbols.map { if (it.id == symbolId) it.copy(folder = clean) else it }
    repository.saveSymbols(updated)
    _uiState.update { it.copy(symbols = updated) }
    showStatus(if (clean.isEmpty()) "Removed folder tag" else "Moved to \"$clean\"")
}

internal fun EditorViewModel.updateSymbolTrackerTagImpl(symbolId: String, tagId: String?) {
    val updated = _uiState.value.symbols.map {
        if (it.id == symbolId) it.copy(defaultTrackerTagId = tagId) else it
    }
    repository.saveSymbols(updated)
    _uiState.update { it.copy(symbols = updated) }
    val tagName = tagId?.let { id -> _uiState.value.project?.trackerTags?.firstOrNull { it.id == id }?.name }
    showStatus(if (tagName != null) "Asset auto-tagged \"$tagName\"" else "Asset tag cleared")
}

internal fun EditorViewModel.duplicateSymbolImpl(symbol: SymbolItem) {
    val copy = symbol.copy(
        id = UUID.randomUUID().toString(),
        name = "${symbol.name.take(20)} Copy",
        elements = symbol.elements.map { it.copy(id = UUID.randomUUID().toString()) },
        createdAt = System.currentTimeMillis(),
    )
    val updated = listOf(copy) + _uiState.value.symbols
    repository.saveSymbols(updated)
    _uiState.update { it.copy(symbols = updated) }
    showStatus("Duplicated \"${symbol.name}\"")
}

internal fun EditorViewModel.exportSymbolAsPngImpl(symbol: SymbolItem) {
    val ctx = getApplication<Application>()
    viewModelScope.launch(Dispatchers.IO) {
        runCatching {
            val size = 512
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val layer = LayerData(name = symbol.name, frames = listOf(FrameData(elements = symbol.elements)))
            CanvasRenderer.drawLayerFrame(
                canvas = canvas,
                layer = layer,
                frameIndex = 0,
                width = size.toFloat(),
                height = size.toFloat(),
                tintColorArgb = null,
                alphaMultiplier = 1f,
            )
            val safeName = symbol.name.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "asset" }
            val outFile = File(repository.exportsDir, "${safeName}_${System.currentTimeMillis()}.png")
            FileOutputStream(outFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bmp.recycle()
            val uri = FileProvider.getUriForFile(
                ctx,
                "${ctx.packageName}.fileprovider",
                outFile,
            )
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(share, "Share ${symbol.name} PNG").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            withContext(Dispatchers.Main) {
                ctx.startActivity(chooser)
                showStatus("Exported \"${symbol.name}\" as PNG")
            }
        }.onFailure {
            withContext(Dispatchers.Main) { showStatus("Could not export PNG") }
        }
    }
}
