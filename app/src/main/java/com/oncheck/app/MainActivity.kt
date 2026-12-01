package com.oncheck.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.oncheck.app.ui.navigation.OnCheckNavGraph
import com.oncheck.app.ui.theme.OnCheckTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        // O épico de contas troca false pela condição de sessão ainda carregando.
        splashScreen.setKeepOnScreenCondition { false }
        enableEdgeToEdge()
        setContent {
            OnCheckTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    OnCheckNavGraph()
                }
            }
        }
    }
}
