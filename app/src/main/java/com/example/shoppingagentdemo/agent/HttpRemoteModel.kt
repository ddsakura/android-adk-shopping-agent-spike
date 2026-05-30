package com.example.shoppingagentdemo.agent

import com.google.adk.kt.models.LlmRequest
import com.google.adk.kt.models.LlmResponse
import com.google.adk.kt.models.Model
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class HttpRemoteModel(
    private val endpoint: String,
    private val modelName: String,
    private val mapper: GeminiJsonMapper = GeminiJsonMapper(),
) : Model {
    override val name: String = modelName

    override fun generateContent(request: LlmRequest, stream: Boolean): Flow<LlmResponse> {
        return flow {
            emit(callProxy(request))
        }.flowOn(Dispatchers.IO)
    }

    private fun callProxy(request: LlmRequest): LlmResponse {
        return try {
            val payload = mapper.toProxyRequest(request, modelName).toString()
            val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 45_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }

            connection.outputStream.use { stream ->
                stream.write(payload.toByteArray(Charsets.UTF_8))
            }

            val responseBody = if (connection.responseCode in 200..299) {
                connection.inputStream.bufferedReader().use { it.readText() }
            } else {
                connection.errorStream?.bufferedReader()?.use { it.readText() }
                    ?: "HTTP ${connection.responseCode}"
            }

            if (connection.responseCode in 200..299) {
                mapper.toLlmResponse(responseBody)
            } else {
                LlmResponse(errorMessage = "Remote model proxy failed: $responseBody")
            }
        } catch (error: IOException) {
            LlmResponse(errorMessage = "Remote model proxy unavailable: ${error.message}")
        } catch (error: RuntimeException) {
            LlmResponse(errorMessage = "Remote model response parse failed: ${error.message}")
        }
    }
}
