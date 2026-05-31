package com.example.shoppingagentdemo.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.shoppingagentdemo.agent.AdkShoppingAgent
import com.example.shoppingagentdemo.agent.AdkEventMapper
import com.example.shoppingagentdemo.agent.AgentBackend
import com.example.shoppingagentdemo.agent.AgentResult
import com.example.shoppingagentdemo.agent.AgentStep
import com.example.shoppingagentdemo.agent.MockShoppingAgent
import com.example.shoppingagentdemo.agent.RemoteModelProvider
import com.example.shoppingagentdemo.data.FakeProductRepository
import com.example.shoppingagentdemo.data.Product
import com.example.shoppingagentdemo.tools.CompareProductsTool
import com.example.shoppingagentdemo.tools.SearchProductsTool
import com.google.adk.kt.types.Content
import com.google.adk.kt.types.Role
import com.google.adk.kt.runners.InMemoryRunner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

enum class ChatRole {
    User,
    Assistant,
}

data class ChatMessage(
    val role: ChatRole,
    val text: String,
)

data class ShoppingAgentUiState(
    val input: String = "我想找 3000 元以下適合通勤的藍牙耳機",
    val backend: AgentBackend = AgentBackend.Mock,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val steps: List<AgentStep> = emptyList(),
    val recommendations: List<Product> = emptyList(),
    val reason: String = "",
)

class ShoppingAgentViewModel : ViewModel() {
    private val productRepository = FakeProductRepository()
    private val searchProductsTool = SearchProductsTool(productRepository)
    private val compareProductsTool = CompareProductsTool()
    private val adkEventMapper = AdkEventMapper(productRepository)
    private val mockAgent = MockShoppingAgent(
        searchProductsTool = searchProductsTool,
        compareProductsTool = compareProductsTool,
    )
    private val adkAgent = AdkShoppingAgent(
        searchProductsTool = searchProductsTool,
        compareProductsTool = compareProductsTool,
    )
    private val remoteModelAgent = AdkShoppingAgent(
        searchProductsTool = searchProductsTool,
        compareProductsTool = compareProductsTool,
        modelProvider = RemoteModelProvider,
    )
    private var remoteModelRunner: InMemoryRunner? = null

    private val _uiState = MutableStateFlow(ShoppingAgentUiState())
    val uiState: StateFlow<ShoppingAgentUiState> = _uiState.asStateFlow()

    fun onInputChanged(input: String) {
        _uiState.update { state -> state.copy(input = input) }
    }

    fun onBackendChanged(backend: AgentBackend) {
        _uiState.update { state ->
            state.copy(
                backend = backend,
                isLoading = false,
                errorMessage = null,
                messages = emptyList(),
                steps = emptyList(),
                recommendations = emptyList(),
                reason = "",
            )
        }
        if (backend == AgentBackend.RemoteModel) {
            remoteModelRunner = null
        }
    }

    fun resetConversation() {
        remoteModelRunner = null
        _uiState.update { state ->
            state.copy(
                isLoading = false,
                errorMessage = null,
                messages = emptyList(),
                steps = emptyList(),
                recommendations = emptyList(),
                reason = "",
            )
        }
    }

    fun submit() {
        val input = _uiState.value.input.trim()
        if (input.isEmpty() || _uiState.value.isLoading) return

        viewModelScope.launch {
            _uiState.update { state ->
                state.copy(
                    input = "",
                    isLoading = true,
                    errorMessage = null,
                    messages = state.messages + ChatMessage(ChatRole.User, input),
                    steps = listOf(AgentStep("Running ${state.backend.label}...")),
                    recommendations = emptyList(),
                    reason = "",
                )
            }

            runCatching {
                when (_uiState.value.backend) {
                    AgentBackend.Mock -> mockAgent.run(input)
                    AgentBackend.Adk -> runAdkSkeleton(input)
                    AgentBackend.RemoteModel -> runRemoteModelSkeleton(input)
                }
            }.onSuccess { result ->
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        messages = state.messages + ChatMessage(ChatRole.Assistant, result.reason),
                        steps = result.steps,
                        recommendations = result.recommendations,
                        reason = result.reason,
                    )
                }
            }.onFailure { error ->
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        errorMessage = error.toDisplayMessage(),
                        messages = state.messages + ChatMessage(ChatRole.Assistant, error.toDisplayMessage()),
                        steps = state.steps + AgentStep("Failed: ${error.toDisplayMessage()}"),
                    )
                }
            }
        }
    }

    private fun runAdkSkeleton(input: String): AgentResult {
        return AgentResult(
            steps = listOf(
                AgentStep("Thinking with ADK skeleton..."),
                AgentStep("Loaded generated ADK tools: ${adkAgent.toolNames()}"),
                AgentStep("Model provider: ${adkAgent.modelStatus()}"),
                AgentStep("Skipped model call for input: $input"),
            ),
            recommendations = emptyList(),
            reason = "ADK tool layer 已可建立，但目前沒有安全的 ModelProvider，因此這個模式只驗證架構接縫，不產生商品推薦。",
        )
    }

    private suspend fun runRemoteModelSkeleton(input: String): AgentResult {
        val runner = remoteModelRunner ?: remoteModelAgent.createRunner()?.also { createdRunner ->
            remoteModelRunner = createdRunner
        }
            ?: return AgentResult(
                steps = listOf(
                    AgentStep("Thinking with Android ADK + remote model boundary..."),
                    AgentStep("Android ADK tools stay in app: ${remoteModelAgent.toolNames()}"),
                    AgentStep("Model provider: ${remoteModelAgent.modelStatus()}"),
                    AgentStep("Skipped remote model call for input: $input"),
                ),
                recommendations = emptyList(),
                reason = "Remote Model 模式代表 Android 仍保留 ADK agent/tool workflow，remote 只負責 model inference 與 credential boundary。",
            )

        val events = runner.runAsync(
            userId = "demo-user",
            sessionId = "demo-session",
            newMessage = Content.fromText(Role.USER, input),
        ).toList()

        return AgentResult(
            steps = listOf(
                AgentStep("Running Android ADK with ${remoteModelAgent.modelStatus()}"),
                AgentStep("Loaded generated ADK tools: ${remoteModelAgent.toolNames()}"),
                AgentStep("Session: userId=demo-user, sessionId=demo-session"),
                AgentStep(events.toRemoteModelDebugSummary()),
            ) + adkEventMapper.toSteps(events),
            recommendations = adkEventMapper.toRecommendations(events),
            reason = adkEventMapper.finalText(events)
                ?: "Remote model did not return a final text response.",
        )
    }

    private fun AdkShoppingAgent.toolNames(): String {
        return tools.map { tool -> tool.name }.joinToString()
    }

    private fun List<com.google.adk.kt.events.Event>.toRemoteModelDebugSummary(): String {
        val functionCallCount = sumOf { event ->
            event.content?.parts?.count { part -> part.functionCall != null } ?: 0
        }
        val functionResponseCount = sumOf { event ->
            event.content?.parts?.count { part -> part.functionResponse != null } ?: 0
        }

        return """
            Remote model debug:
              provider = ${remoteModelAgent.modelStatus()}
              adkEvents = $size
              modelFunctionCalls = $functionCallCount
              androidToolResponses = $functionResponseCount
        """.trimIndent()
    }

    private fun Throwable.toDisplayMessage(): String {
        return when (this) {
            is IOException -> "無法連線到 model provider，請確認 LM Studio local server 是否已啟動。"
            else -> message?.takeIf { it.isNotBlank() } ?: "Agent 執行失敗，請稍後再試。"
        }
    }
}
