package com.example.shoppingagentdemo.ui

import androidx.lifecycle.ViewModel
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
    val steps: List<AgentStep> = emptyList(),
    val recommendations: List<Product> = emptyList(),
    val reason: String = "",
)

class ShoppingAgentViewModel : ViewModel() {
    private val agent = MockShoppingAgent(
        searchProductsTool = SearchProductsTool(FakeProductRepository()),
        compareProductsTool = CompareProductsTool(),
    )

    private val _uiState = MutableStateFlow(ShoppingAgentUiState())
    val uiState: StateFlow<ShoppingAgentUiState> = _uiState.asStateFlow()

    fun onInputChanged(input: String) {
        _uiState.update { state -> state.copy(input = input) }
    }

    fun submit() {
        val input = _uiState.value.input.trim()
        if (input.isEmpty()) return

        val result = agent.run(input)
        _uiState.update { state ->
            state.copy(
                steps = result.steps,
                recommendations = result.recommendations,
                reason = result.reason,
            )
        }
    }
}
