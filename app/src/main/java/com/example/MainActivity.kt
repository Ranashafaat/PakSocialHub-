package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppLanguage
import com.example.core.LocalizedAppWrapper
import com.example.core.UserPreferencesStore
import com.example.core.configureAppCheck
import com.example.ui.navigation.AppNavigation
import com.example.ui.theme.PakSocialHubTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Mandatory: configure App Check with launch intent before setContent, ViewModels, or Firebase calls
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val prefsStore = remember(applicationContext) { UserPreferencesStore(applicationContext) }
            val scope = rememberCoroutineScope()
            val selectedLanguage by prefsStore.languageFlow.collectAsStateWithLifecycle(initialValue = AppLanguage.ENGLISH)
            val darkModeOverride by prefsStore.darkModeFlow.collectAsStateWithLifecycle(initialValue = null)
            val useDarkTheme = darkModeOverride ?: isSystemInDarkTheme()

            LocalizedAppWrapper(language = selectedLanguage) {
                PakSocialHubTheme(darkTheme = useDarkTheme) {
                    AppNavigation(
                        selectedLanguage = selectedLanguage,
                        darkModeOverride = darkModeOverride,
                        onLanguageChanged = { lang ->
                            scope.launch { prefsStore.setLanguage(lang) }
                        },
                        onDarkModeChanged = { dark ->
                            scope.launch { prefsStore.setDarkMode(dark) }
                        }
                    )
                }
            }
        }
    }
}
