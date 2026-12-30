package io.github.andreche42.solco

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import io.github.andreche42.solco.ui.Navigation
import io.github.andreche42.solco.ui.SolcoTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            SolcoTheme { Navigation() }
        }
    }

    override fun onStart() {
        super.onStart()
        lifecycleScope.launch { solco.updateNews.opened() }
    }
}
