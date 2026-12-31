package com.salik.agent

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.AppPalette
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.settings.SettingsAppearanceSection
import com.salik.agent.ui.theme.SalikTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ThemePalettePickerTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun appPalette_fromKey_mapsAllPalettesAndFallsBackToAurora() {
        assertEquals(AppPalette.AURORA, AppPalette.fromKey("aurora"))
        assertEquals(AppPalette.CALM_TEAL, AppPalette.fromKey("calm_teal"))
        assertEquals(AppPalette.MIDNIGHT_INDIGO, AppPalette.fromKey("midnight_indigo"))
        assertEquals(AppPalette.SUNSET_AMBER, AppPalette.fromKey("sunset_amber"))
        assertEquals(AppPalette.AURORA, AppPalette.fromKey("unknown_palette"))
        assertEquals(AppPalette.AURORA, AppPalette.fromKey(null))
    }

    @Test
    fun appearanceSection_paletteSwatchesEmitSelectedPalette() {
        val selected = mutableListOf<AppPalette>()

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(themePalette = AppPalette.AURORA) {
                    SettingsAppearanceSection(
                        preferences = UserPreferences(),
                        onSelectTheme = {},
                        onSelectPalette = { selected.add(it) },
                        onToggleDynamicColor = {},
                        onSelectLanguage = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("palette_calm_teal").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("palette_midnight_indigo").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("palette_sunset_amber").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("palette_aurora").assertIsDisplayed().performClick()

        assertEquals(
            listOf(
                AppPalette.CALM_TEAL,
                AppPalette.MIDNIGHT_INDIGO,
                AppPalette.SUNSET_AMBER,
                AppPalette.AURORA
            ),
            selected
        )
    }
}
