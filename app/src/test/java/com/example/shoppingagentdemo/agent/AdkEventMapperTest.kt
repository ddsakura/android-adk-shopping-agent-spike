package com.example.shoppingagentdemo.agent

import com.example.shoppingagentdemo.data.FakeProductRepository
import com.google.adk.kt.events.Event
import com.google.adk.kt.tools.BaseTool
import com.google.adk.kt.types.Content
import com.google.adk.kt.types.FunctionCall
import com.google.adk.kt.types.FunctionResponse
import com.google.adk.kt.types.Part
import com.google.adk.kt.types.Role
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AdkEventMapperTest {
    private val mapper = AdkEventMapper(FakeProductRepository())

    @Test
    fun mapsFunctionCallAndResponseToTraceSteps() {
        val events = listOf(
            Event(
                author = "shopping_agent",
                content = Content(
                    role = Role.MODEL,
                    parts = listOf(
                        Part(
                            functionCall = FunctionCall(
                                name = "searchProductsForAgent",
                                args = mapOf("category" to "earphone", "maxPrice" to 3000),
                            ),
                        ),
                    ),
                ),
            ),
            Event(
                author = Role.USER,
                content = Content(
                    role = Role.USER,
                    parts = listOf(
                        Part(
                            functionResponse = FunctionResponse(
                                name = "searchProductsForAgent",
                                response = mapOf(BaseTool.RESULT_KEY to "earphone-002: QuietGo ANC"),
                            ),
                        ),
                    ),
                ),
            ),
        )

        val steps = mapper.toSteps(events).map { it.message }

        assertTrue(steps[0].contains("Model requested tool: searchProductsForAgent"))
        assertTrue(steps[0].contains("category = earphone"))
        assertTrue(steps[1].contains("Tool executed: searchProductsForAgent"))
        assertTrue(steps[1].contains("earphone-002"))
    }

    @Test
    fun extractsRecommendationsFromLatestToolResult() {
        val events = listOf(
            Event(
                author = Role.USER,
                content = Content(
                    role = Role.USER,
                    parts = listOf(
                        Part(
                            functionResponse = FunctionResponse(
                                name = "compareProductsForAgent",
                                response = mapOf(
                                    BaseTool.RESULT_KEY to """
                                        earphone-002: QuietGo ANC -- recommended because it matches commute.
                                        earphone-004: DailyPods Mini -- recommended because it matches commute.
                                    """.trimIndent(),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        )

        assertEquals(listOf("earphone-002", "earphone-004"), mapper.toRecommendations(events).map { it.id })
    }

    @Test
    fun extractsFinalModelText() {
        val events = listOf(
            Event(
                author = "shopping_agent",
                content = Content.fromText(Role.MODEL, "推薦 QuietGo ANC。"),
            ),
        )

        assertEquals("推薦 QuietGo ANC。", mapper.finalText(events))
    }
}
