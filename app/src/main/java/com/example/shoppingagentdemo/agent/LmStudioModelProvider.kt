package com.example.shoppingagentdemo.agent

import com.google.adk.kt.models.Model

object LmStudioModelProvider : ModelProvider {
    override val label: String = "LM Studio at http://10.0.2.2:1234/v1/chat/completions"

    override fun getModel(): Model = HttpRemoteModel(
        endpoint = "http://10.0.2.2:1234/v1/chat/completions",
        modelName = "google/gemma-4-e4b",
        mapper = OpenAiCompatibleJsonMapper(),
    )
}
