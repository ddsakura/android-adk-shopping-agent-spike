package com.example.shoppingagentdemo.agent

enum class AgentBackend(
    val label: String,
    val status: String,
) {
    Mock(
        label = "Mock",
        status = "Local fake parser; ADK is not used.",
    ),
    Adk(
        label = "ADK",
        status = "Android ADK tools are loaded; no model is configured.",
    ),
    RemoteModel(
        label = "Remote Model",
        status = "Android ADK runs the agent/tool loop; model inference goes through a local Gemini proxy.",
    ),
}
