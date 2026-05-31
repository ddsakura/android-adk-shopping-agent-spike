package com.example.shoppingagentdemo.agent

object RemoteModelProvider : ModelProvider {
    private val provider = LmStudioModelProvider

    override val label: String = provider.label

    override fun getModel() = provider.getModel()
}
