package com.happypuppy.taximeter

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import com.happypuppy.taximeter.presentation.screens.TaxiMeterScreen
import com.happypuppy.taximeter.ui.theme.TaxiMeterTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TaxiMeterTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    TaxiMeterScreen(
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}