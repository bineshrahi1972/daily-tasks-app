package com.dailytasks.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.dailytasks.app.ui.AppTheme
import com.dailytasks.app.ui.BoardScreen
import com.dailytasks.app.ui.MainViewModel
import com.dailytasks.app.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            val dark = vm.data.settings.darkMode ?: androidx.compose.foundation.isSystemInDarkTheme()
            AppTheme(dark = dark) {
                var settingsOpen by rememberSaveable { mutableStateOf(false) }
                AnimatedContent(
                    targetState = settingsOpen,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "screen",
                ) { open ->
                    if (open) SettingsScreen(vm, onBack = { settingsOpen = false })
                    else BoardScreen(vm, onOpenSettings = { settingsOpen = true })
                }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        vm.saveNow()
        vm.flushDrive()
    }
}
