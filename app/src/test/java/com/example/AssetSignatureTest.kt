package com.example

import com.example.data.model.BrushStyle
import com.example.data.model.NormalizedPoint
import com.example.data.model.ShapeKind
import com.example.data.model.StrokeElement
import com.example.engine.AssetSignature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssetSignatureTest {

    private fun sampleBall() = listOf(
        StrokeElement(
            id = "a",
            groupId = "grp_1",
            points = listOf(NormalizedPoint(0.4f, 0.3f), NormalizedPoint(0.6f, 0.5f)),
            colorArgb = 0xFFFF2D6B,
            shapeKind = ShapeKind.OVAL,
            shapeFilled = true,
        ),
        StrokeElement(
            id = "b",
            groupId = "grp_1",
            points = listOf(NormalizedPoint(0.45f, 0.35f), NormalizedPoint(0.48f, 0.38f)),
            colorArgb = 0xFFFFFFFF,
            strokeWidthNorm = 0.015f,
            brushStyle = BrushStyle.PEN,
        ),
    )

    @Test
    fun identicalContentIgnoresIdGroupIdAndLockState() {
        val original = sampleBall()
        val copy = original.mapIndexed { idx, el ->
            el.copy(
                id = "copy_$idx",
                groupId = "grp_other",
                isLocked = true,
            )
        }
        assertEquals(AssetSignature.compute(original), AssetSignature.compute(copy))
        assertTrue(AssetSignature.isAlreadySaved(copy, listOf(original)))
    }

    @Test
    fun anyVisualOrOrderChangeInvalidatesSavedMatch() {
        val original = sampleBall()
        val saved = listOf(original)

        val recolored = original.mapIndexed { idx, el -> if (idx == 0) el.copy(colorArgb = 0xFF00AAFF) else el }
        assertFalse(AssetSignature.isAlreadySaved(recolored, saved))

        val resizedWidth = original.mapIndexed { idx, el -> if (idx == 1) el.copy(strokeWidthNorm = 0.03f) else el }
        assertFalse(AssetSignature.isAlreadySaved(resizedWidth, saved))

        val uniformlyMoved = original.map { el ->
            el.copy(points = el.points.map { it.copy(x = it.x + 0.12f, y = it.y - 0.08f) })
        }
        assertTrue(
            "Uniformly dragging an already-saved asset should keep it matching",
            AssetSignature.isAlreadySaved(uniformlyMoved, saved),
        )

        val shiftedInnerItem = original.mapIndexed { idx, el ->
            if (idx == 1) el.copy(points = el.points.map { it.copy(x = it.x + 0.05f) }) else el
        }
        assertFalse(AssetSignature.isAlreadySaved(shiftedInnerItem, saved))

        val scaled = original.map { el ->
            el.copy(points = el.points.map { it.copy(x = it.x * 1.25f, y = it.y * 1.25f) })
        }
        assertFalse(AssetSignature.isAlreadySaved(scaled, saved))

        val reordered = original.reversed()
        assertNotEquals(AssetSignature.compute(original), AssetSignature.compute(reordered))
        assertFalse(AssetSignature.isAlreadySaved(reordered, saved))

        val singleOnly = listOf(original.first())
        assertFalse(AssetSignature.isAlreadySaved(singleOnly, saved))

        assertFalse(AssetSignature.isAlreadySaved(original, emptyList()))
    }

    @Test
    fun filterMyAssetsSupportsSearchFolderAndStackFilter() {
        val single = com.example.data.model.SymbolItem(
            name = "Star Prop",
            elements = listOf(sampleBall().first()),
            folder = "Props",
        )
        val stacked = com.example.data.model.SymbolItem(
            name = "Hero Ball",
            elements = sampleBall(),
            folder = "FX",
        )
        val all = listOf(single, stacked)

        assertEquals(2, AssetSignature.filterMyAssets(all, "", null, com.example.engine.MyAssetFilter.ALL).size)
        assertEquals(listOf(single), AssetSignature.filterMyAssets(all, "", null, com.example.engine.MyAssetFilter.SINGLE))
        assertEquals(listOf(stacked), AssetSignature.filterMyAssets(all, "", null, com.example.engine.MyAssetFilter.STACKED))
        assertEquals(listOf(single), AssetSignature.filterMyAssets(all, "star", null, com.example.engine.MyAssetFilter.ALL))
        assertEquals(listOf(stacked), AssetSignature.filterMyAssets(all, "pen", null, com.example.engine.MyAssetFilter.ALL))
        assertEquals(listOf(stacked), AssetSignature.filterMyAssets(all, "", "FX", com.example.engine.MyAssetFilter.ALL))
    }

    @Test
    fun describeElementProducesFriendlyLabels() {
        val ball = sampleBall()
        assertEquals("Circle (Filled)", AssetSignature.describeElement(ball[0]))
        assertEquals("Pen Stroke", AssetSignature.describeElement(ball[1]))

        val textEl = StrokeElement(textContent = "Boing!", colorArgb = 0xFFFFD166)
        assertEquals("Text \"Boing!\"", AssetSignature.describeElement(textEl))
        assertTrue(AssetSignature.describeElementMeta(textEl).contains("#FFD166"))
    }

    @Test
    fun pinnedAssetsFilterAndSortFirst() {
        val regular = com.example.data.model.SymbolItem(
            name = "Regular",
            elements = listOf(sampleBall().first()),
            isPinned = false,
        )
        val pinned = com.example.data.model.SymbolItem(
            name = "Pinned Hero",
            elements = sampleBall(),
            isPinned = true,
        )
        val all = listOf(regular, pinned)

        val sortedAll = AssetSignature.filterMyAssets(all, "", null, com.example.engine.MyAssetFilter.ALL)
        assertEquals(listOf(pinned, regular), sortedAll)

        val onlyPinned = AssetSignature.filterMyAssets(all, "", null, com.example.engine.MyAssetFilter.PINNED)
        assertEquals(listOf(pinned), onlyPinned)
    }

    @Test
    fun mergeSymbolsCombinesTwoOrMoreAssetsIntoSharedGroup() {
        val a = com.example.data.model.SymbolItem(name = "A", elements = listOf(sampleBall()[0]))
        val b = com.example.data.model.SymbolItem(name = "B", elements = listOf(sampleBall()[1]))

        assertEquals(null, AssetSignature.mergeSymbols(emptyList(), "Empty"))
        assertEquals(null, AssetSignature.mergeSymbols(listOf(a), "Single"))

        val merged = AssetSignature.mergeSymbols(listOf(a, b), "  Combined Prop  ", "Props")
        assertTrue(merged != null)
        merged!!
        assertEquals("Combined Prop", merged.name)
        assertEquals("Props", merged.folder)
        assertEquals(2, merged.elements.size)
        val groupIds = merged.elements.map { it.groupId }.toSet()
        assertEquals("Merged elements must share one non-null groupId", 1, groupIds.size)
        assertTrue(!groupIds.first().isNullOrBlank())
        assertEquals(2, merged.elements.map { it.id }.toSet().size)
    }
}
