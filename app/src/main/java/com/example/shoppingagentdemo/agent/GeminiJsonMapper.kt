package com.example.shoppingagentdemo.agent

import android.util.Base64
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

class GeminiJsonMapper : RemoteModelJsonMapper {
    override fun toRequestBody(request: LlmRequest, modelName: String): String {
        return toProxyRequest(request, modelName).toString()
    }

    fun toProxyRequest(request: LlmRequest, modelName: String): JSONObject {
        return JSONObject()
            .put("model", modelName)
            .put("request", toGeminiRequest(request))
    }

    override fun toLlmResponse(responseBody: String): LlmResponse {
        val root = JSONObject(responseBody)
        val candidate = root.optJSONArray("candidates")?.optJSONObject(0)
        val content = candidate?.optJSONObject("content")
            ?: return LlmResponse(errorMessage = root.optString("error", "Gemini returned no content."))

        return LlmResponse(
            content = Content(
                role = content.optString("role", Role.MODEL),
                parts = content.optJSONArray("parts").toParts(),
            ),
            modelVersion = root.optString("modelVersion").takeUnless { it.isBlank() },
        )
    }

    private fun toGeminiRequest(request: LlmRequest): JSONObject {
        val config = request.config
        return JSONObject()
            .put("contents", request.contents.toJsonArray { content -> content.toJson() })
            .put("tools", config.toToolsJson())
            .putIfPresent("systemInstruction", config.systemInstruction?.toJson(includeRole = false))
            .putIfPresent("generationConfig", config.toGenerationConfigJson())
    }

    private fun GenerateContentConfig.toToolsJson(): JSONArray? {
        val declarations = tools
            ?.flatMap { tool -> tool.functionDeclarations.orEmpty() }
            .orEmpty()

        if (declarations.isEmpty()) return null

        return JSONArray().put(
            JSONObject().put(
                "functionDeclarations",
                declarations.toJsonArray { declaration -> declaration.toJson() },
            ),
        )
    }

    private fun GenerateContentConfig.toGenerationConfigJson(): JSONObject? {
        val json = JSONObject()
            .putIfPresent("temperature", temperature)
            .putIfPresent("topP", topP)
            .putIfPresent("topK", topK)
            .putIfPresent("candidateCount", candidateCount)
            .putIfPresent("maxOutputTokens", maxOutputTokens)
            .putIfPresent("stopSequences", stopSequences?.toJsonArray { it })
            .putIfPresent("responseMimeType", responseMimeType)

        return json.takeUnless { it.length() == 0 }
    }

    private fun FunctionDeclaration.toJson(): JSONObject {
        return JSONObject()
            .put("name", name)
            .put("description", description)
            .putIfPresent("parameters", parameters?.toJson())
    }

    private fun Schema.toJson(): JSONObject {
        return JSONObject()
            .putIfPresent("type", type?.toGeminiType())
            .putIfPresent("description", description)
            .putIfPresent("properties", properties?.toJsonObject { schema -> schema.toJson() })
            .putIfPresent("items", items?.toJson())
            .putIfPresent("required", required?.toJsonArray { it })
            .putIfPresent("enum", enum?.toJsonArray { it })
    }

    private fun Content.toJson(includeRole: Boolean = true): JSONObject {
        return JSONObject()
            .putIfPresent("role", role.takeIf { includeRole })
            .put("parts", parts.toJsonArray { part -> part.toJson() })
    }

    private fun Part.toJson(): JSONObject {
        val json = JSONObject()
        text?.let { json.put("text", it) }
        functionCall?.let { json.put("functionCall", it.toJson()) }
        functionResponse?.let { json.put("functionResponse", it.toJson()) }
        thoughtSignature?.let {
            json.put("thoughtSignature", Base64.encodeToString(it, Base64.NO_WRAP))
        }
        return json
    }

    private fun FunctionCall.toJson(): JSONObject {
        return JSONObject()
            .put("name", name)
            .put("args", args.toJsonObject())
            .putIfPresent("id", id)
    }

    private fun FunctionResponse.toJson(): JSONObject {
        return JSONObject()
            .put("name", name)
            .put("response", response.toJsonObject())
            .putIfPresent("id", id)
    }

    private fun JSONArray?.toParts(): List<Part> {
        if (this == null) return emptyList()

        return buildList {
            for (index in 0 until length()) {
                val part = optJSONObject(index) ?: continue
                add(part.toPart())
            }
        }
    }

    private fun JSONObject.toPart(): Part {
        val functionCall = optJSONObject("functionCall")?.let { json ->
            FunctionCall(
                name = json.optString("name"),
                args = json.optJSONObject("args")?.toMap().orEmpty(),
                id = json.optString("id").takeUnless { it.isBlank() },
            )
        }
        val functionResponse = optJSONObject("functionResponse")?.let { json ->
            FunctionResponse(
                name = json.optString("name"),
                response = json.optJSONObject("response")?.toMap().orEmpty(),
                id = json.optString("id").takeUnless { it.isBlank() },
            )
        }
        val thoughtSignature = optString("thoughtSignature")
            .takeUnless { it.isBlank() }
            ?.let { Base64.decode(it, Base64.DEFAULT) }

        return Part(
            text = optString("text").takeUnless { it.isBlank() },
            functionCall = functionCall,
            functionResponse = functionResponse,
            thoughtSignature = thoughtSignature,
        )
    }

    private fun JSONObject.toMap(): Map<String, Any?> {
        return keys().asSequence().associateWith { key -> get(key).fromJsonValue() }
    }

    private fun Any?.fromJsonValue(): Any? {
        return when (this) {
            JSONObject.NULL -> null
            is JSONObject -> toMap()
            is JSONArray -> toList()
            else -> this
        }
    }

    private fun JSONArray.toList(): List<Any?> {
        return (0 until length()).map { index -> get(index).fromJsonValue() }
    }

    private fun Type.toGeminiType(): String {
        return when (this) {
            Type.TYPE_UNSPECIFIED -> "object"
            else -> name.lowercase()
        }
    }

    private fun JSONObject.putIfPresent(key: String, value: Any?): JSONObject {
        if (value != null) put(key, value)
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
