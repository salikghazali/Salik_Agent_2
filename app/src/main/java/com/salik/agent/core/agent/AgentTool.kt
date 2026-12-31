package com.salik.agent.core.agent

import org.json.JSONObject

/**
 * Single extensible tool contract. Every tool is one class registered in [ToolRegistry].
 */
interface AgentTool {
    val name: String
    val description: String
    val parametersSchema: JSONObject
    val baseRiskTier: RiskTier

    /**
     * Human-readable target/content preview shown in owner approval dialogs and audit logs.
     */
    fun describeInvocation(args: JSONObject): Pair<String, String> = name to args.toString()

    suspend fun execute(args: JSONObject, context: ToolExecutionContext): ToolResult

    fun toFunctionDeclarationJson(): JSONObject = JSONObject()
        .put("name", name)
        .put("description", description)
        .put("parameters", parametersSchema)
}
