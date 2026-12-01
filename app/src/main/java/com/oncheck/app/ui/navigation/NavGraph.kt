package com.oncheck.app.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.oncheck.app.R
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.ui.screens.family.FamilyScreen
import com.oncheck.app.ui.screens.home.HomeScreen
import com.oncheck.app.ui.screens.profile.ProfileScreen
import com.oncheck.app.ui.screens.review.ReviewExpenseScreen
import com.oncheck.app.ui.screens.scanner.ScannerScreen

private const val RECEIPT_DATA_KEY = "extracted_receipt"

@Composable
fun OnCheckNavGraph() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = MainRoute) {
        composable<MainRoute> {
            MainScreen(
                onScan = { navController.navigate(ScannerRoute) },
                onAddManually = { navController.navigate(ReviewRoute) },
            )
        }
        composable<ScannerRoute> {
            ScannerScreen(
                onBack = { navController.popBackStack() },
                onManualEntry = {
                    navController.currentBackStackEntry
                        ?.savedStateHandle
                        ?.remove<ExtractedReceiptData>(RECEIPT_DATA_KEY)
                    navController.navigate(ReviewRoute)
                },
                onReceiptReady = { receipt ->
                    navController.currentBackStackEntry?.savedStateHandle?.set(RECEIPT_DATA_KEY, receipt)
                    navController.navigate(ReviewRoute)
                },
            )
        }
        composable<ReviewRoute> { backStackEntry ->
            val initialReceipt =
                remember(backStackEntry) {
                    navController.previousBackStackEntry
                        ?.savedStateHandle
                        ?.get<ExtractedReceiptData>(RECEIPT_DATA_KEY)
                }
            ReviewExpenseScreen(
                initialReceipt = initialReceipt,
                onBack = { navController.popBackStack() },
                onSaved = {
                    navController.navigate(MainRoute) {
                        popUpTo<MainRoute> { inclusive = false }
                        launchSingleTop = true
                    }
                },
                viewModel = hiltViewModel(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(
    onScan: () -> Unit,
    onAddManually: () -> Unit,
) {
    val tabNavController = rememberNavController()
    val backStackEntry by tabNavController.currentBackStackEntryAsState()
    val selectedTab =
        when {
            backStackEntry?.destination?.hasRoute<HomeRoute>() == true -> TopTab.Home
            backStackEntry?.destination?.hasRoute<FamilyRoute>() == true -> TopTab.Family
            backStackEntry?.destination?.hasRoute<ProfileRoute>() == true -> TopTab.Profile
            else -> TopTab.Home
        }

    Scaffold(
        bottomBar = {
            OnCheckBottomBar(
                selected = selectedTab,
                onSelect = { tab ->
                    tabNavController.navigate(tab.route) {
                        popUpTo(tabNavController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onScan) {
                Icon(
                    Icons.Filled.PhotoCamera,
                    contentDescription = stringResource(R.string.action_scan),
                )
            }
        },
        floatingActionButtonPosition = FabPosition.Center,
    ) { padding ->
        NavHost(
            navController = tabNavController,
            startDestination = HomeRoute,
            modifier = Modifier.padding(padding),
        ) {
            composable<HomeRoute> { HomeScreen(onAddManually = onAddManually) }
            composable<FamilyRoute> { FamilyScreen() }
            composable<ProfileRoute> { ProfileScreen() }
        }
    }
}
