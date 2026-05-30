package com.example.shoppingagentdemo.agent

import com.google.adk.kt.models.LlmRequest
import com.google.adk.kt.models.LlmResponse
import com.google.adk.kt.models.Model
import com.google.adk.kt.tools.BaseTool
import com.google.adk.kt.types.Content
import com.google.adk.kt.types.FunctionCall
import com.google.adk.kt.types.FunctionResponse
import com.google.adk.kt.types.Part
import com.google.adk.kt.types.Role
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class FakeRemoteModel : Model {
    override val name: String = "fake-remote-model"

    override fun generateContent(request: LlmRequest, stream: Boolean): Flow<LlmResponse> {
        val latestFunctionResponse = request.contents
            .flatMap { content -> content.parts }
            .mapNotNull { part -> part.functionResponse }
            .lastOrNull()

        val response = when (latestFunctionResponse?.name) {
            null -> searchProductsCall(request)
            "searchProductsForAgent" -> compareProductsCall(latestFunctionResponse)
            "compareProductsForAgent" -> finalRecommendation(latestFunctionResponse)
            else -> finalText("收到未知 tool response: ${latestFunctionResponse.name}")
        }

        return flowOf(response)
    }

    private fun searchProductsCall(request: LlmRequest): LlmResponse {
        val userText = request.contents
            .lastOrNull { content -> content.role == Role.USER }
            ?.parts
            ?.mapNotNull { part -> part.text }
            ?.joinToString(" ")
            .orEmpty()

        return LlmResponse(
            content = Content(
                role = Role.MODEL,
                parts = listOf(
                    Part(
                        functionCall = FunctionCall(
                            name = "searchProductsForAgent",
                            args = mapOf(
                                "category" to if ("耳機" in userText) "earphone" else "any",
                                "maxPrice" to if ("3000" in userText || "三千" in userText) 3000 else 0,
                            ),
                        ),
                    ),
                ),
            ),
        )
    }

    private fun compareProductsCall(searchResponse: FunctionResponse): LlmResponse {
        val searchResults = searchResponse.response[BaseTool.RESULT_KEY] as? String ?: ""
        return LlmResponse(
            content = Content(
                role = Role.MODEL,
                parts = listOf(
                    Part(
                        functionCall = FunctionCall(
                            name = "compareProductsForAgent",
                            args = mapOf(
                                "searchResults" to searchResults,
                                "preferredTag" to "commute",
                            ),
                        ),
                    ),
                ),
            ),
        )
    }

    private fun finalRecommendation(compareResponse: FunctionResponse): LlmResponse {
        val comparedProducts = compareResponse.response[BaseTool.RESULT_KEY] as? String
        return finalText(
            """
            推薦 QuietGo ANC。
            原因：fake remote model 透過 Android ADK 呼叫 searchProductsForAgent 與 compareProductsForAgent，結果顯示它符合通勤、藍牙耳機與 3000 元以下條件。

            Tool result:
            ${comparedProducts.orEmpty()}
            """.trimIndent(),
        )
    }

    private fun finalText(text: String): LlmResponse {
        return LlmResponse(
            content = Content(
                role = Role.MODEL,
                parts = listOf(Part(text = text)),
            ),
        )
    }
}
