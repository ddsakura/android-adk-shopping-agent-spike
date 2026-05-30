package com.example.shoppingagentdemo.tools

import com.example.shoppingagentdemo.data.Product
import com.google.adk.kt.annotations.Param
import com.google.adk.kt.annotations.Tool

class CompareProductsTool {
    fun rank(products: List<Product>, preferredTag: String?): List<Product> {
        return products.sortedWith(
            compareByDescending<Product> { product ->
                if (preferredTag != null && preferredTag in product.tags) 1 else 0
            }.thenBy { product -> product.price },
        )
    }

    /**
     * Compare search results and explain which products best match a preferred tag.
     */
    @Tool(
        name = "compare_products",
        description = "Compare search result text and explain which products best match a preferred tag.",
    )
    fun compareProductsForAgent(
        @Param("Search result text returned by search_products.")
        searchResults: String,
        @Param("Preferred product tag, such as commute. Leave null if there is no preference.")
        preferredTag: String,
    ): String {
        val lines = searchResults
            .lineSequence()
            .filter { line -> line.isNotBlank() }
            .toList()

        if (lines.isEmpty()) {
            return "No candidate products to compare."
        }

        val normalizedPreferredTag = preferredTag.takeUnless { it.isBlank() || it == "none" }
        val ranked = if (normalizedPreferredTag == null) {
            lines
        } else {
            lines.sortedByDescending { line -> "tags=" in line && normalizedPreferredTag in line }
        }

        return ranked.take(3).joinToString(separator = "\n") { line ->
            if (normalizedPreferredTag != null && normalizedPreferredTag in line) {
                "$line -- recommended because it matches $normalizedPreferredTag."
            } else {
                "$line -- recommended as a reasonable candidate from the search result."
            }
        }
    }
}
