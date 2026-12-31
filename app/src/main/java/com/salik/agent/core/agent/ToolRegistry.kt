package com.salik.agent.core.agent

import org.json.JSONArray
import org.json.JSONObject

/**
 * Single central registry for every executable tool in Salik Agent.
 */
class ToolRegistry {
    private val tools = linkedMapOf<String, AgentTool>()

    fun register(tool: AgentTool) {
        require(tool.name.isNotBlank()) { "Tool name must not be blank" }
        val previous = tools.putIfAbsent(tool.name, tool)
        require(previous == null) { "Duplicate tool registration rejected: '${tool.name}'" }
    }

    fun registerAll(items: List<AgentTool>) {
        items.forEach(::register)
    }

    fun get(name: String): AgentTool? = tools[name]

    fun listAll(): List<AgentTool> = tools.values.toList()

    fun listScoped(allowedNames: Set<String>): List<AgentTool> =
        if (allowedNames.isEmpty()) emptyList()
        else tools.values.filter { it.name in allowedNames }

    fun toGeminiToolsJson(allowedNames: Set<String>? = null): JSONArray {
        val selected = if (allowedNames == null) listAll() else listScoped(allowedNames)
        val declarations = JSONArray()
        selected.forEach { declarations.put(it.toFunctionDeclarationJson()) }
        return if (declarations.length() == 0) {
            JSONArray()
        } else {
            JSONArray().put(JSONObject().put("functionDeclarations", declarations))
        }
    }
}
