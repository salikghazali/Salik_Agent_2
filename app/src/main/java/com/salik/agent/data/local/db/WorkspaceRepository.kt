package com.salik.agent.data.local.db

import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import java.util.UUID

class WorkspaceRepository(
    private val dao: WorkspaceDao
) {
    val memoriesFlow: Flow<List<MemoryFactEntity>> = dao.observeAllMemories()
    val skillsFlow: Flow<List<SkillEntity>> = dao.observeSkills()
    val agentsFlow: Flow<List<AgentProfileEntity>> = dao.observeAgents()
    val schedulesFlow: Flow<List<ScheduledJobEntity>> = dao.observeSchedules()
    val scheduleRunsFlow: Flow<List<ScheduleRunEntity>> = dao.observeScheduleRuns()
    val customModelsFlow: Flow<List<CustomModelEntity>> = dao.observeCustomModels()

    // Memory
    suspend fun addOrUpdateMemory(
        id: String? = null,
        content: String,
        category: String = "general",
        approved: Boolean = true,
        source: String = "owner"
    ): MemoryFactEntity {
        val now = System.currentTimeMillis()
        val entity = MemoryFactEntity(
            id = id ?: UUID.randomUUID().toString(),
            content = content.trim(),
            category = category.trim().ifEmpty { "general" },
            approved = approved,
            source = source,
            createdAtMs = now,
            updatedAtMs = now
        )
        dao.upsertMemory(entity)
        return entity
    }

    suspend fun approveMemory(id: String, approved: Boolean) {
        dao.setMemoryApproved(id, approved, System.currentTimeMillis())
    }

    suspend fun deleteMemory(id: String) = dao.deleteMemory(id)

    suspend fun getApprovedMemoriesOnce(): List<MemoryFactEntity> = dao.getApprovedMemoriesOnce()

    suspend fun getAllMemoriesOnce(): List<MemoryFactEntity> = dao.getAllMemoriesOnce()

    suspend fun exportApprovedMemoriesJson(): String {
        val arr = JSONArray()
        dao.getApprovedMemoriesOnce().forEach { fact ->
            arr.put(
                org.json.JSONObject()
                    .put("id", fact.id)
                    .put("category", fact.category)
                    .put("content", fact.content)
                    .put("source", fact.source)
            )
        }
        return arr.toString(2)
    }

    // Skills
    suspend fun saveSkill(
        id: String? = null,
        name: String,
        description: String,
        instructions: String,
        allowedTools: List<String>
    ): SkillEntity {
        val now = System.currentTimeMillis()
        val entity = SkillEntity(
            id = id ?: UUID.randomUUID().toString(),
            name = name.trim(),
            description = description.trim(),
            instructions = instructions.trim(),
            allowedToolsJson = JSONArray(allowedTools).toString(),
            createdAtMs = now,
            updatedAtMs = now
        )
        dao.upsertSkill(entity)
        return entity
    }

    suspend fun importSkillFromMarkdown(rawMarkdown: String, fallbackName: String): SkillEntity {
        val parsed = parseSkillMarkdown(rawMarkdown, fallbackName)
        return saveSkill(
            name = parsed.name,
            description = parsed.description,
            instructions = parsed.instructions,
            allowedTools = parsed.allowedTools
        )
    }

    suspend fun deleteSkill(id: String) = dao.deleteSkill(id)

    suspend fun getSkillsOnce(): List<SkillEntity> = dao.getSkillsOnce()

    // Agent profiles
    suspend fun saveAgent(
        id: String? = null,
        name: String,
        role: String,
        systemPrompt: String,
        allowedTools: List<String>,
        skillIds: List<String>
    ): AgentProfileEntity {
        val now = System.currentTimeMillis()
        val entity = AgentProfileEntity(
            id = id ?: UUID.randomUUID().toString(),
            name = name.trim(),
            role = role.trim(),
            systemPrompt = systemPrompt.trim(),
            allowedToolsJson = JSONArray(allowedTools).toString(),
            skillIdsJson = JSONArray(skillIds).toString(),
            createdAtMs = now,
            updatedAtMs = now
        )
        dao.upsertAgent(entity)
        return entity
    }

    suspend fun getAgentByName(name: String): AgentProfileEntity? = dao.getAgentByName(name)
    suspend fun getAgentById(id: String): AgentProfileEntity? = dao.getAgentById(id)
    suspend fun getAgentsOnce(): List<AgentProfileEntity> = dao.getAgentsOnce()
    suspend fun deleteAgent(id: String) = dao.deleteAgent(id)

    // Schedules
    suspend fun saveSchedule(
        id: String? = null,
        title: String,
        goal: String,
        intervalMinutes: Long,
        enabled: Boolean = true
    ): ScheduledJobEntity {
        val now = System.currentTimeMillis()
        val safeInterval = intervalMinutes.coerceAtLeast(15L)
        val entity = ScheduledJobEntity(
            id = id ?: UUID.randomUUID().toString(),
            title = title.trim(),
            goal = goal.trim(),
            intervalMinutes = safeInterval,
            enabled = enabled,
            lastRunAtMs = null,
            nextRunAtMs = if (enabled) now + safeInterval * 60_000L else null,
            lastStatus = if (enabled) "SCHEDULED" else "PAUSED",
            createdAtMs = now
        )
        dao.upsertSchedule(entity)
        return entity
    }

    suspend fun toggleSchedule(id: String, enabled: Boolean) {
        val existing = dao.getSchedule(id) ?: return
        val nextRun = if (enabled) System.currentTimeMillis() + existing.intervalMinutes * 60_000L else null
        dao.upsertSchedule(
            existing.copy(
                enabled = enabled,
                nextRunAtMs = nextRun,
                lastStatus = if (enabled) "SCHEDULED" else "PAUSED"
            )
        )
    }

    suspend fun recordScheduleRun(
        jobId: String,
        taskId: String?,
        status: String,
        summary: String
    ) {
        val now = System.currentTimeMillis()
        dao.insertScheduleRun(
            ScheduleRunEntity(
                id = UUID.randomUUID().toString(),
                jobId = jobId,
                taskId = taskId,
                status = status,
                summary = summary.take(400),
                ranAtMs = now
            )
        )
        dao.getSchedule(jobId)?.let { job ->
            dao.upsertSchedule(
                job.copy(
                    lastRunAtMs = now,
                    nextRunAtMs = if (job.enabled) now + job.intervalMinutes * 60_000L else null,
                    lastStatus = status
                )
            )
        }
    }

    suspend fun getSchedule(id: String): ScheduledJobEntity? = dao.getSchedule(id)
    suspend fun getEnabledSchedulesOnce(): List<ScheduledJobEntity> = dao.getEnabledSchedulesOnce()
    suspend fun deleteSchedule(id: String) = dao.deleteSchedule(id)

    // Custom Model Library (unlimited saved OpenAI-compatible models)
    suspend fun saveCustomModel(
        id: String? = null,
        displayName: String,
        baseUrl: String,
        modelId: String,
        hasCustomKey: Boolean
    ): CustomModelEntity {
        val entity = CustomModelEntity(
            id = id ?: UUID.randomUUID().toString(),
            displayName = displayName.trim().ifEmpty { modelId.trim() },
            baseUrl = baseUrl.trim().trimEnd('/'),
            modelId = modelId.trim(),
            hasCustomKey = hasCustomKey,
            createdAtMs = System.currentTimeMillis()
        )
        dao.upsertCustomModel(entity)
        return entity
    }

    suspend fun deleteCustomModel(id: String) = dao.deleteCustomModel(id)

    data class ParsedSkill(
        val name: String,
        val description: String,
        val instructions: String,
        val allowedTools: List<String>
    )

    companion object {
        fun parseStringList(json: String): List<String> {
            val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
            return buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i).trim()
                    if (v.isNotEmpty()) add(v)
                }
            }
        }

        fun parseSkillMarkdown(raw: String, fallbackName: String): ParsedSkill {
            val lines = raw.lines()
            var name = fallbackName.removeSuffix(".md").trim().ifEmpty { "Imported Skill" }
            var description = ""
            val tools = mutableListOf<String>()
            val bodyStart = if (lines.firstOrNull()?.trim() == "---") {
                var idx = 1
                while (idx < lines.size && lines[idx].trim() != "---") {
                    val line = lines[idx].trim()
                    when {
                        line.startsWith("name:", ignoreCase = true) ->
                            name = line.substringAfter(':').trim().removeSurrounding("\"")
                        line.startsWith("description:", ignoreCase = true) ->
                            description = line.substringAfter(':').trim().removeSurrounding("\"")
                        line.startsWith("tools:", ignoreCase = true) -> {
                            val rawTools = line.substringAfter(':').trim().removePrefix("[").removeSuffix("]")
                            rawTools.split(',').map { it.trim().removeSurrounding("\"") }
                                .filter { it.isNotEmpty() }
                                .forEach(tools::add)
                        }
                    }
                    idx++
                }
                (idx + 1).coerceAtMost(lines.size)
            } else {
                0
            }
            val body = lines.drop(bodyStart).joinToString("\n").trim()
            if (name == fallbackName.removeSuffix(".md").trim()) {
                val heading = lines.drop(bodyStart).firstOrNull { it.startsWith("# ") }
                if (heading != null) name = heading.removePrefix("# ").trim()
            }
            if (description.isEmpty()) {
                description = body.lineSequence().firstOrNull { it.isNotBlank() && !it.startsWith("#") }
                    ?.take(140).orEmpty()
            }
            return ParsedSkill(
                name = name.ifEmpty { "Imported Skill" },
                description = description,
                instructions = body.ifEmpty { raw.trim() },
                allowedTools = tools.ifEmpty { listOf("read_screen", "get_device_status") }
            )
        }
    }
}
