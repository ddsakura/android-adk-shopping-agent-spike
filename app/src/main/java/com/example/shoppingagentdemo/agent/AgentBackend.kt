package com.example.shoppingagentdemo.agent

enum class AgentBackend(
    val label: String,
) {
    Mock("Mock"),
    Adk("ADK"),
    RemoteModel("Remote Model"),
}
