package com.example.shoppingagentdemo.agent

import com.google.adk.kt.models.LlmRequest
import com.google.adk.kt.tools.BaseTool
import com.google.adk.kt.types.Content
import com.google.adk.kt.types.FunctionDeclaration
import com.google.adk.kt.types.FunctionResponse
import com.google.adk.kt.types.GenerateContentConfig
import com.google.adk.kt.types.Part
import com.google.adk.kt.types.Role
import com.google.adk.kt.types.Schema
import com.google.adk.kt.types.Tool
import com.google.adk.kt.types.Type
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenAiCompatibleJsonMapperTest {
    private val mapper = OpenAiCompatibleJsonMapper()

    @Test
    fun mapsAdkRequestToOpenAiCompatibleToolsRequest() {
        val request = LlmRequest(
            contents = listOf(Content.fromText(Role.USER, "我想找 3000 元以下適合通勤的藍牙耳機")),
            config = GenerateContentConfig(
                systemInstruction = Content.fromText(Role.SYSTEM, "Use tools."),
                tools = listOf(
                    Tool(
                        functionDeclarations = listOf(
                            FunctionDeclaration(
                                name = "searchProductsForAgent",
                                description = "Search products.",
                                parameters = Schema(
                                    type = Type.OBJECT,
                                    properties = mapOf(
                                        "category" to Schema(type = Type.STRING),
                                        "maxPrice" to Schema(type = Type.INTEGER),
                                    ),
                                    required = listOf("category", "maxPrice"),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val json = JSONObject(mapper.toRequestBody(request, "google/gemma-4-e4b"))

        assertEquals("google/gemma-4-e4b", json.getString("model"))
        assertEquals("auto", json.getString("tool_choice"))
        assertEquals("system", json.getJSONArray("messages").getJSONObject(0).getString("role"))
        assertEquals("user", json.getJSONArray("messages").getJSONObject(1).getString("role"))
        assertEquals(
            "searchProductsForAgent",
            json.getJSONArray("tools")
                .getJSONObject(0)
                .getJSONObject("function")
                .getString("name"),
        )
    }

    @Test
    fun mapsOpenAiCompatibleToolCallToAdkFunctionCall() {
        val response = mapper.toLlmResponse(
            """
            {
              "model": "google/gemma-4-e4b",
              "choices": [
                {
                  "message": {
                    "role": "assistant",
                    "content": "",
                    "tool_calls": [
                      {
                        "id": "123",
                        "type": "function",
                        "function": {
                          "name": "searchProductsForAgent",
                          "arguments": "{\"category\":\"earphone\",\"maxPrice\":3000}"
                        }
                      }
                    ]
                  }
                }
              ]
            }
            """.trimIndent(),
        )

        val functionCall = response.content?.parts?.firstOrNull()?.functionCall
        assertEquals("searchProductsForAgent", functionCall?.name)
        assertEquals("123", functionCall?.id)
        assertEquals("earphone", functionCall?.args?.get("category"))
        assertEquals(3000, functionCall?.args?.get("maxPrice"))
    }

    @Test
    fun mapsFunctionResponseToOpenAiCompatibleToolMessage() {
        val request = LlmRequest(
            contents = listOf(
                Content(
                    role = Role.USER,
                    parts = listOf(
                        Part(
                            functionResponse = FunctionResponse(
                                name = "searchProductsForAgent",
                                response = mapOf(BaseTool.RESULT_KEY to "earphone-002: QuietGo ANC"),
                                id = "123",
                            ),
                        ),
                    ),
                ),
            ),
        )

        val json = JSONObject(mapper.toRequestBody(request, "google/gemma-4-e4b"))
        val message = json.getJSONArray("messages").getJSONObject(0)

        assertEquals("tool", message.getString("role"))
        assertEquals("123", message.getString("tool_call_id"))
        assertEquals("searchProductsForAgent", message.getString("name"))
        assertTrue(message.getString("content").contains("earphone-002"))
    }
}
