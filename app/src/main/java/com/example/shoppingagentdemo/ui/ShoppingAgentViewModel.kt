package com.example.shoppingagentdemo.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.shoppingagentdemo.agent.AdkShoppingAgent
import com.example.shoppingagentdemo.agent.AgentBackend
import com.example.shoppingagentdemo.agent.AgentResult
import com.example.shoppingagentdemo.agent.AgentStep
import com.example.shoppingagentdemo.agent.FakeRemoteModelProvider
import com.example.shoppingagentdemo.agent.MockShoppingAgent
import com.example.shoppingagentdemo.data.FakeProductRepository
import com.example.shoppingagentdemo.data.Product
import com.example.shoppingagentdemo.tools.CompareProductsTool
import com.example.shoppingagentdemo.tools.SearchProductsTool
import com.google.adk.kt.events.Event
import com.google.adk.kt.tools.BaseTool
import com.google.adk.kt.types.Content
import com.google.adk.kt.types.Role
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ShoppingAgentUiState(
    val input: String = "我想找 3000 元以下適合通勤的藍牙耳機",
    val backend: AgentBackend = AgentBackend.Mock,
    val steps: List<AgentStep> = emptyList(),
    val recommendations: List<Product> = emptyList(),
    val reason: String = "",
)

class ShoppingAgentViewModel : ViewModel() {
    private val productRepository = FakeProductRepository()
    private val searchProductsTool = SearchProductsTool(productRepository)
    private val compareProductsTool = CompareProductsTool()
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
        modelProvider = FakeRemoteModelProvider,
    )

    private val _uiState = MutableStateFlow(ShoppingAgentUiState())
    val uiState: StateFlow<ShoppingAgentUiState> = _uiState.asStateFlow()

    fun onInputChanged(input: String) {
        _uiState.update { state -> state.copy(input = input) }
    }

    fun onBackendChanged(backend: AgentBackend) {
        _uiState.update { state ->
            state.copy(
                backend = backend,
                steps = emptyList(),
                recommendations = emptyList(),
                reason = "",
            )
        }
    }

    fun submit() {
        val input = _uiState.value.input.trim()
        if (input.isEmpty()) return

        viewModelScope.launch {
            val result = when (_uiState.value.backend) {
                AgentBackend.Mock -> mockAgent.run(input)
                AgentBackend.Adk -> runAdkSkeleton(input)
                AgentBackend.RemoteModel -> runRemoteModelSkeleton(input)
            }
            _uiState.update { state ->
                state.copy(
                    steps = result.steps,
                    recommendations = result.recommendations,
                    reason = result.reason,
                )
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
        val runner = remoteModelAgent.createRunner()
            ?: return AgentResult(
                steps = listOf(
                    AgentStep("Thinking with Android ADK + remote model boundary..."),
                    AgentStep("Android ADK tools stay in app: ${remoteModelAgent.toolNames()}"),
                    AgentStep("Model provider: ${remoteModelAgent.modelStatus()}"),
                    AgentStep("Skipped remote model call for input: $input"),
                ),
                recommendations = emptyList(),
                reason = "Remote Model 模式代表 Android 仍保留 ADK agent/tool workflow，remote 只負責 model inference 與 credential boundary；目前尚未實作遠端 ModelProvider。",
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
            ) + events.mapNotNull { event -> event.toAgentStep() },
            recommendations = events.recommendationsFromToolResults(),
            reason = events.lastModelText()
                ?: "Fake remote model did not return a final text response.",
        )
    }

    private fun AdkShoppingAgent.toolNames(): String {
        return tools.map { tool -> tool.name }.joinToString()
    }

    private fun Event.toAgentStep(): AgentStep? {
        val functionCall = functionCalls().firstOrNull()
        if (functionCall != null) {
            return AgentStep(
                """
                Model requested tool: ${functionCall.name}
                Args:
                ${functionCall.args.toTraceLines()}
                """.trimIndent(),
            )
        }

        val functionResponse = functionResponses().firstOrNull()
        if (functionResponse != null) {
            return AgentStep(
                """
                Tool executed: ${functionResponse.name}
                Result:
                ${functionResponse.response.toTraceLines()}
                """.trimIndent(),
            )
        }

        val text = content?.parts?.mapNotNull { part -> part.text }?.joinToString("\n")
        return text?.takeIf { it.isNotBlank() }?.let {
            AgentStep(
                """
                Final response:
                ${it.limitForTrace()}
                """.trimIndent(),
            )
        }
    }

    private fun List<Event>.lastModelText(): String? {
        return asReversed()
            .firstNotNullOfOrNull { event ->
                event.content
                    ?.parts
                    ?.mapNotNull { part -> part.text }
                    ?.joinToString("\n")
                    ?.takeIf { text -> text.isNotBlank() }
            }
    }

    private fun List<Event>.recommendationsFromToolResults(): List<Product> {
        val toolResultText = asReversed()
            .flatMap { event -> event.functionResponses() }
            .firstNotNullOfOrNull { response ->
                (response.response[BaseTool.RESULT_KEY] as? String)
                    ?.takeIf { result -> result.isNotBlank() }
            }
            ?: return emptyList()

        val productIds = productRepository.allProducts().map { product -> product.id }
        val rankedIds = productIds
            .mapNotNull { id ->
                val index = toolResultText.indexOf(id)
                if (index >= 0) id to index else null
            }
            .sortedBy { (_, index) -> index }
            .map { (id, _) -> id }

        return rankedIds.mapNotNull { id ->
            productRepository.allProducts().firstOrNull { product -> product.id == id }
        }
    }

    private fun Map<String, Any?>.toTraceLines(): String {
        if (isEmpty()) return "  (empty)"

        return entries.joinToString(separator = "\n") { (key, value) ->
            "  $key = ${value.toTraceValue()}"
        }
    }

    private fun Any?.toTraceValue(): String {
        return when (this) {
            null -> "null"
            is String -> limitForTrace()
            is Collection<*> -> joinToString(
                prefix = "[",
                postfix = "]",
                limit = 3,
                truncated = "...",
            ) { item -> item.toTraceValue() }
            is Map<*, *> -> entries.joinToString(
                prefix = "{",
                postfix = "}",
                limit = 3,
                truncated = "...",
            ) { (key, value) -> "$key=${value.toTraceValue()}" }
            else -> toString()
        }
    }

    private fun String.limitForTrace(maxLength: Int = 420): String {
        val normalized = trim()
        return if (normalized.length <= maxLength) {
            normalized
        } else {
            normalized.take(maxLength) + "..."
        }
    }
}
