package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.KeyframeEasing
import com.example.engine.SceneSequenceEngine
import com.example.ui.theme.BrandPink
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary

/**
 * Interactive visual easing curve graph showing how motion accelerates between
 * consecutive keyframes, with a live animated playhead dot demonstrating timing.
 */
@Composable
fun KeyframeCurveEditor(
    easing: KeyframeEasing,
    onSelectEasing: (KeyframeEasing) -> Unit,
    modifier: Modifier = Modifier,
    graphHeightDp: Int = 92,
) {
    val infinite = rememberInfiniteTransition(label = "easing_dot")
    val animT by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "easing_t",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Easing Curve",
                color = TextSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = when (easing) {
                    KeyframeEasing.LINEAR -> "Constant speed"
                    KeyframeEasing.SMOOTH -> "Ease in & out"
                    KeyframeEasing.BOUNCE -> "Elastic landing"
                    KeyframeEasing.HOLD -> "Step pose hold"
                },
                color = Color(0xFFFFD166),
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = StudioSurfaceHigh,
            border = BorderStroke(1.dp, StudioOutline),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(graphHeightDp.dp)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                val w = size.width
                val h = size.height
                val gridColor = Color.White.copy(alpha = 0.08f)

                // Grid lines
                for (i in 0..4) {
                    val x = w * (i / 4f)
                    val y = h * (i / 4f)
                    drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                }

                // Linear reference diagonal
                drawLine(
                    color = Color.White.copy(alpha = 0.14f),
                    start = Offset(0f, h),
                    end = Offset(w, 0f),
                    strokeWidth = 1.5f,
                )

                // Evaluated curve path
                val path = Path()
                val steps = 40
                for (i in 0..steps) {
                    val t = i / steps.toFloat()
                    val v = SceneSequenceEngine.evaluateEasing(easing, t).coerceIn(-0.08f, 1.08f)
                    val px = t * w
                    val py = h - v * h
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                drawPath(
                    path = path,
                    color = BrandPink,
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )

                // Animated curve dot + vertical output rail dot
                val easedV = SceneSequenceEngine.evaluateEasing(easing, animT).coerceIn(-0.08f, 1.08f)
                val dotPos = Offset(animT * w, h - easedV * h)
                drawCircle(color = Color(0xFFFFD166).copy(alpha = 0.35f), radius = 12f, center = dotPos)
                drawCircle(color = Color(0xFFFFD166), radius = 6f, center = dotPos)

                // Vertical output indicator showing the actual eased motion progress
                drawLine(
                    color = OnionPrevBlue.copy(alpha = 0.35f),
                    start = Offset(w + 6f, h),
                    end = Offset(w + 6f, 0f),
                    strokeWidth = 3f,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = OnionPrevBlue,
                    radius = 5.5f,
                    center = Offset(w + 6f, h - easedV * h),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            KeyframeEasing.entries.forEach { curve ->
                val active = easing == curve
                Surface(
                    onClick = { onSelectEasing(curve) },
                    shape = RoundedCornerShape(9.dp),
                    color = if (active) Color(0xFFFFD166).copy(alpha = 0.22f) else StudioSurfaceHigh,
                    border = BorderStroke(1.dp, if (active) Color(0xFFFFD166) else StudioOutline),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(9.dp)),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = curve.label,
                            color = if (active) Color(0xFFFFD166) else TextSecondary,
                            fontSize = 11.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}
