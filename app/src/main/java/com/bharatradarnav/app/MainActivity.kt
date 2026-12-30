package com.bharatradarnav.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.bharatradarnav.feature.navigation.NavigationViewModel
import com.bharatradarnav.ui.MainScreen

class MainActivity : ComponentActivity() {
    private val viewModel: NavigationViewModel by viewModels {
        val app = application as BharatRadarApplication
        NavigationViewModel.Factory(app, app.container)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MainScreen(viewModel = viewModel) }
    }
}
