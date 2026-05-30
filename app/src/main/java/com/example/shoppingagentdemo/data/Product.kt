package com.example.shoppingagentdemo.data

data class Product(
    val id: String,
    val name: String,
    val category: String,
    val price: Int,
    val tags: List<String>,
    val description: String,
)
