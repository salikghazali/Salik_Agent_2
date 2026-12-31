package com.salik.agent.core.agent.tools

import com.salik.agent.core.agent.AgentRuntime
import com.salik.agent.core.agent.AgentTool
import com.salik.agent.core.agent.RiskTier
import com.salik.agent.core.agent.ToolExecutionContext
import com.salik.agent.core.agent.ToolResult
import com.salik.agent.data.local.db.WorkspaceRepository
import org.json.JSONArray
import org.json.JSONObject

class ListApprovedMemoryTool(
    private val workspaceRepository: WorkspaceRepository
) : AgentTool {
    override val name = "list_approved_memory"
    override val description = "Read owner-approved memory facts stored on this device."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put("properties", JSONObject())

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val facts = workspaceRepository.getApprovedMemoriesOnce()
        if (facts.isEmpty()) {
            return ToolResult(true, true, "No approved memory facts stored yet.")
        }
        val body = facts.joinToString("\n") { "[${it.category}] ${it.content}" }
        return ToolResult(true, true, body, "memory (${facts.size})", dataIsUntrusted = true)
    }
}

class ProposeMemoryFactTool(
    private val workspaceRepository: WorkspaceRepository
) : AgentTool {
    override val name = "propose_memory_fact"
    override val description = "Save a proposed memory fact as PENDING so the owner can approve or reject it in the Agents > Memory tab."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put("content", JSONObject().put("type", "STRING"))
                .put("category", JSONObject().put("type", "STRING"))
        )
        .put("required", JSONArray().put("content"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val content = args.optString("content").trim()
        if (content.isEmpty()) return ToolResult(false, false, "Parameter 'content' is required.")
        val category = args.optString("category", "general").trim().ifEmpty { "general" }
        val saved = workspaceRepository.addOrUpdateMemory(
            content = content,
            category = category,
            approved = false,
            source = "agent"
        )
        return ToolResult(
            success = true,
            verifiedEvidence = true,
            outputText = "Proposed memory saved for owner approval (id=${saved.id}).",
            targetSummary = category
        )
    }
}

class DelegateToAgentTool(
    private val workspaceRepository: WorkspaceRepository,
    private val runtimeProvider: () -> AgentRuntime
) : AgentTool {
    override val name = "delegate_to_agent"
    override val description = "Delegate a sub-goal to a configured sub-agent by name with its assigned real tools."
    override val baseRiskTier = RiskTier.MEDIUM_ACTION
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put("agent_name", JSONObject().put("type", "STRING"))
                .put("goal", JSONObject().put("type", "STRING"))
        )
        .put("required", JSONArray().put("agent_name").put("goal"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val name = args.optString("agent_name").trim()
        val goal = args.optString("goal").trim()
        if (name.isEmpty() || goal.isEmpty()) {
            return ToolResult(false, false, "Both 'agent_name' and 'goal' are required.")
        }
        val profile = workspaceRepository.getAgentByName(name)
            ?: return ToolResult(false, false, "No sub-agent found named '$name'.")
        val tools = WorkspaceRepository.parseStringList(profile.allowedToolsJson).toSet()
        if (tools.isEmpty()) {
            return ToolResult(
                false,
                false,
                "Refused: sub-agent '$name' has an empty tool list. Assign real tools in Agents tab first."
            )
        }
        val childGoal = "[Role: ${profile.role}]\n${profile.systemPrompt}\n\nTask: $goal".trim()
        val childTaskId = runtimeProvider().startTask(
            goal = childGoal,
            source = "sub_agent:${profile.name}",
            allowedTools = tools
        )
        return ToolResult(
            success = true,
            verifiedEvidence = true,
            outputText = "Delegated to '${profile.name}' (taskId=$childTaskId) with tools=${tools.joinToString(",")}.",
            targetSummary = profile.name
        )
    }
}

class SaveMemoryTool(
    private val memoryRepository: com.salik.agent.data.local.db.MemoryRepository
) : AgentTool {
    override val name = "save_memory"
    override val description = "Save a personal fact, preference, or reminder into 100% private on-device Personal Memory."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put("content", JSONObject().put("type", "STRING").put("description", "Fact or preference to remember"))
                .put("category", JSONObject().put("type", "STRING").put("description", "Category such as personal, work, preference, contact"))
        )
        .put("required", JSONArray().put("content"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val content = args.optString("content").trim()
        if (content.isEmpty()) return ToolResult(false, false, "Parameter 'content' is required.")
        val category = args.optString("category", "personal").trim().ifEmpty { "personal" }
        val saved = memoryRepository.saveMemory(
            content = content,
            category = category,
            approved = true,
            source = "agent"
        )
        return ToolResult(
            success = true,
            verifiedEvidence = true,
            outputText = "Saved to Personal Memory (${saved.category}): ${saved.content}",
            targetSummary = saved.category
        )
    }
}

class SearchMemoryTool(
    private val memoryRepository: com.salik.agent.data.local.db.MemoryRepository
) : AgentTool {
    override val name = "search_memory"
    override val description = "Search the user's private on-device Personal Memory for relevant facts and preferences."
    override val baseRiskTier = RiskTier.LOW_READ
    override val parametersSchema: JSONObject = JSONObject()
        .put("type", "OBJECT")
        .put(
            "properties",
            JSONObject()
                .put("query", JSONObject().put("type", "STRING").put("description", "Keywords to search in personal memory"))
                .put("limit", JSONObject().put("type", "INTEGER").put("description", "Max results (default 6)"))
        )
        .put("required", JSONArray().put("query"))

    override suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult {
        val query = args.optString("query").trim()
        val limit = args.optInt("limit", 6).coerceIn(1, 20)
        val matches = memoryRepository.searchRelevantMemories(query, limit)
        if (matches.isEmpty()) {
            return ToolResult(true, true, "No matching personal memories found for '$query'.")
        }
        val body = matches.joinToString("\n") { "[${it.category}] ${it.content}" }
        return ToolResult(true, true, body, "memory (${matches.size})", dataIsUntrusted = true)
    }
}
