package com.example.personaldiary

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.example.personaldiary.ui.DiaryApp
import androidx.core.view.WindowCompat
import com.example.personaldiary.ui.AuthGate

class MainActivity : FragmentActivity() {
    private val diaryViewModel: DiaryViewModel by viewModels {
        DiaryViewModel.factory(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val primary = Color(0xFFFF8C00)
            val colorScheme = if (isSystemInDarkTheme()) {
                darkColorScheme(
                    primary = primary,
                    primaryContainer = primary.copy(alpha = 0.85f)
                )
            } else {
                lightColorScheme(
                    primary = primary,
                    primaryContainer = primary.copy(alpha = 0.90f)
                )
            }

            MaterialTheme(colorScheme = colorScheme) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    val statusBarColor = MaterialTheme.colorScheme.primary
                    val window = this.window
                    SideEffect {
                        window.statusBarColor = statusBarColor.toArgb()
                        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                        insetsController.isAppearanceLightStatusBars = statusBarColor.luminance() > 0.5f
                    }
                    AuthGate(
                        onUnlocked = { DiaryApp(viewModel = diaryViewModel) }
                    )
                }
            }
        }
    }
}


