package com.salik.agent

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.salik.agent.core.agent.AgentModelGateway
import com.salik.agent.core.agent.AgentModelTurnResponse
import com.salik.agent.core.agent.AgentRuntime
import com.salik.agent.core.agent.PolicyEngine
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolRegistry
import com.salik.agent.core.crypto.CipherEngine
import com.salik.agent.data.local.KeyVaultRepository
import com.salik.agent.data.local.db.AgentRepository
import com.salik.agent.data.local.db.SalikDatabase
import com.salik.agent.service.telegram.TelegramBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Base64

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramApprovalButtonsTest {

    private class PlainTestCipher : CipherEngine {
        override val providerLabel = "test"
        override fun encrypt(plaintext: String): String =
            Base64.getEncoder().encodeToString(plaintext.toByteArray(Charsets.UTF_8))
        override fun decrypt(encodedPayload: String): String =
            String(Base64.getDecoder().decode(encodedPayload), Charsets.UTF_8)
    }

    @Test
    fun inAppApproveAndDeny_resolvePendingTelegramApprovalAndSyncState() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, SalikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val tempFile = File.createTempFile("tg_vault_approve", ".preferences_pb")
        val dataStore = PreferenceDataStoreFactory.create(scope = storeScope) { tempFile }
        try {
            val vault = KeyVaultRepository(dataStore, PlainTestCipher())
            val gateway = object : AgentModelGateway {
                override suspend fun generateWithTools(
                    systemInstruction: String,
                    transcript: JSONArray,
                    toolsJson: JSONArray
                ) = Result.success(AgentModelTurnResponse("ok", emptyList(), 1))
            }
            val runtime = AgentRuntime(
                toolRegistry = ToolRegistry(),
                policyEngine = PolicyEngine(),
                modelGateway = gateway,
                agentRepository = AgentRepository(db.agentDao()),
                contextProvider = { ToolExecutionContext("") }
            )
            val bridge = TelegramBridge(
                keyVaultRepository = vault,
                agentRuntime = runtime,
                context = ctx
            )

            // Tapping Approve with nothing pending returns false cleanly without crashing
            assertFalse(bridge.resolvePendingApprovalFromApp(approved = true))

            // Issuing an approval populates pending state
            bridge.sendApprovalPrompt("apr_1", "Allow dial_contact?", "To: Papa")
            assertNotNull(bridge.state.value.pendingApproval)
            assertEquals("apr_1", bridge.state.value.pendingApproval?.approvalId)

            // In-app Approve resolves it and clears pendingApproval
            assertTrue(bridge.resolvePendingApprovalFromApp(approved = true))
            assertNull(bridge.state.value.pendingApproval)
            assertTrue(bridge.state.value.lastApprovalDecision.orEmpty().startsWith("Approved"))

            // Issuing another approval and denying it clears state with Denied status
            bridge.sendApprovalPrompt("apr_2", "Allow send_sms?", "To: Office")
            assertNotNull(bridge.state.value.pendingApproval)
            assertTrue(bridge.resolvePendingApprovalFromApp(approved = false))
            assertNull(bridge.state.value.pendingApproval)
            assertTrue(bridge.state.value.lastApprovalDecision.orEmpty().startsWith("Denied"))
            bridge.stop()
        } finally {
            storeScope.cancel()
            db.close()
            tempFile.delete()
        }
    }
}
