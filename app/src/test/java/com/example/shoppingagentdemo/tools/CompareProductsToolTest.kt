package com.example.shoppingagentdemo.tools

import com.example.shoppingagentdemo.data.FakeProductRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompareProductsToolTest {
    private val repository = FakeProductRepository()
    private val tool = CompareProductsTool()

    @Test
    fun rankPrioritizesPreferredTagThenLowerPrice() {
        val ranked = tool.rank(repository.allProducts().filter { it.category == "earphone" }, "commute")

        assertEquals(listOf("earphone-004", "earphone-001", "earphone-002", "earphone-003"), ranked.map { it.id })
    }

    @Test
    fun compareProductsForAgentExplainsPreferredTagMatches() {
        val searchResults = """
            earphone-002: QuietGo ANC, price=2990, tags=bluetooth|commute|anc
            earphone-003: BassRun Pro, price=3490, tags=bluetooth|sport|bass
        """.trimIndent()

        val result = tool.compareProductsForAgent(searchResults, "commute")

        assertTrue(result.lines().first().contains("earphone-002"))
        assertTrue(result.contains("matches commute"))
    }
}
