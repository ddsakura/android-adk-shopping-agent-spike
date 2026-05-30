package com.example.shoppingagentdemo.agent

import com.google.adk.kt.models.Model

object FakeRemoteModelProvider : ModelProvider {
    override val label: String = "Fake remote model"

    override fun getModel(): Model = FakeRemoteModel()
}
