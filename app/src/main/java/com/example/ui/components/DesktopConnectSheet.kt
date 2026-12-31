package com.example.ui.components

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.desktop.DesktopSecurityManager
import com.example.desktop.DesktopServerState
import com.example.desktop.DesktopServerStatus
import com.example.desktop.DesktopSessionInfo
import com.example.ui.theme.BrandPink
import com.example.ui.theme.BrandPinkSoft
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.OnionPrevBlue
import com.example.ui.theme.StudioError
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioOutlineSubtle
import com.example.ui.theme.StudioSuccess
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.StudioWarning
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@Composable
fun DesktopConnectDialog(
    status: DesktopServerStatus,
    qrBitmap: Bitmap?,
    onStartStop: () -> Unit,
    onRegenerateCode: () -> Unit,
    onRevokeSession: (String) -> Unit,
    onDisconnectAll: () -> Unit,
    onToggleBackgroundHosting: (Boolean) -> Unit,
    onToggleTls: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* Hosting continues regardless of notification permission */ }
    val requestNotifIfNeeded = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    val isRunning = status.state == DesktopServerState.RUNNING
    val activeSessions = status.sessions.filter { !it.revoked }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp)
                .widthIn(max = 520.dp),
            shape = RoundedCornerShape(22.dp),
            color = StudioSurface,
            border = BorderStroke(1.dp, StudioOutline),
            tonalElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isRunning) StudioSuccess.copy(alpha = 0.16f)
                                    else BrandPink.copy(alpha = 0.15f)
                                )
                                .border(
                                    1.dp,
                                    if (isRunning) StudioSuccess.copy(alpha = 0.5f)
                                    else BrandPink.copy(alpha = 0.45f),
                                    RoundedCornerShape(12.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Computer,
                                contentDescription = null,
                                tint = if (isRunning) StudioSuccess else BrandPinkSoft,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.desktop_connect_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary,
                            )
                            Text(
                                text = stringResource(R.string.desktop_connect_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 2,
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("desktop_connect_close_button"),
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close Desktop Connect",
                            tint = TextSecondary,
                        )
                    }
                }

                // Live Server Status Row
                val (badgeLabel, badgeColor) = when (status.state) {
                    DesktopServerState.RUNNING -> "Live · ${status.activeSocketCount} connected" to StudioSuccess
                    DesktopServerState.STARTING -> "Starting…" to StudioWarning
                    DesktopServerState.ERROR -> "Unavailable" to StudioError
                    DesktopServerState.STOPPED -> "Stopped" to TextTertiary
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutlineSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(badgeColor),
                            )
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = badgeColor,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        if (!status.interfaceName.isNullOrBlank() && isRunning) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Wifi,
                                    contentDescription = null,
                                    tint = OnionPrevBlue,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = status.interfaceName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    fontFamily = MonoFontFamily,
                                )
                            }
                        }
                    }
                }

                // Primary Start / Stop CTA
                Button(
                    onClick = {
                        if (!isRunning && status.keepAliveInBackground) {
                            requestNotifIfNeeded()
                        }
                        onStartStop()
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRunning) StudioError else BrandPink,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("desktop_connect_toggle_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PowerSettingsNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (isRunning) R.string.desktop_connect_stop
                            else R.string.desktop_connect_start
                        ),
                        fontWeight = FontWeight.Bold,
                    )
                }

                // Error Banner
                if (!status.errorMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StudioError.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, StudioError.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = status.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFB4B6),
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                // Active Connection Details (URL, QR Code, Pairing Code)
                if (isRunning && !status.url.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = StudioSurfaceHigh,
                        border = BorderStroke(1.dp, StudioOutline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (qrBitmap != null) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Color.White,
                                ) {
                                    Image(
                                        bitmap = qrBitmap.asImageBitmap(),
                                        contentDescription = stringResource(R.string.desktop_connect_qr_desc),
                                        modifier = Modifier
                                            .size(184.dp)
                                            .padding(8.dp),
                                    )
                                }
                            }

                            Text(
                                text = "Open on any desktop browser on the same Wi-Fi:",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = StudioSurface,
                                border = BorderStroke(1.dp, StudioOutlineSubtle),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = status.url,
                                        fontFamily = MonoFontFamily,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = OnionPrevBlue,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = {
                                            copyToClipboard(context, "WeAnimate Desktop URL", status.url)
                                            Toast.makeText(context, "Copied URL", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.testTag("desktop_connect_copy_url"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.ContentCopy,
                                            contentDescription = stringResource(R.string.desktop_connect_copy_url),
                                            tint = TextPrimary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }

                            // Pairing Code row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(
                                        text = "PAIRING CODE",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextTertiary,
                                        letterSpacing = 0.8.sp,
                                    )
                                    Text(
                                        text = DesktopSecurityManager.formatPairingCodeForDisplay(status.pairingCode),
                                        fontFamily = MonoFontFamily,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TextPrimary,
                                        letterSpacing = 1.6.sp,
                                    )
                                }
                                OutlinedButton(
                                    onClick = onRegenerateCode,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, StudioOutline),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("desktop_connect_new_code"),
                                ) {
                                    Icon(
                                        Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = TextPrimary,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        stringResource(R.string.desktop_connect_new_code),
                                        color = TextPrimary,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }
                    }
                }

                // Connected Devices List
                if (activeSessions.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "CONNECTED DESKTOPS (${activeSessions.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary,
                                fontWeight = FontWeight.Bold,
                            )
                            TextButton(
                                onClick = onDisconnectAll,
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("desktop_connect_disconnect_all"),
                            ) {
                                Text(
                                    stringResource(R.string.desktop_connect_disconnect_all),
                                    color = StudioError,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                        activeSessions.forEach { sess ->
                            ConnectedSessionRow(
                                session = sess,
                                onRevoke = { onRevokeSession(sess.sessionId) },
                            )
                        }
                    }
                }

                // Hosting & Privacy Options
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = StudioSurfaceHigh,
                    border = BorderStroke(1.dp, StudioOutlineSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Keep hosting in background",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = "Shows a persistent notification with Stop control.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextTertiary,
                                )
                            }
                            Switch(
                                checked = status.keepAliveInBackground,
                                onCheckedChange = { enabled ->
                                    if (enabled) requestNotifIfNeeded()
                                    onToggleBackgroundHosting(enabled)
                                },
                                modifier = Modifier.testTag("desktop_connect_bg_toggle"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    text = "Encrypt with local HTTPS (self-signed)",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = if (status.tlsEnabled) {
                                        val fp = status.tlsCertFingerprint
                                        if (!fp.isNullOrBlank()) "Browser warns once · Cert $fp"
                                        else "TLS enabled · browser asks to trust once."
                                    } else {
                                        "Recommended on shared Wi-Fi networks."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (status.tlsEnabled) OnionPrevBlue else TextTertiary,
                                    fontFamily = if (status.tlsEnabled && !status.tlsCertFingerprint.isNullOrBlank()) MonoFontFamily else null,
                                )
                            }
                            Switch(
                                checked = status.tlsEnabled,
                                onCheckedChange = onToggleTls,
                                modifier = Modifier.testTag("desktop_connect_tls_toggle"),
                            )
                        }
                    }
                }

                // Security Summary Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = OnionPrevBlue.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, OnionPrevBlue.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = OnionPrevBlue,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Local Wi-Fi only with one-time rotating pairing codes, revocable session tokens, idle timeouts, and rate limiting. Your API keys never leave this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            lineHeight = 16.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectedSessionRow(
    session: DesktopSessionInfo,
    onRevoke: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurfaceHigh,
        border = BorderStroke(1.dp, StudioOutlineSubtle),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = session.deviceLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val liveLabel = if (session.activeConnections > 0) "Active" else "Idle"
                Text(
                    text = "${session.remoteAddress} · $liveLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (session.activeConnections > 0) StudioSuccess else TextSecondary,
                    fontFamily = MonoFontFamily,
                )
            }
            IconButton(
                onClick = onRevoke,
                modifier = Modifier.testTag("desktop_revoke_${session.sessionId}"),
            ) {
                Icon(
                    Icons.Rounded.LinkOff,
                    contentDescription = "Disconnect ${session.deviceLabel}",
                    tint = StudioError,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}
