package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.LaunchedEffect
import com.example.ai.configureAppCheck
import com.example.engine.TextStudioEngine
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.StudioBlack
import com.example.ui.theme.WeAnimateTheme
import com.example.viewmodel.EditorViewModel
import com.example.viewmodel.HomeViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure App Check with launch intent before any Compose UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)
        TextStudioEngine.initFonts(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            WeAnimateTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = StudioBlack,
                ) {
                    val homeViewModel: HomeViewModel = viewModel()
                    val editorViewModel: EditorViewModel = viewModel()
                    var activeProjectId by rememberSaveable { mutableStateOf<String?>(null) }
                    val desktopStatus by com.example.desktop.DesktopConnectManager.status
                        .collectAsStateWithLifecycle()
                    val desktopQr by com.example.desktop.DesktopConnectManager.qrBitmap
                        .collectAsStateWithLifecycle()
                    val showDesktopSheet by com.example.desktop.DesktopConnectManager.showSheet
                        .collectAsStateWithLifecycle()

                    LaunchedEffect(editorViewModel) {
                        com.example.desktop.DesktopConnectManager.init(
                            context = this@MainActivity,
                            editorViewModel = editorViewModel,
                            onOpenProject = { id ->
                                editorViewModel.openProject(id)
                                activeProjectId = id
                            },
                        )
                    }

                    AnimatedContent(
                        targetState = activeProjectId,
                        transitionSpec = {
                            fadeIn(tween(140)) togetherWith fadeOut(tween(90))
                        },
                        label = "studio_navigation",
                    ) { projectId ->
                        if (projectId == null) {
                            HomeScreen(
                                viewModel = homeViewModel,
                                onOpenProject = { id ->
                                    editorViewModel.openProject(id)
                                    activeProjectId = id
                                },
                            )
                        } else {
                            EditorScreen(
                                viewModel = editorViewModel,
                                onBack = { activeProjectId = null },
                            )
                        }
                    }

                    if (showDesktopSheet) {
                        com.example.ui.components.DesktopConnectDialog(
                            status = desktopStatus,
                            qrBitmap = desktopQr,
                            onStartStop = { com.example.desktop.DesktopConnectManager.toggleServer() },
                            onRegenerateCode = { com.example.desktop.DesktopConnectManager.regeneratePairingCode() },
                            onRevokeSession = { sid -> com.example.desktop.DesktopConnectManager.revokeSession(sid) },
                            onDisconnectAll = { com.example.desktop.DesktopConnectManager.disconnectAll() },
                            onToggleBackgroundHosting = { enabled ->
                                com.example.desktop.DesktopConnectManager.setKeepAliveInBackground(enabled)
                            },
                            onToggleTls = { enabled ->
                                com.example.desktop.DesktopConnectManager.setTlsEnabled(enabled)
                            },
                            onSetPublicUrl = { rawUrl ->
                                com.example.desktop.DesktopConnectManager.setPublicBaseUrl(rawUrl)
                            },
                            onDismiss = { com.example.desktop.DesktopConnectManager.setShowSheet(false) },
                        )
                    }
                }
            }
        }
    }
}
