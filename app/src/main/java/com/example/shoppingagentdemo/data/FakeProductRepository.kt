package com.example.shoppingagentdemo.data

class FakeProductRepository {
    private val products = listOf(
        Product(
            id = "earphone-001",
            name = "MetroBuds Lite",
            category = "earphone",
            price = 1890,
            tags = listOf("bluetooth", "commute", "lightweight"),
            description = "輕巧真無線耳機，通勤配戴穩定，支援環境音模式。",
        ),
        Product(
            id = "earphone-002",
            name = "QuietGo ANC",
            category = "earphone",
            price = 2990,
            tags = listOf("bluetooth", "commute", "anc"),
            description = "主動降噪藍牙耳機，適合捷運、公車與辦公室使用。",
        ),
        Product(
            id = "earphone-003",
            name = "BassRun Pro",
            category = "earphone",
            price = 3490,
            tags = listOf("bluetooth", "sport", "bass"),
            description = "低音較強，防汗設計，適合運動與戶外使用。",
        ),
        Product(
            id = "earphone-004",
            name = "DailyPods Mini",
            category = "earphone",
            price = 1290,
            tags = listOf("bluetooth", "budget", "commute"),
            description = "入門藍牙耳機，續航中等，價格友善。",
        ),
        Product(
            id = "backpack-001",
            name = "City Pack 20L",
            category = "bag",
            price = 2200,
            tags = listOf("commute", "water-resistant"),
            description = "適合日常通勤的防潑水背包。",
        ),
    )

    fun allProducts(): List<Product> = products
}
