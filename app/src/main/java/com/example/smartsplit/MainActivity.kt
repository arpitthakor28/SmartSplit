package com.example.smartsplit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.smartsplit.ui.SmartSplitAppRoot
import com.example.smartsplit.ui.theme.SmartSplitTheme
import com.example.smartsplit.ui.viewmodel.SmartSplitViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val deepLinkInviteCode = intent?.data?.takeIf {
            it.scheme == "smartsplit" && it.host == "join"
        }?.let { uri ->
            uri.getQueryParameter("d")?.trim()?.takeIf { it.isNotEmpty() }
                ?: uri.lastPathSegment?.trim()?.takeIf { it.isNotEmpty() }
        }

        setContent {
            val viewModel: SmartSplitViewModel = hiltViewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            SmartSplitTheme {
                SmartSplitAppRoot(
                    state = uiState,
                    viewModel = viewModel,
                    initialInviteCode = deepLinkInviteCode
                )
            }
        }
    }
}
