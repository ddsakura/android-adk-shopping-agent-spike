package com.example.shoppingagentdemo.ui

import androidx.lifecycle.ViewModel
import com.example.shoppingagentdemo.agent.AdkShoppingAgent
import com.example.shoppingagentdemo.agent.AgentBackend
import com.example.shoppingagentdemo.agent.AgentResult
import com.example.shoppingagentdemo.agent.AgentStep
import com.example.shoppingagentdemo.agent.MockShoppingAgent
import com.example.shoppingagentdemo.data.FakeProductRepository
import com.example.shoppingagentdemo.data.Product
import com.example.shoppingagentdemo.tools.CompareProductsTool
import com.example.shoppingagentdemo.tools.SearchProductsTool
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ShoppingAgentUiState(
    val input: String = "我想找 3000 元以下適合通勤的藍牙耳機",
    val backend: AgentBackend = AgentBackend.Mock,
    val steps: List<AgentStep> = emptyList(),
    val recommendations: List<Product> = emptyList(),
    val reason: String = "",
)

class ShoppingAgentViewModel : ViewModel() {
    private val searchProductsTool = SearchProductsTool(FakeProductRepository())
    private val compareProductsTool = CompareProductsTool()
    private val mockAgent = MockShoppingAgent(
        searchProductsTool = searchProductsTool,
        compareProductsTool = compareProductsTool,
    )
    private val adkAgent = AdkShoppingAgent(
        searchProductsTool = searchProductsTool,
        compareProductsTool = compareProductsTool,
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

        val result = when (_uiState.value.backend) {
            AgentBackend.Mock -> mockAgent.run(input)
            AgentBackend.Adk -> runAdkSkeleton(input)
        }
        _uiState.update { state ->
            state.copy(
                steps = result.steps,
                recommendations = result.recommendations,
                reason = result.reason,
            )
        }
    }

    private fun runAdkSkeleton(input: String): AgentResult {
        val toolNames = adkAgent.tools
            .map { tool -> tool.name }
            .joinToString()

        return AgentResult(
            steps = listOf(
                AgentStep("Thinking with ADK skeleton..."),
                AgentStep("Loaded generated ADK tools: $toolNames"),
                AgentStep("ADK runner is ready, but no Model is configured yet"),
                AgentStep("Skipped model call for input: $input"),
            ),
            recommendations = emptyList(),
            reason = "ADK tool layer 已可建立，但目前尚未注入 Gemini/其他 Model，因此這個模式只驗證架構接縫，不產生商品推薦。",
        )
    }
}
