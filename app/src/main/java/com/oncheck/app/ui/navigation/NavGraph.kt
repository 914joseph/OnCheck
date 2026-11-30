package com.oncheck.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.ui.screens.home.HomeScreen
import com.oncheck.app.ui.screens.review.ReviewExpenseScreen
import com.oncheck.app.ui.screens.scanner.ScannerScreen

private const val HOME_ROUTE = "home"
private const val SCANNER_ROUTE = "scanner"
private const val REVIEW_ROUTE = "review"
private const val RECEIPT_DATA_KEY = "extracted_receipt"

@Composable
fun OnCheckNavGraph() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = HOME_ROUTE) {
        composable(HOME_ROUTE) {
            HomeScreen(onScanReceipt = { navController.navigate(SCANNER_ROUTE) })
        }
        composable(SCANNER_ROUTE) {
            ScannerScreen(
                onBack = { navController.popBackStack() },
                onReceiptReady = { receipt ->
                    navController.currentBackStackEntry?.savedStateHandle?.set(RECEIPT_DATA_KEY, receipt)
                    navController.navigate(REVIEW_ROUTE)
                },
            )
        }
        composable(REVIEW_ROUTE) { backStackEntry ->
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
                    navController.navigate(HOME_ROUTE) {
                        popUpTo(HOME_ROUTE) { inclusive = false }
                        launchSingleTop = true
                    }
                },
                viewModel = hiltViewModel(),
            )
        }
    }
}
