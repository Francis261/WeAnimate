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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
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

                    AnimatedContent(
                        targetState = activeProjectId,
                        transitionSpec = {
                            if (targetState != null) {
                                (slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(200))) togetherWith
                                    (slideOutHorizontally(tween(220)) { -it / 4 } + fadeOut(tween(180)))
                            } else {
                                (slideInHorizontally(tween(220)) { -it / 4 } + fadeIn(tween(180))) togetherWith
                                    (slideOutHorizontally(tween(240)) { it / 3 } + fadeOut(tween(200)))
                            }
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
                }
            }
        }
    }
}
