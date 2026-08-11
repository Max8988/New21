package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.navigation.AppNavigation
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.StreamViewModel

class MainActivity : ComponentActivity() {

    private val streamViewModel: StreamViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val settings by streamViewModel.settings.collectAsStateWithLifecycle()
            val themeMode = settings?.appThemeMode ?: "DARK"

            MyApplicationTheme(appThemeMode = themeMode) {
                AppNavigation(
                    viewModel = streamViewModel,
                    onToggleThemeMode = { newMode ->
                        streamViewModel.setAppThemeMode(newMode)
                    }
                )
            }
        }
    }
}
