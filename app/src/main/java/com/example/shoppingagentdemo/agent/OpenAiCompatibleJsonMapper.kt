package com.example.shoppingagentdemo.agent

import com.google.adk.kt.models.LlmRequest
import com.google.adk.kt.models.LlmResponse
import com.google.adk.kt.types.Content
import com.google.adk.kt.types.FunctionCall
import com.google.adk.kt.types.FunctionDeclaration
import com.google.adk.kt.types.FunctionResponse
import com.google.adk.kt.types.GenerateContentConfig
import com.google.adk.kt.types.Part
import com.google.adk.kt.types.Role
import com.google.adk.kt.types.Schema
import com.google.adk.kt.types.Type
import org.json.JSONArray
import org.json.JSONObject

class OpenAiCompatibleJsonMapper : RemoteModelJsonMapper {
    override fun toRequestBody(request: LlmRequest, modelName: String): String {
        val config = request.config
        return JSONObject()
            .put("model", modelName)
            .put("messages", request.toMessagesJson())
            .putIfPresent("tools", config.toToolsJson())
            .putIfPresent("tool_choice", config.toToolsJson()?.let { "auto" })
            .putIfPresent("temperature", config.temperature)
            .putIfPresent("top_p", config.topP)
            .putIfPresent("max_tokens", config.maxOutputTokens)
            .toString()
    }

    override fun toLlmResponse(responseBody: String): LlmResponse {
        val root = JSONObject(responseBody)
        val message = root.optJSONArray("choices")
            ?.optJSONObject(0)
            ?.optJSONObject("message")
            ?: return LlmResponse(errorMessage = root.optString("error", "OpenAI-compatible response had no message."))

        return LlmResponse(
            content = Content(
                role = Role.MODEL,
                parts = message.toParts(),
            ),
            modelVersion = root.optString("model").takeUnless { it.isBlank() },
        )
    }

    private fun LlmRequest.toMessagesJson(): JSONArray {
        val messages = JSONArray()

        config.systemInstruction?.let { instruction ->
            messages.put(
                JSONObject()
                    .put("role", "system")
                    .put("content", instruction.textContent()),
            )
        }

        contents.forEach { content ->
            messages.putAll(content.toOpenAiMessages())
        }

        return messages
    }

    private fun Content.toOpenAiMessages(): List<JSONObject> {
        val functionResponses = parts.mapNotNull { part -> part.functionResponse }
        if (functionResponses.isNotEmpty()) {
            return functionResponses.map { response ->
                JSONObject()
                    .put("role", "tool")
                    .put("tool_call_id", response.id ?: response.name)
                    .put("name", response.name)
                    .put("content", response.response[com.google.adk.kt.tools.BaseTool.RESULT_KEY]?.toString() ?: response.response.toString())
            }
        }

        val functionCalls = parts.mapNotNull { part -> part.functionCall }
        if (functionCalls.isNotEmpty()) {
            return listOf(
                JSONObject()
                    .put("role", "assistant")
                    .put("content", textContent())
                    .put(
                        "tool_calls",
                        functionCalls.toJsonArray { call -> call.toToolCallJson() },
                    ),
            )
        }

        return listOf(
            JSONObject()
                .put("role", role.toOpenAiRole())
                .put("content", textContent()),
        )
    }

    private fun JSONObject.toParts(): List<Part> {
        val toolCalls = optJSONArray("tool_calls")
        if (toolCalls != null && toolCalls.length() > 0) {
            return buildList {
                for (index in 0 until toolCalls.length()) {
                    val toolCall = toolCalls.optJSONObject(index) ?: continue
                    val function = toolCall.optJSONObject("function") ?: continue
                    add(
                        Part(
                            functionCall = FunctionCall(
                                name = function.optString("name"),
                                args = function.optString("arguments").toJsonMap(),
                                id = toolCall.optString("id").takeUnless { it.isBlank() },
                            ),
                        ),
                    )
                }
            }
        }

        return listOf(
            Part(text = optString("content").takeUnless { it.isBlank() }),
        )
    }

    private fun FunctionCall.toToolCallJson(): JSONObject {
        return JSONObject()
            .put("id", id ?: name)
            .put("type", "function")
            .put(
                "function",
                JSONObject()
                    .put("name", name)
                    .put("arguments", args.toJsonObject().toString()),
            )
    }

    private fun GenerateContentConfig.toToolsJson(): JSONArray? {
        val declarations = tools
            ?.flatMap { tool -> tool.functionDeclarations.orEmpty() }
            .orEmpty()

        if (declarations.isEmpty()) return null

        return declarations.toJsonArray { declaration ->
            JSONObject()
                .put("type", "function")
                .put("function", declaration.toJson())
        }
    }

    private fun FunctionDeclaration.toJson(): JSONObject {
        return JSONObject()
            .put("name", name)
            .put("description", description)
            .putIfPresent("parameters", parameters?.toJson())
    }

    private fun Schema.toJson(): JSONObject {
        return JSONObject()
            .putIfPresent("type", type?.toOpenAiType())
            .putIfPresent("description", description)
            .putIfPresent("properties", properties?.toJsonObject { schema -> schema.toJson() })
            .putIfPresent("items", items?.toJson())
            .putIfPresent("required", required?.toJsonArray { it })
            .putIfPresent("enum", enum?.toJsonArray { it })
    }

    private fun Content.textContent(): String {
        return parts.mapNotNull { part -> part.text }.joinToString("\n")
    }

    private fun String?.toOpenAiRole(): String {
        return when (this) {
            Role.MODEL -> "assistant"
            Role.SYSTEM -> "system"
            else -> "user"
        }
    }

    private fun String.toJsonMap(): Map<String, Any?> {
        if (isBlank()) return emptyMap()
        val json = JSONObject(this)
        return json.keys().asSequence().associateWith { key -> json.get(key).fromJsonValue() }
    }

    private fun Any?.fromJsonValue(): Any? {
        return when (this) {
            JSONObject.NULL -> null
            is JSONObject -> keys().asSequence().associateWith { key -> get(key).fromJsonValue() }
            is JSONArray -> (0 until length()).map { index -> get(index).fromJsonValue() }
            else -> this
        }
    }

    private fun Type.toOpenAiType(): String {
        return when (this) {
            Type.TYPE_UNSPECIFIED -> "object"
            else -> name.lowercase()
        }
    }

    private fun JSONObject.putIfPresent(key: String, value: Any?): JSONObject {
        if (value != null) put(key, value)
        return this
    }

    private fun JSONArray.putAll(values: List<JSONObject>): JSONArray {
        values.forEach { value -> put(value) }
        return this
    }

    private fun Map<String, Any?>.toJsonObject(): JSONObject {
        return JSONObject().also { json ->
            forEach { (key, value) -> json.put(key, value.toJsonValue()) }
        }
    }

    private fun <T> Map<String, T>.toJsonObject(transform: (T) -> Any): JSONObject {
        return JSONObject().also { json ->
            forEach { (key, value) -> json.put(key, transform(value)) }
        }
    }

    private fun Any?.toJsonValue(): Any? {
        return when (this) {
            null -> JSONObject.NULL
            is Map<*, *> -> JSONObject().also { json ->
                forEach { (key, value) -> json.put(key.toString(), value.toJsonValue()) }
            }
            is Iterable<*> -> JSONArray().also { array ->
                forEach { item -> array.put(item.toJsonValue()) }
            }
            else -> this
        }
    }

    private fun <T> Iterable<T>.toJsonArray(transform: (T) -> Any?): JSONArray {
        return JSONArray().also { array ->
            forEach { item -> array.put(transform(item)) }
        }
    }
}
