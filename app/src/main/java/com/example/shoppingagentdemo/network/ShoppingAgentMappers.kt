package com.example.shoppingagentdemo.network

import com.example.shoppingagentdemo.agent.AgentResult
import com.example.shoppingagentdemo.agent.AgentStep
import com.example.shoppingagentdemo.data.Product

fun ShoppingAgentResponse.toAgentResult(): AgentResult {
    return AgentResult(
        steps = steps.map { step -> AgentStep(step.message) },
        recommendations = recommendations.map { product -> product.toProduct() },
        reason = reason,
    )
}

private fun ProductDto.toProduct(): Product {
    return Product(
        id = id,
        name = name,
        category = category,
        price = price,
        tags = tags,
        description = description,
    )
}
