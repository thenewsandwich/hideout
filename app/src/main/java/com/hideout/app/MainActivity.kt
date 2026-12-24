package com.hideout.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.hideout.app.ui.HideoutApp
import com.hideout.app.ui.HideoutViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: HideoutViewModel by viewModels {
        HideoutViewModel.factory((application as HideoutApplication).repository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HideoutApp(viewModel = viewModel, activity = this)
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.syncAfterPlay()
    }
}
