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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TelegramConcurrentJobTest {

    private class PlainTestCipher : CipherEngine {
        override val providerLabel = "test"
        override fun encrypt(plaintext: String): String =
            Base64.getEncoder().encodeToString(plaintext.toByteArray(Charsets.UTF_8))
        override fun decrypt(encodedPayload: String): String =
            String(Base64.getDecoder().decode(encodedPayload), Charsets.UTF_8)
    }

    @Test
    fun secondPdfTask_isQueuedBehindActiveTask_withoutCancellingFirst() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, SalikDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val tempFile = File.createTempFile("tg_vault_queue", ".preferences_pb")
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

            val firstStarted = CompletableDeferred<Unit>()
            val releaseFirst = CompletableDeferred<Unit>()
            val bothCompleted = CompletableDeferred<Unit>()
            val firstCancelled = AtomicBoolean(false)
            val order = CopyOnWriteArrayList<String>()
            val queuedPos = AtomicInteger(0)

            bridge.enqueueSerializedTask(label = "PDF 1") {
                firstStarted.complete(Unit)
                order.add("start_1")
                try {
                    releaseFirst.await()
                    order.add("end_1")
                } catch (e: kotlinx.coroutines.CancellationException) {
                    firstCancelled.set(true)
                    throw e
                }
            }

            withTimeout(2_000L) { firstStarted.await() }

            bridge.enqueueSerializedTask(
                label = "PDF 2",
                onQueued = { pos -> queuedPos.set(pos) }
            ) {
                order.add("start_2")
                order.add("end_2")
                bothCompleted.complete(Unit)
            }

            assertEquals(1, queuedPos.get())
            assertEquals(1, bridge.state.value.queuedTaskCount)

            releaseFirst.complete(Unit)
            withTimeout(3_000L) { bothCompleted.await() }

            assertFalse("First PDF job must NOT be cancelled when second arrives", firstCancelled.get())
            assertEquals(listOf("start_1", "end_1", "start_2", "end_2"), order)
            bridge.stop()
        } finally {
            storeScope.cancel()
            db.close()
            tempFile.delete()
        }
    }
}
