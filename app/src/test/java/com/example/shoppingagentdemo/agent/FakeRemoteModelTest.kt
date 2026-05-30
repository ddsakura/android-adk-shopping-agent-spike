package com.example.shoppingagentdemo.agent

import com.google.adk.kt.models.LlmRequest
import com.google.adk.kt.types.Content
import com.google.adk.kt.types.FunctionResponse
import com.google.adk.kt.types.Part
import com.google.adk.kt.types.Role
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeRemoteModelTest {
    private val model = FakeRemoteModel()

    @Test
    fun firstCallRequestsEarphoneSearchForEarphoneInput() = runTest {
        val response = model.generateContent(
            request = LlmRequest(
                contents = listOf(Content.fromText(Role.USER, "我想找 3000 元以下適合通勤的藍牙耳機")),
            ),
        ).first()

        val functionCall = response.content?.parts?.firstOrNull()?.functionCall
        assertEquals("searchProductsForAgent", functionCall?.name)
        assertEquals("earphone", functionCall?.args?.get("category"))
        assertEquals(3000, functionCall?.args?.get("maxPrice"))
    }

    @Test
    fun firstCallUsesAnyCategoryWithoutEarphoneKeyword() = runTest {
        val response = model.generateContent(
            request = LlmRequest(
                contents = listOf(Content.fromText(Role.USER, "我想找通勤背包")),
            ),
        ).first()

        val functionCall = response.content?.parts?.firstOrNull()?.functionCall
        assertEquals("any", functionCall?.args?.get("category"))
        assertEquals(0, functionCall?.args?.get("maxPrice"))
    }

    @Test
    fun searchToolResponseRequestsCompareTool() = runTest {
        val response = model.generateContent(
            request = LlmRequest(
                contents = listOf(
                    Content(
                        role = Role.USER,
                        parts = listOf(
                            Part(
                                functionResponse = FunctionResponse(
                                    name = "searchProductsForAgent",
                                    response = mapOf("result" to "earphone-002: QuietGo ANC"),
                                ),
                            ),
                        ),
                    ),
                ),
            ),
        ).first()

        val functionCall = response.content?.parts?.firstOrNull()?.functionCall
        assertEquals("compareProductsForAgent", functionCall?.name)
        assertTrue(functionCall?.args?.get("searchResults").toString().contains("earphone-002"))
    }
}
