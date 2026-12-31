package com.salik.agent

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.stringPreferencesKey
import com.salik.agent.core.crypto.AesGcmCrypto
import com.salik.agent.core.crypto.CipherEngine
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.local.SettingsRepository
import com.salik.agent.data.model.AppLanguage
import com.salik.agent.data.model.KeyHealthStatus
import com.salik.agent.data.model.LiveIdleTimeout
import com.salik.agent.data.model.ThemeMode
import com.salik.agent.data.model.UserPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KeyVaultPersistenceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class TestAesGcmCipherEngine(private val key: SecretKey) : CipherEngine {
        override val providerLabel: String = "Test AES-256-GCM"
        override fun encrypt(plainText: String): String = AesGcmCrypto.encrypt(plainText, key)
        override fun decrypt(encodedPayload: String): String = AesGcmCrypto.decrypt(encodedPayload, key)
    }

    private fun generateKey(): SecretKey =
        KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test
    fun `encrypted gemini key and settings survive simulated restart`() = runTest {
        val vaultFile = tempFolder.newFile("salik_key_vault_test.preferences_pb")
        val settingsFile = tempFolder.newFile("salik_settings_test.preferences_pb")
        val key = generateKey()
        val cipher = TestAesGcmCipherEngine(key)
        val secretOne = "AIzaSyRestartCheckFirstKey_1111"
        val secretTwo = "AIzaSyRestartCheckSecondKey_2222"

        // First app session
        val scope1 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val vaultDs1 = PreferenceDataStoreFactory.create(scope = scope1) { vaultFile }
        val settingsDs1 = PreferenceDataStoreFactory.create(scope = scope1) { settingsFile }

        val vault1 = KeyVaultRepository(vaultDs1, cipher)
        val settings1 = SettingsRepository(settingsDs1)

        val added1 = vault1.addGeminiKey("Project Alpha", secretOne).getOrThrow()
        val added2 = vault1.addGeminiKey("Project Beta", secretTwo).getOrThrow()
        vault1.moveKey(added2.id, -1).getOrThrow()
        vault1.saveOpenAiKey("sk-test-openai-restart-value").getOrThrow()

        settings1.setLanguage(AppLanguage.URDU)
        settings1.setThemeMode(ThemeMode.LIGHT)
        settings1.setLiveIdleTimeout(LiveIdleTimeout.FIFTEEN_MIN)
        settings1.setTextModel("gemini-custom-text")
        settings1.setOpenAiEndpoint(true, "https://example.org/v1/", "custom-model")

        // Verify raw DataStore does not store plaintext key
        val rawJson = vaultDs1.data.first()[stringPreferencesKey("gemini_keys_json")].orEmpty()
        assertFalse(rawJson.contains(secretOne))
        assertFalse(rawJson.contains(secretTwo))
        scope1.cancel()

        // Second app session (fresh DataStore & repository instances over same files)
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val vaultDs2 = PreferenceDataStoreFactory.create(scope = scope2) { vaultFile }
        val settingsDs2 = PreferenceDataStoreFactory.create(scope = scope2) { settingsFile }

        val vault2 = KeyVaultRepository(vaultDs2, cipher)
        val settings2 = SettingsRepository(settingsDs2)

        val snapshot = vault2.vaultFlow.first()
        assertEquals(2, snapshot.geminiKeys.size)
        assertEquals(2, snapshot.activeGeminiKeyCount)
        assertEquals("Project Beta", snapshot.geminiKeys[0].label)
        assertEquals("Project Alpha", snapshot.geminiKeys[1].label)
        assertEquals(KeyHealthStatus.READY, snapshot.geminiKeys[0].status)
        assertEquals(secretTwo, vault2.getDecryptedGeminiKey(added2.id).getOrThrow())
        assertEquals(secretOne, vault2.getDecryptedGeminiKey(added1.id).getOrThrow())
        assertTrue(snapshot.hasOpenAiKey)
        assertEquals("sk-test-openai-restart-value", vault2.getDecryptedOpenAiKey().getOrThrow())

        val prefs = settings2.preferencesFlow.first()
        assertEquals(AppLanguage.URDU, prefs.language)
        assertEquals(ThemeMode.LIGHT, prefs.themeMode)
        assertEquals(LiveIdleTimeout.FIFTEEN_MIN, prefs.liveIdleTimeout)
        assertEquals("gemini-custom-text", prefs.textModel)
        assertEquals(UserPreferences.DEFAULT_LIVE_MODEL, prefs.liveModel)
        assertEquals("https://example.org/v1", prefs.openAiBaseUrl)
        assertEquals("custom-model", prefs.openAiModel)
        assertTrue(prefs.openAiEnabled)

        vault2.clearAllKeys().getOrThrow()
        assertEquals(0, vault2.vaultFlow.first().geminiKeys.size)
        assertNull(vault2.getDecryptedOpenAiKey().getOrThrow())
        scope2.cancel()
    }

    @Test
    fun `corrupted keystore entry marks key unreadable instead of crashing`() = runTest {
        val vaultFile = tempFolder.newFile("salik_corrupt_test.preferences_pb")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val ds = PreferenceDataStoreFactory.create(scope = scope) { vaultFile }

        val oldCipher = TestAesGcmCipherEngine(generateKey())
        val repo1 = KeyVaultRepository(ds, oldCipher)
        repo1.addGeminiKey("Old Key", "AIzaSyWillBeUnreadable_987654").getOrThrow()

        // Simulate Keystore master key rotation/loss
        val newCipher = TestAesGcmCipherEngine(generateKey())
        val repo2 = KeyVaultRepository(ds, newCipher)
        val snapshot = repo2.vaultFlow.first()

        assertEquals(1, snapshot.geminiKeys.size)
        assertEquals(KeyHealthStatus.CORRUPTED, snapshot.geminiKeys[0].status)
        assertEquals(0, snapshot.activeGeminiKeyCount)
        scope.cancel()
    }
}
