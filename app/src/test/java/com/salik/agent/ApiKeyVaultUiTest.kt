package com.salik.agent

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.KeyEntrySummary
import com.salik.agent.data.model.KeyHealthStatus
import com.salik.agent.data.model.UserPreferences
import com.salik.agent.data.model.VaultSnapshot
import com.salik.agent.ui.i18n.LocalSalikStrings
import com.salik.agent.ui.i18n.stringsFor
import com.salik.agent.ui.settings.ApiKeyVaultContent
import com.salik.agent.ui.settings.BiometricAvailability
import com.salik.agent.ui.theme.SalikTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class ApiKeyVaultUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleVault(): VaultSnapshot = VaultSnapshot(
        geminiKeys = listOf(
            KeyEntrySummary(
                id = "k1",
                label = "Primary Key",
                maskedPreview = "AIza••••9876",
                enabled = true,
                priorityOrder = 0,
                createdAtMs = 1_700_000_000_000L,
                status = KeyHealthStatus.READY
            ),
            KeyEntrySummary(
                id = "k2",
                label = "Backup Key",
                maskedPreview = "AIza••••1234",
                enabled = false,
                priorityOrder = 1,
                createdAtMs = 1_700_000_001_000L,
                status = KeyHealthStatus.DISABLED
            )
        ),
        hasOpenAiKey = true,
        openAiMaskedPreview = "sk-••••5678"
    )

    @Test
    fun lockedVault_withBiometricAvailable_showsFingerprintGateAndTriggersAuth() {
        var authClicked = false
        var backClicked = false

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    ApiKeyVaultContent(
                        preferences = UserPreferences(language = AppLanguage.ENGLISH),
                        vault = sampleVault(),
                        cooldowns = emptyMap(),
                        isUnlocked = false,
                        biometricAvailability = BiometricAvailability.AVAILABLE,
                        biometricError = "Fingerprint not recognized. Try again.",
                        onBack = { backClicked = true },
                        onOpenTelegram = {},
                        onAuthenticateClick = { authClicked = true },
                        onUnlockFallback = {},
                        onLockVault = {},
                        onAddGeminiKey = { _, _ -> },
                        onToggleKey = { _, _ -> },
                        onMoveKeyUp = {},
                        onMoveKeyDown = {},
                        onDeleteKey = {},
                        onClearAllKeys = {},
                        validateUrl = { true },
                        onSaveOpenAiEndpoint = { _, _, _ -> },
                        onSaveOpenAiKey = {},
                        onRemoveOpenAiKey = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("vault_biometric_gate").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_biometric_error_text").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_biometric_unlock_button").assertIsDisplayed().performClick()
        assertTrue(authClicked)

        composeRule.onNodeWithTag("vault_gate_back_button").performClick()
        assertTrue(backClicked)
    }

    @Test
    fun lockedVault_withoutEnrolledBiometric_offersFallbackUnlock() {
        var fallbackUnlocked = false

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    ApiKeyVaultContent(
                        preferences = UserPreferences(language = AppLanguage.ENGLISH),
                        vault = sampleVault(),
                        cooldowns = emptyMap(),
                        isUnlocked = false,
                        biometricAvailability = BiometricAvailability.NOT_ENROLLED,
                        biometricError = null,
                        onBack = {},
                        onOpenTelegram = {},
                        onAuthenticateClick = {},
                        onUnlockFallback = { fallbackUnlocked = true },
                        onLockVault = {},
                        onAddGeminiKey = { _, _ -> },
                        onToggleKey = { _, _ -> },
                        onMoveKeyUp = {},
                        onMoveKeyDown = {},
                        onDeleteKey = {},
                        onClearAllKeys = {},
                        validateUrl = { true },
                        onSaveOpenAiEndpoint = { _, _, _ -> },
                        onSaveOpenAiKey = {},
                        onRemoveOpenAiKey = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("vault_unlock_fallback_button").assertIsDisplayed().performClick()
        assertTrue(fallbackUnlocked)
    }

    @Test
    fun unlockedVault_displaysStatsMaskedKeysAndActions() {
        var lockClicked = false
        var telegramClicked = false
        var backClicked = false

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.ENGLISH)) {
                SalikTheme(language = AppLanguage.ENGLISH) {
                    ApiKeyVaultContent(
                        preferences = UserPreferences(language = AppLanguage.ENGLISH),
                        vault = sampleVault(),
                        cooldowns = emptyMap(),
                        isUnlocked = true,
                        biometricAvailability = BiometricAvailability.AVAILABLE,
                        biometricError = null,
                        onBack = { backClicked = true },
                        onOpenTelegram = { telegramClicked = true },
                        onAuthenticateClick = {},
                        onUnlockFallback = {},
                        onLockVault = { lockClicked = true },
                        onAddGeminiKey = { _, _ -> },
                        onToggleKey = { _, _ -> },
                        onMoveKeyUp = {},
                        onMoveKeyDown = {},
                        onDeleteKey = {},
                        onClearAllKeys = {},
                        validateUrl = { true },
                        onSaveOpenAiEndpoint = { _, _, _ -> },
                        onSaveOpenAiKey = {},
                        onRemoveOpenAiKey = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("vault_unlocked_content").assertIsDisplayed()
        composeRule.onNodeWithText("1/2").assertIsDisplayed()
        composeRule.onNodeWithText("Stored").assertIsDisplayed()
        composeRule.onNodeWithText("AES-256").assertIsDisplayed()

        composeRule.onNodeWithTag("vault_lock_button").performClick()
        composeRule.onNodeWithTag("vault_back_button").performClick()
        composeRule.onNodeWithTag("vault_telegram_link").performScrollTo().performClick()

        assertTrue(lockClicked)
        assertTrue(backClicked)
        assertTrue(telegramClicked)
    }

    @Test
    fun lockedVault_inUrduRtl_rendersLocalizedStrings() {
        var authCount = 0

        composeRule.setContent {
            CompositionLocalProvider(LocalSalikStrings provides stringsFor(AppLanguage.URDU)) {
                SalikTheme(language = AppLanguage.URDU) {
                    ApiKeyVaultContent(
                        preferences = UserPreferences(language = AppLanguage.URDU),
                        vault = sampleVault(),
                        cooldowns = emptyMap(),
                        isUnlocked = false,
                        biometricAvailability = BiometricAvailability.AVAILABLE,
                        biometricError = null,
                        onBack = {},
                        onOpenTelegram = {},
                        onAuthenticateClick = { authCount++ },
                        onUnlockFallback = {},
                        onLockVault = {},
                        onAddGeminiKey = { _, _ -> },
                        onToggleKey = { _, _ -> },
                        onMoveKeyUp = {},
                        onMoveKeyDown = {},
                        onDeleteKey = {},
                        onClearAllKeys = {},
                        validateUrl = { true },
                        onSaveOpenAiEndpoint = { _, _, _ -> },
                        onSaveOpenAiKey = {},
                        onRemoveOpenAiKey = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("API کی والٹ محفوظ ہے").assertIsDisplayed()
        composeRule.onNodeWithTag("vault_biometric_unlock_button").performClick()
        assertEquals(1, authCount)
    }
}
