package com.example.shoppingagentdemo.agent

import com.example.shoppingagentdemo.tools.CompareProductsTool
import com.example.shoppingagentdemo.tools.SearchProductsTool
import com.google.adk.kt.agents.Instruction
import com.google.adk.kt.agents.LlmAgent
import com.google.adk.kt.models.Model
import com.google.adk.kt.runners.InMemoryRunner
import com.google.adk.kt.tools.FunctionTool

class AdkShoppingAgent(
    private val searchProductsTool: SearchProductsTool,
    private val compareProductsTool: CompareProductsTool,
) {
    val tools: List<FunctionTool>
        get() = AdkToolRegistry.createTools(
            searchProductsTool = searchProductsTool,
            compareProductsTool = compareProductsTool,
        )

    fun createRunner(model: Model): InMemoryRunner {
        val agent = LlmAgent(
            name = "shopping_agent",
            model = model,
            description = "Recommends shopping products from a small local catalog.",
            instruction = Instruction(
                """
                You are a shopping assistant inside an Android spike app.
                Use searchProductsForAgent to find catalog items.
                Use compareProductsForAgent to rank candidates when the user mentions a preference.
                Keep recommendations concise and explain the reason in Traditional Chinese.
                """.trimIndent(),
            ),
            tools = tools,
        )

        return InMemoryRunner(
            agent = agent,
            appName = "ShoppingAgentDemo",
        )
    }
}
