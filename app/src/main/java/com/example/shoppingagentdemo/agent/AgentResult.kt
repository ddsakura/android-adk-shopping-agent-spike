package com.example.shoppingagentdemo.agent

import com.example.shoppingagentdemo.data.Product

data class AgentResult(
    val steps: List<AgentStep>,
    val recommendations: List<Product>,
    val reason: String,
)
