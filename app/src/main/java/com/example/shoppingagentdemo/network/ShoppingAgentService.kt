package com.example.shoppingagentdemo.network

interface ShoppingAgentService {
    suspend fun runAgent(request: ShoppingAgentRequest): ShoppingAgentResponse
}
