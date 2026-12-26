package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cloud.CloudSyncStatus
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextSecondary

/**
 * Compact header status chip displaying local/cloud save status and media warnings.
 * Tapping opens the Cloud Backup sheet.
 */
@Composable
fun CloudSyncBadge(
    status: CloudSyncStatus,
    missingMediaCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (icon, label, tint) = when (status) {
        CloudSyncStatus.SYNCED -> Triple(Icons.Rounded.CloudDone, "Synced", SnapGuideColor)
        CloudSyncStatus.SYNCING -> Triple(Icons.Rounded.CloudSync, "Sync…", OnionPrevBlue)
        CloudSyncStatus.MEDIA_WARNING -> Triple(Icons.Rounded.WarningAmber, "Media!$missingMediaCount", TrimAccentAmber)
        CloudSyncStatus.ERROR -> Triple(Icons.Rounded.CloudOff, "Sync!", StudioError)
        CloudSyncStatus.LOCAL_ONLY -> Triple(Icons.Rounded.CloudOff, "Local", TextSecondary)
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (status == CloudSyncStatus.LOCAL_ONLY) StudioSurfaceHigh else tint.copy(alpha = 0.16f),
        border = BorderStroke(0.75.dp, if (status == CloudSyncStatus.LOCAL_ONLY) StudioOutlineSubtle else tint.copy(alpha = 0.7f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("editor_cloud_sync_badge"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        ) {
            Icon(icon, contentDescription = "Cloud backup status: $label", tint = tint, modifier = Modifier.size(12.dp))
            Text(
                text = label,
                color = tint,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
        }
    }
}
