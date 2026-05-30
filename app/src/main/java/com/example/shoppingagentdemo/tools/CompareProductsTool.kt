package com.example.shoppingagentdemo.tools

import com.example.shoppingagentdemo.data.Product

class CompareProductsTool {
    fun rank(products: List<Product>, preferredTag: String?): List<Product> {
        return products.sortedWith(
            compareByDescending<Product> { product ->
                if (preferredTag != null && preferredTag in product.tags) 1 else 0
            }.thenBy { product -> product.price },
        )
    }
}
