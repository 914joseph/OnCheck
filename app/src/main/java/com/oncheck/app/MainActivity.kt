package com.oncheck.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.oncheck.app.domain.model.SharedExpenseNotification
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.navigation.AppStartViewModel
import com.oncheck.app.ui.navigation.OnCheckNavGraph
import com.oncheck.app.ui.navigation.PendingExpenseShareLink
import com.oncheck.app.ui.navigation.PendingInviteLink
import com.oncheck.app.ui.navigation.PendingRecoveryLink
import com.oncheck.app.ui.navigation.PendingSharedExpense
import com.oncheck.app.ui.theme.OnCheckTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val appStartViewModel: AppStartViewModel by viewModels()

    @Inject lateinit var pendingRecoveryLink: PendingRecoveryLink

    @Inject lateinit var pendingInviteLink: PendingInviteLink

    @Inject lateinit var pendingExpenseShareLink: PendingExpenseShareLink

    @Inject lateinit var pendingSharedExpense: PendingSharedExpense

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        pendingRecoveryLink.offer(intent?.dataString)
        pendingInviteLink.offer(intent?.dataString)
        pendingExpenseShareLink.offer(intent?.dataString)
        pendingSharedExpense.offer(intent?.getStringExtra(SharedExpenseNotification.EXTRA_ID))
        splashScreen.setKeepOnScreenCondition { appStartViewModel.start.value is UiState.Loading }
        enableEdgeToEdge()
        setContent {
            OnCheckTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    OnCheckNavGraph()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingRecoveryLink.offer(intent.dataString)
        pendingInviteLink.offer(intent.dataString)
        pendingExpenseShareLink.offer(intent.dataString)
        pendingSharedExpense.offer(intent.getStringExtra(SharedExpenseNotification.EXTRA_ID))
    }
}
