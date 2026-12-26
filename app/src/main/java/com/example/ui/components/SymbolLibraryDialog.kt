package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LibraryAdd
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.FrameData
import com.example.data.model.LayerData
import com.example.data.model.StrokeElement
import com.example.data.model.SymbolItem
import com.example.engine.CanvasRenderer
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary

@Composable
fun SymbolLibraryDialog(
    symbols: List<SymbolItem>,
    hasSelection: Boolean,
    onSaveSymbol: (String) -> Unit,
    onInsertSymbol: (SymbolItem) -> Unit,
    onInsertSingleElement: (StrokeElement, String) -> Unit = { _, _ -> },
    onReorderSymbolElement: (String, Int, Int) -> Unit = { _, _, _ -> },
    onRemoveSymbolElement: (String, Int) -> Unit = { _, _ -> },
    onExtractSymbolElement: (String, Int) -> Unit = { _, _ -> },
    onDeleteSymbol: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var nameInput by remember { mutableStateOf("") }
    var inspectTargetId by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .studioDialogWidth(maxWidth = 640.dp, horizontalPadding = 16.dp)
                .padding(vertical = 20.dp),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryAdd,
                            contentDescription = null,
                            tint = BrandPink,
                        )
                        Text(
                            text = "Pose & Prop Library",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Save current selection / frame as reusable symbol
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it.take(24) },
                        placeholder = {
                            Text(
                                text = if (hasSelection) "Name selected pose..." else "Name frame prop...",
                                color = TextSecondary,
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("symbol_name_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = BrandPink,
                            unfocusedBorderColor = StudioOutline,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                        ),
                    )
                    Button(
                        onClick = {
                            onSaveSymbol(nameInput)
                            nameInput = ""
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandPink),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(52.dp).testTag("save_symbol_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Save")
                    }
                }

                if (symbols.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = StudioSurfaceHigh,
                        border = BorderStroke(1.dp, StudioOutline),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "No saved poses or props yet",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Draw a hand, expression, or prop, then save it here to stamp onto any frame or project.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(118.dp),
                        modifier = Modifier.fillMaxWidth().height(300.dp),
                        contentPadding = PaddingValues(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(symbols, key = { it.id }) { sym ->
                            SymbolGridCard(
                                symbol = sym,
                                onInsert = { onInsertSymbol(sym) },
                                onViewContents = { inspectTargetId = sym.id },
                                onDelete = { onDeleteSymbol(sym.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    val liveInspectTarget = inspectTargetId?.let { id -> symbols.firstOrNull { it.id == id } }
    if (liveInspectTarget != null) {
        AssetContentsDialog(
            symbol = liveInspectTarget,
            onInsertAll = {
                inspectTargetId = null
                onInsertSymbol(liveInspectTarget)
            },
            onInsertSingle = { el, label ->
                inspectTargetId = null
                onInsertSingleElement(el, label)
            },
            onMoveUp = { idx -> onReorderSymbolElement(liveInspectTarget.id, idx, idx - 1) },
            onMoveDown = { idx -> onReorderSymbolElement(liveInspectTarget.id, idx, idx + 1) },
            onExtractSingle = { idx -> onExtractSymbolElement(liveInspectTarget.id, idx) },
            onRemoveSingle = { idx -> onRemoveSymbolElement(liveInspectTarget.id, idx) },
            onDismiss = { inspectTargetId = null },
        )
    }
}

@Composable
private fun SymbolGridCard(
    symbol: SymbolItem,
    onInsert: () -> Unit,
    onViewContents: () -> Unit,
    onDelete: () -> Unit,
) {
    val itemCount = symbol.elements.size
    val isStack = itemCount > 1

    val frontCard: @Composable (Modifier) -> Unit = { cardMod ->
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = StudioSurfaceHigh,
            border = BorderStroke(
                width = if (isStack) 1.5.dp else 1.dp,
                color = if (isStack) OnionPrevBlue.copy(alpha = 0.72f) else StudioOutline,
            ),
            modifier = cardMod
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onInsert)
                .testTag("symbol_card_${symbol.id}"),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(start = if (isStack) 9.dp else 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White),
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val tempLayer = LayerData(
                                name = "Sym",
                                frames = listOf(FrameData(elements = symbol.elements)),
                            )
                            drawIntoCanvas { canvas ->
                                CanvasRenderer.drawLayerFrame(
                                    canvas = canvas.nativeCanvas,
                                    layer = tempLayer,
                                    frameIndex = 0,
                                    width = size.width,
                                    height = size.height,
                                    tintColorArgb = null,
                                    alphaMultiplier = 1f,
                                )
                            }
                        }
                        if (isStack) {
                            Surface(
                                color = StudioSurface.copy(alpha = 0.90f),
                                border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(7.dp),
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                        contentDescription = null,
                                        tint = OnionPrevBlue,
                                        modifier = Modifier.size(10.dp),
                                    )
                                    Text(
                                        text = "$itemCount",
                                        fontSize = 9.sp,
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        color = OnionPrevBlue,
                                    )
                                }
                            }
                            IconButton(
                                onClick = onViewContents,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .testTag("symbol_view_contents_${symbol.id}"),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(StudioSurface.copy(alpha = 0.90f))
                                        .border(1.dp, OnionPrevBlue, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Visibility,
                                        contentDescription = "View items inside ${symbol.name}",
                                        tint = OnionPrevBlue,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = symbol.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete symbol",
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                if (isStack) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .fillMaxHeight()
                            .width(4.dp)
                            .background(OnionPrevBlue.copy(alpha = 0.78f)),
                    )
                }
            }
        }
    }

    if (isStack) {
        Box {
            if (itemCount >= 3) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF1A1C28),
                    border = BorderStroke(1.dp, StudioOutline.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .matchParentSize()
                        .padding(start = 7.dp, top = 7.dp),
                ) {}
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF232636),
                border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.42f)),
                modifier = Modifier
                    .matchParentSize()
                    .padding(
                        start = 3.5.dp,
                        top = 3.5.dp,
                        end = if (itemCount >= 3) 3.5.dp else 0.dp,
                        bottom = if (itemCount >= 3) 3.5.dp else 0.dp,
                    ),
            ) {}
            frontCard(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        end = if (itemCount >= 3) 7.dp else 3.5.dp,
                        bottom = if (itemCount >= 3) 7.dp else 3.5.dp,
                    ),
            )
        }
    } else {
        frontCard(Modifier.fillMaxWidth())
    }
}
