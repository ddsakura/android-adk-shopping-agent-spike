package com.example.shoppingagentdemo.network

class FakeShoppingAgentService : ShoppingAgentService {
    override suspend fun runAgent(request: ShoppingAgentRequest): ShoppingAgentResponse {
        return ShoppingAgentResponse(
            steps = listOf(
                AgentStepDto("Sending request to server proxy"),
                AgentStepDto("Server proxy owns Gemini/API credentials"),
                AgentStepDto("Calling backend ShoppingAgent workflow"),
                AgentStepDto("Received fake proxy response for: ${request.userInput}"),
            ),
            recommendations = listOf(
                ProductDto(
                    id = "earphone-002",
                    name = "QuietGo ANC",
                    category = "earphone",
                    price = 2990,
                    tags = listOf("bluetooth", "commute", "anc"),
                    description = "主動降噪藍牙耳機，適合捷運、公車與辦公室使用。",
                ),
            ),
            reason = "這是 fake server proxy 回應，用來驗證 Android app 不持有 Gemini API key 的資料流。",
        )
    }
}
