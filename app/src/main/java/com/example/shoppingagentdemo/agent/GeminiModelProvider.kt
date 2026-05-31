package com.example.shoppingagentdemo.agent

import com.google.adk.kt.models.Model

object GeminiModelProvider : ModelProvider {
    override val label: String = "Local Gemini proxy at http://10.0.2.2:8787/model/generate"

    override fun getModel(): Model = HttpRemoteModel(
        endpoint = "http://10.0.2.2:8787/model/generate",
        modelName = "gemini-2.5-flash",
        mapper = GeminiJsonMapper(),
    )
}
