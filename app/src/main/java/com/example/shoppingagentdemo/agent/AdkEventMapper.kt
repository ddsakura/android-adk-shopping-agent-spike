package com.example.shoppingagentdemo.agent

import com.example.shoppingagentdemo.data.FakeProductRepository
import com.example.shoppingagentdemo.data.Product
import com.google.adk.kt.events.Event
import com.google.adk.kt.tools.BaseTool

class AdkEventMapper(
    private val productRepository: FakeProductRepository,
) {
    fun toSteps(events: List<Event>): List<AgentStep> {
        return events.mapNotNull { event -> event.toAgentStep() }
    }

    fun toRecommendations(events: List<Event>): List<Product> {
        val toolResultText = events.asReversed()
            .flatMap { event -> event.functionResponses() }
            .firstNotNullOfOrNull { response ->
                (response.response[BaseTool.RESULT_KEY] as? String)
                    ?.takeIf { result -> result.isNotBlank() }
            }
            ?: return emptyList()

        val products = productRepository.allProducts()
        val productIds = products.map { product -> product.id }
        val rankedIds = productIds
            .mapNotNull { id ->
                val index = toolResultText.indexOf(id)
                if (index >= 0) id to index else null
            }
            .sortedBy { (_, index) -> index }
            .map { (id, _) -> id }

        return rankedIds.mapNotNull { id ->
            products.firstOrNull { product -> product.id == id }
        }
    }

    fun finalText(events: List<Event>): String? {
        return events.asReversed()
            .firstNotNullOfOrNull { event ->
                event.content
                    ?.parts
                    ?.mapNotNull { part -> part.text }
                    ?.joinToString("\n")
                    ?.takeIf { text -> text.isNotBlank() }
            }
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
