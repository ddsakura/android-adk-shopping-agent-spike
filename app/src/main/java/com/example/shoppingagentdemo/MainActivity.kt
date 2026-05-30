package com.example.shoppingagentdemo

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.shoppingagentdemo.ui.ShoppingAgentRoute
import com.example.shoppingagentdemo.ui.ShoppingAgentTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            ShoppingAgentTheme {
                ShoppingAgentRoute()
            }
        }
    }
}
