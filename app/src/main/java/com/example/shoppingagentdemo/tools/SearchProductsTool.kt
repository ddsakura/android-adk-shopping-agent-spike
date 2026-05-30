package com.example.shoppingagentdemo.tools

import com.example.shoppingagentdemo.data.FakeProductRepository
import com.example.shoppingagentdemo.data.Product

class SearchProductsTool(
    private val repository: FakeProductRepository,
) {
    fun search(category: String?, maxPrice: Int?): List<Product> {
        return repository.allProducts()
            .asSequence()
            .filter { product -> category == null || product.category == category }
            .filter { product -> maxPrice == null || product.price <= maxPrice }
            .toList()
    }
}
