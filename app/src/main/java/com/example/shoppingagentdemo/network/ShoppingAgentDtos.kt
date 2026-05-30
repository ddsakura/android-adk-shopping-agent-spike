package com.example.shoppingagentdemo.network

data class ShoppingAgentRequest(
    val userInput: String,
)

data class ShoppingAgentResponse(
    val steps: List<AgentStepDto>,
    val recommendations: List<ProductDto>,
    val reason: String,
)

data class AgentStepDto(
    val message: String,
)

data class ProductDto(
    val id: String,
    val name: String,
    val category: String,
    val price: Int,
    val tags: List<String>,
    val description: String,
)
