package com.wordayapp.worday

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.rememberNavController
import com.wordayapp.worday.data.local.datastore.UserPreferencesDataStore
import com.wordayapp.worday.navigation.WordayNavGraph
import com.wordayapp.worday.ui.theme.WordayTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var dataStore: UserPreferencesDataStore

    /** null = DataStore henüz okunmadı (splash ekranda kalır). Değer yalnızca başlangıç ekranını seçer. */
    private val onboardingCompleted = MutableStateFlow<Boolean?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Splash kararı Compose'dan bağımsız: bayrak, yeniden çizimi beklemeden coroutine içinde set edilir.
        splashScreen.setKeepOnScreenCondition { onboardingCompleted.value == null }
        lifecycleScope.launch {
            onboardingCompleted.value = dataStore.isOnboardingCompleted.first()
        }

        setContent {
            WordayTheme {
                val completed by onboardingCompleted.collectAsState()
                completed?.let {
                    WordayNavGraph(
                        navController = rememberNavController(),
                        isOnboardingCompleted = it,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}
