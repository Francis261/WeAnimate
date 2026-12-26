package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

data class StudioHubAction(
    val label: String,
    val icon: ImageVector,
    val accent: Color = BrandPink,
    val active: Boolean = false,
    val testTag: String,
    val onClick: () -> Unit,
)

data class StudioHubSection(
    val title: String,
    val actions: List<StudioHubAction>,
)

/**
 * Categorized 2-column pro tool hub displayed in the wide-screen right sidebar's Studio tab,
 * keeping every dialog, FX pass, audio tool, and overlay one tap away without bottom-bar clutter.
 */
@Composable
fun WideStudioHubPanel(
    sections: List<StudioHubSection>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        sections.forEachIndexed { sectionIndex, section ->
            if (sectionIndex > 0) {
                HorizontalDivider(color = StudioOutline.copy(alpha = 0.6f))
            }
            Text(
                text = section.title.uppercase(),
                color = TextSecondary,
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                section.actions.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        pair.forEach { action ->
                            StudioHubTile(
                                action = action,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioHubTile(
    action: StudioHubAction,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = action.onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (action.active) action.accent.copy(alpha = 0.2f) else StudioSurfaceHigh,
        border = BorderStroke(
            width = 1.dp,
            color = if (action.active) action.accent else StudioOutline,
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag(action.testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = action.icon,
                contentDescription = action.label,
                tint = if (action.active) action.accent else action.accent.copy(alpha = 0.9f),
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = action.label,
                color = if (action.active) Color.White else TextPrimary,
                fontSize = 11.sp,
                fontWeight = if (action.active) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
