package com.example.shoppingagentdemo.tools

import com.example.shoppingagentdemo.data.FakeProductRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchProductsToolTest {
    private val tool = SearchProductsTool(FakeProductRepository())

    @Test
    fun searchFiltersEarphonesUnderBudget() {
        val products = tool.search(category = "earphone", maxPrice = 3000)

        assertEquals(listOf("earphone-001", "earphone-002", "earphone-004"), products.map { it.id })
        assertTrue(products.all { product -> product.category == "earphone" })
        assertTrue(products.all { product -> product.price <= 3000 })
    }

    @Test
    fun searchProductsForAgentReturnsTextContract() {
        val result = tool.searchProductsForAgent(category = "earphone", maxPrice = 3000)

        assertTrue(result.contains("earphone-002: QuietGo ANC"))
        assertTrue(result.contains("tags=bluetooth|commute|anc"))
    }
}
