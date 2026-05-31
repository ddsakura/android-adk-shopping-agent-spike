package com.example.shoppingagentdemo.agent

import com.google.adk.kt.models.LlmRequest
import com.google.adk.kt.models.LlmResponse

interface RemoteModelJsonMapper {
    fun toRequestBody(request: LlmRequest, modelName: String): String

    fun toLlmResponse(responseBody: String): LlmResponse
}
