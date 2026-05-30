package com.example.shoppingagentdemo.agent

import com.example.shoppingagentdemo.tools.CompareProductsTool
import com.example.shoppingagentdemo.tools.SearchProductsTool
import com.example.shoppingagentdemo.tools.generatedTools
import com.google.adk.kt.tools.FunctionTool

object AdkToolRegistry {
    fun createTools(
        searchProductsTool: SearchProductsTool,
        compareProductsTool: CompareProductsTool,
    ): List<FunctionTool> {
        return searchProductsTool.generatedTools() + compareProductsTool.generatedTools()
    }
}
