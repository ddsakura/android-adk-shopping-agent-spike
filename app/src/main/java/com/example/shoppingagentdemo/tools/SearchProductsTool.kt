package com.example.shoppingagentdemo.tools

import com.example.shoppingagentdemo.data.FakeProductRepository
import com.example.shoppingagentdemo.data.Product
import com.google.adk.kt.annotations.Param
import com.google.adk.kt.annotations.Tool

class SearchProductsTool(
    private val repository: FakeProductRepository,
) {
    fun search(
        category: String?,
        maxPrice: Int?,
    ): List<Product> {
        return repository.allProducts()
            .asSequence()
            .filter { product -> category == null || product.category == category }
            .filter { product -> maxPrice == null || product.price <= maxPrice }
            .toList()
    }

    /**
     * Search hardcoded shopping products by category and optional maximum price.
     */
    @Tool(
        name = "search_products",
        description = "Search hardcoded shopping products by category and optional maximum price.",
    )
    fun searchProductsForAgent(
        @Param("Product category to search. Use earphone for Bluetooth earbuds, or any for all categories.")
        category: String,
        @Param("Maximum product price in local currency. Use 0 if there is no budget.")
        maxPrice: Int,
    ): String {
        val normalizedCategory = category.takeUnless { it.isBlank() || it == "any" }
        val normalizedMaxPrice = maxPrice.takeIf { it > 0 }

        return search(
            category = normalizedCategory,
            maxPrice = normalizedMaxPrice,
        ).joinToString(separator = "\n") { product ->
            "${product.id}: ${product.name}, price=${product.price}, tags=${product.tags.joinToString("|")}, description=${product.description}"
        }
    }
}
