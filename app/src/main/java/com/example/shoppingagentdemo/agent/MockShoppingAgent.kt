package com.example.shoppingagentdemo.agent

import com.example.shoppingagentdemo.tools.CompareProductsTool
import com.example.shoppingagentdemo.tools.SearchProductsTool

class MockShoppingAgent(
    private val searchProductsTool: SearchProductsTool,
    private val compareProductsTool: CompareProductsTool,
) {
    fun run(userInput: String): AgentResult {
        val category = parseCategory(userInput)
        val maxPrice = parseMaxPrice(userInput)
        val preferredTag = if ("通勤" in userInput) "commute" else null

        val steps = mutableListOf<AgentStep>()
        steps += AgentStep("Thinking...")
        steps += AgentStep(
            "Calling SearchProductsTool(category=${category ?: "any"}, maxPrice=${maxPrice ?: "none"})",
        )

        val candidates = searchProductsTool.search(category = category, maxPrice = maxPrice)
        steps += AgentStep("Found ${candidates.size} products")
        steps += AgentStep(
            "Calling CompareProductsTool(preferredTag=${preferredTag ?: "none"})",
        )

        val recommendations = compareProductsTool.rank(candidates, preferredTag).take(3)
        steps += AgentStep("Selected ${recommendations.size} recommendations")

        val reason = buildReason(category, maxPrice, preferredTag, recommendations.isNotEmpty())
        return AgentResult(
            steps = steps,
            recommendations = recommendations,
            reason = reason,
        )
    }

    private fun parseCategory(input: String): String? {
        return when {
            "藍牙耳機" in input || "耳機" in input -> "earphone"
            else -> null
        }
    }

    private fun parseMaxPrice(input: String): Int? {
        val directBudget = Regex("""(\d{3,6})\s*元?\s*(以下|內|以內)""")
            .find(input)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()

        if (directBudget != null) return directBudget

        return when {
            "三千" in input && ("以下" in input || "以內" in input || "內" in input) -> 3000
            "3000" in input && ("以下" in input || "以內" in input || "內" in input) -> 3000
            else -> null
        }
    }

    private fun buildReason(
        category: String?,
        maxPrice: Int?,
        preferredTag: String?,
        hasRecommendations: Boolean,
    ): String {
        if (!hasRecommendations) {
            return "目前 hardcode 商品中找不到完全符合條件的選項，可以放寬預算或品類再試一次。"
        }

        val constraints = buildList {
            if (category == "earphone") add("耳機品類")
            if (maxPrice != null) add("價格不超過 $maxPrice 元")
            if (preferredTag == "commute") add("通勤情境優先")
        }

        return if (constraints.isEmpty()) {
            "依目前商品資料，先用價格與標籤做簡單排序後推薦。"
        } else {
            "依據${constraints.joinToString("、")}，優先推薦符合條件且價格較合理的商品。"
        }
    }
}
