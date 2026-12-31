package com.salik.agent

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.shell.SalikShell
import com.salik.agent.ui.shell.SalikShellViewModel
import com.salik.agent.ui.theme.SalikTheme

class MainActivity : FragmentActivity() {

    private val shellViewModel: SalikShellViewModel by viewModels {
        SalikShellViewModel.Factory((application as SalikApp).appGraph.settingsRepository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        )
        setContent {
            val prefs by shellViewModel.preferences.collectAsStateWithLifecycle()
            val strings = stringsFor(prefs.language)

            CompositionLocalProvider(LocalSalikStrings provides strings) {
                SalikTheme(
                    themeMode = prefs.themeMode,
                    themePalette = prefs.themePalette,
                    dynamicColor = prefs.dynamicColor,
                    language = prefs.language
                ) {
                    SalikShell(
                        appGraph = (application as SalikApp).appGraph,
                        onToggleLanguage = shellViewModel::toggleLanguage,
                        startOnLive = intent?.getBooleanExtra(
                            com.salik.agent.service.system.SalikQuickTileService.EXTRA_OPEN_LIVE,
                            false
                        ) == true
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as SalikApp).appGraph.assistantBubble.setAppForeground(true)
    }

    override fun onStop() {
        (application as SalikApp).appGraph.assistantBubble.setAppForeground(false)
        super.onStop()
    }
}
