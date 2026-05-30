package com.example.shoppingagentdemo.agent

import com.google.adk.kt.models.Model

interface ModelProvider {
    val label: String

    fun getModel(): Model?
}

object NoModelProvider : ModelProvider {
    override val label: String = "No model configured"

    override fun getModel(): Model? = null
}
