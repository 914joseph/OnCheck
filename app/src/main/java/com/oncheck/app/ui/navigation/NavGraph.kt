package com.oncheck.app.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.oncheck.app.R
import com.oncheck.app.domain.model.ExpenseShareLink
import com.oncheck.app.domain.model.ExtractedReceiptData
import com.oncheck.app.domain.model.NotificationTarget
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.screens.account.AccountSettingsScreen
import com.oncheck.app.ui.screens.account.ChangeEmailScreen
import com.oncheck.app.ui.screens.account.ChangePasswordScreen
import com.oncheck.app.ui.screens.account.DeleteAccountScreen
import com.oncheck.app.ui.screens.appearance.AppearanceScreen
import com.oncheck.app.ui.screens.auth.ForgotPasswordScreen
import com.oncheck.app.ui.screens.auth.ResetPasswordScreen
import com.oncheck.app.ui.screens.auth.SignInScreen
import com.oncheck.app.ui.screens.auth.SignUpScreen
import com.oncheck.app.ui.screens.detail.ExpenseDetailScreen
import com.oncheck.app.ui.screens.eventos.EventCategoryLimitScreen
import com.oncheck.app.ui.screens.eventos.EventContributionScreen
import com.oncheck.app.ui.screens.eventos.EventCreateScreen
import com.oncheck.app.ui.screens.eventos.EventDetailScreen
import com.oncheck.app.ui.screens.eventos.EventLimitsScreen
import com.oncheck.app.ui.screens.eventos.EventListScreen
import com.oncheck.app.ui.screens.eventos.EventStageFormScreen
import com.oncheck.app.ui.screens.eventos.StageExpenseRequest
import com.oncheck.app.ui.screens.family.FamilyFormScreen
import com.oncheck.app.ui.screens.family.FamilyInvitePromptHost
import com.oncheck.app.ui.screens.family.FamilyInviteViewModel
import com.oncheck.app.ui.screens.family.FamilyListViewModel
import com.oncheck.app.ui.screens.family.FamilyManageScreen
import com.oncheck.app.ui.screens.family.FamilyScreen
import com.oncheck.app.ui.screens.family.expense.FamilyExpenseCreateScreen
import com.oncheck.app.ui.screens.family.expense.FamilyExpenseDetailScreen
import com.oncheck.app.ui.screens.family.expense.FamilyExpensePayScreen
import com.oncheck.app.ui.screens.family.expense.FamilyExpenseSplitScreen
import com.oncheck.app.ui.screens.guestmigration.GuestMigrationDialog
import com.oncheck.app.ui.screens.guestmigration.GuestMigrationViewModel
import com.oncheck.app.ui.screens.history.HistoryScreen
import com.oncheck.app.ui.screens.home.HomeScreen
import com.oncheck.app.ui.screens.notifications.NotificationBellViewModel
import com.oncheck.app.ui.screens.notifications.NotificationDrawer
import com.oncheck.app.ui.screens.notifications.NotificationsScreen
import com.oncheck.app.ui.screens.notifications.ReminderPreferencesScreen
import com.oncheck.app.ui.screens.profile.ProfileScreen
import com.oncheck.app.ui.screens.review.ExpenseEditScreen
import com.oncheck.app.ui.screens.review.ReviewExpenseScreen
import com.oncheck.app.ui.screens.scanner.ScannerScreen
import com.oncheck.app.ui.screens.settings.SettingsAboutScreen
import com.oncheck.app.ui.screens.settings.SettingsDataScreen
import com.oncheck.app.ui.screens.settings.SettingsLicenseDetailScreen
import com.oncheck.app.ui.screens.settings.SettingsLicensesScreen
import com.oncheck.app.ui.screens.settings.SettingsPrivacyScreen
import com.oncheck.app.ui.screens.settings.SettingsScreen
import com.oncheck.app.ui.screens.share.SharedNoteScreen
import com.oncheck.app.ui.screens.trash.TrashScreen
import com.oncheck.app.ui.screens.welcome.WelcomeScreen

private const val RECEIPT_DATA_KEY = "extracted_receipt"
private const val DELETED_EXPENSE_ID_KEY = "deleted_expense_id"
private const val OFFER_GUEST_MIGRATION_KEY = "offer_guest_migration"
private const val OPEN_FAMILY_TAB_KEY = "open_family_tab"

@Composable
fun OnCheckNavGraph(appStartViewModel: AppStartViewModel = hiltViewModel()) {
    val start by appStartViewModel.start.collectAsStateWithLifecycle()
    // A splash cobre a tela enquanto a sessão carrega; o NavHost só nasce com a primeira tela decidida.
    val appStart = (start as? UiState.Success)?.data ?: return
    val navController = rememberNavController()
    val recoveryLinks: RecoveryDeepLinkViewModel = hiltViewModel()
    val recoveryLink by recoveryLinks.link.collectAsStateWithLifecycle()
    val inviteViewModel: FamilyInviteViewModel = hiltViewModel()
    val pendingSharedExpense: PendingSharedExpenseViewModel = hiltViewModel()
    val pendingSharedExpenseId by pendingSharedExpense.expenseId.collectAsStateWithLifecycle()
    val pendingExpenseShare: PendingExpenseShareViewModel = hiltViewModel()
    val pendingExpenseShareLink by pendingExpenseShare.link.collectAsStateWithLifecycle()
    LaunchedEffect(recoveryLink) {
        if (recoveryLink != null) {
            navController.navigate(ResetPasswordRoute) { launchSingleTop = true }
        }
    }
    // A Home não está composta quando o toque chega em outra rota, como Lembretes.
    LaunchedEffect(pendingSharedExpenseId) {
        val id = pendingSharedExpenseId ?: return@LaunchedEffect
        pendingSharedExpense.consume()
        navController.navigate(FamilyExpenseDetailRoute(id)) { launchSingleTop = true }
    }
    LaunchedEffect(pendingExpenseShareLink) {
        when (val share = pendingExpenseShareLink) {
            is ExpenseShareLink.Token -> {
                pendingExpenseShare.consume()
                navController.navigate(SharedNoteRoute(token = share.token)) { launchSingleTop = true }
            }
            ExpenseShareLink.Invalid -> {
                pendingExpenseShare.consume()
                navController.navigate(SharedNoteRoute(invalid = true)) { launchSingleTop = true }
            }
            else -> Unit
        }
    }
    NavHost(
        navController = navController,
        startDestination = if (appStart == AppStart.Welcome) WelcomeRoute else MainRoute,
    ) {
        composable<WelcomeRoute> {
            WelcomeScreen(
                onSignIn = { navController.navigate(SignInRoute) },
                onSignUp = { navController.navigate(SignUpRoute) },
                onGuestReady = { navController.enterMain() },
            )
        }
        composable<SignInRoute> {
            SignInScreen(
                onBack = { navController.popBackStack() },
                onSignedIn = { navController.afterAuth(offerGuestMigration = true) },
                // Troca de tela em vez de empilhar: o voltar do sistema não passa pelas duas.
                onGoToSignUp = {
                    navController.navigate(SignUpRoute) { popUpTo<SignInRoute> { inclusive = true } }
                },
                onForgotPassword = { navController.navigate(ForgotPasswordRoute) },
            )
        }
        composable<ForgotPasswordRoute> {
            ForgotPasswordScreen(
                onBack = { navController.popBackStack() },
                onGoToSignIn = { navController.openSignIn() },
            )
        }
        composable<ResetPasswordRoute> {
            ResetPasswordScreen(
                onBack = { navController.popBackStack() },
                onFinished = { navController.openSignIn() },
                onRequestAgain = {
                    navController.navigate(ForgotPasswordRoute) {
                        popUpTo<ResetPasswordRoute> { inclusive = true }
                    }
                },
            )
        }
        composable<SignUpRoute> {
            SignUpScreen(
                onBack = { navController.popBackStack() },
                onSignedIn = { navController.afterAuth(offerGuestMigration = true) },
                onGoToSignIn = {
                    navController.navigate(SignInRoute) { popUpTo<SignUpRoute> { inclusive = true } }
                },
            )
        }
        composable<MainRoute> { backStackEntry ->
            val deletedExpenseId by
                backStackEntry.savedStateHandle
                    .getStateFlow<String?>(DELETED_EXPENSE_ID_KEY, null)
                    .collectAsStateWithLifecycle()
            val offerGuestMigration by
                backStackEntry.savedStateHandle
                    .getStateFlow(OFFER_GUEST_MIGRATION_KEY, false)
                    .collectAsStateWithLifecycle()
            val openFamilyTab by
                backStackEntry.savedStateHandle
                    .getStateFlow(OPEN_FAMILY_TAB_KEY, false)
                    .collectAsStateWithLifecycle()
            MainScreen(
                onScan = { navController.navigate(ScannerRoute) },
                onAddManually = { navController.navigate(ReviewRoute) },
                onEvents = { navController.navigate(EventListRoute) },
                onHistory = { navController.navigate(HistoryRoute) },
                onTrash = { navController.navigate(TrashRoute) },
                onNotifications = { navController.navigate(NotificationsRoute) },
                onSignIn = { navController.navigate(SignInRoute) },
                onManageAccount = { navController.navigate(AccountSettingsRoute) },
                onSettings = { navController.navigate(SettingsRoute) },
                onExpenseClick = { id -> navController.navigate(ExpenseDetailRoute(id)) },
                onSharedExpenseClick = { id -> navController.navigate(FamilyExpenseDetailRoute(id)) },
                deletedExpenseId = deletedExpenseId,
                onUndoConsumed = { backStackEntry.savedStateHandle[DELETED_EXPENSE_ID_KEY] = null },
                offerGuestMigration = offerGuestMigration,
                onGuestMigrationOfferConsumed = {
                    backStackEntry.savedStateHandle[OFFER_GUEST_MIGRATION_KEY] = false
                },
                openFamilyTab = openFamilyTab,
                onFamilyTabConsumed = {
                    backStackEntry.savedStateHandle[OPEN_FAMILY_TAB_KEY] = false
                },
                onCreateFamily = { navController.navigate(FamilyCreateRoute) },
                onOpenFamily = { id -> navController.navigate(FamilyManageRoute(id)) },
                onRedeemInvite = inviteViewModel::open,
            )
        }
        composable<EventListRoute> {
            EventListScreen(
                onBack = { navController.popBackStack() },
                onCreate = { navController.navigate(EventCreateRoute()) },
                onOpen = { id -> navController.navigate(EventDetailRoute(id)) },
            )
        }
        composable<EventCreateRoute> {
            EventCreateScreen(
                onBack = { navController.popBackStack() },
                onSaved = { id ->
                    navController.navigate(EventDetailRoute(id)) {
                        popUpTo<EventCreateRoute> { inclusive = true }
                    }
                },
            )
        }
        composable<EventDetailRoute> {
            EventDetailScreen(
                onBack = { navController.popBackStack() },
                onAddStage = { seriesId -> navController.navigate(EventStageCreateRoute(seriesId)) },
                onEditStage = { seriesId, stageId ->
                    navController.navigate(EventStageEditRoute(seriesId, stageId))
                },
                onDefineLimits = { seriesId -> navController.navigate(EventLimitsRoute(seriesId)) },
                onAddCategoryLimit = { seriesId ->
                    navController.navigate(EventCategoryLimitRoute(seriesId))
                },
                onAddContribution = { seriesId ->
                    navController.navigate(EventContributionRoute(seriesId))
                },
                onOpenSharedExpense = { expenseId ->
                    navController.navigate(FamilyExpenseDetailRoute(expenseId))
                },
            )
        }
        composable<EventContributionRoute> {
            EventContributionScreen(
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
            )
        }
        composable<EventLimitsRoute> {
            EventLimitsScreen(
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
            )
        }
        composable<EventCategoryLimitRoute> {
            EventCategoryLimitScreen(
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
            )
        }
        composable<EventStageCreateRoute> {
            EventStageFormScreen(
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
                onCreateSharedExpense = { request -> navController.createStageExpense(request) },
            )
        }
        composable<EventStageEditRoute> {
            EventStageFormScreen(
                onBack = { navController.popBackStack() },
                onSaved = { navController.popBackStack() },
                onCreateSharedExpense = { request -> navController.createStageExpense(request) },
            )
        }
        composable<HistoryRoute> {
            HistoryScreen(
                onBack = { navController.popBackStack() },
                onExpenseClick = { id -> navController.navigate(ExpenseDetailRoute(id)) },
            )
        }
        composable<TrashRoute> {
            TrashScreen(onBack = { navController.popBackStack() })
        }
        composable<NotificationsRoute> {
            NotificationsScreen(
                onBack = { navController.popBackStack() },
                onOpenExpense = { id -> navController.navigate(ExpenseDetailRoute(id)) },
                onOpenSharedExpense = { id -> navController.navigate(FamilyExpenseDetailRoute(id)) },
                onOpenFamily = {
                    navController.getBackStackEntry<MainRoute>().savedStateHandle[OPEN_FAMILY_TAB_KEY] = true
                    navController.popBackStack()
                },
                onOpenReminders = { navController.navigate(ReminderPreferencesRoute) },
            )
        }
        composable<ReminderPreferencesRoute> {
            ReminderPreferencesScreen(onBack = { navController.popBackStack() })
        }
        composable<AppearanceRoute> {
            AppearanceScreen(onBack = { navController.popBackStack() })
        }
        composable<SettingsRoute> {
            SettingsScreen(
                onBack = { navController.popBackStack() },
                onManageAccount = { navController.navigate(AccountSettingsRoute) },
                onSignIn = { navController.navigate(SignInRoute) },
                onAppearance = { navController.navigate(AppearanceRoute) },
                onNotifications = { navController.navigate(ReminderPreferencesRoute) },
                onData = { navController.navigate(SettingsDataRoute) },
                onAbout = { navController.navigate(SettingsAboutRoute) },
            )
        }
        composable<SettingsDataRoute> {
            SettingsDataScreen(onBack = { navController.popBackStack() })
        }
        composable<SettingsAboutRoute> {
            SettingsAboutScreen(
                onBack = { navController.popBackStack() },
                onLicenses = { navController.navigate(SettingsLicensesRoute) },
                onPrivacy = { navController.navigate(SettingsPrivacyRoute) },
            )
        }
        composable<SettingsLicensesRoute> {
            SettingsLicensesScreen(
                onBack = { navController.popBackStack() },
                onOpenLicense = { id -> navController.navigate(SettingsLicenseRoute(id)) },
            )
        }
        composable<SettingsLicenseRoute> { entry ->
            val route = entry.toRoute<SettingsLicenseRoute>()
            SettingsLicenseDetailScreen(
                libraryId = route.libraryId,
                onBack = { navController.popBackStack() },
            )
        }
        composable<SettingsPrivacyRoute> {
            SettingsPrivacyScreen(onBack = { navController.popBackStack() })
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
                onSplitWithFamily = { title, amountCents, date ->
                    navController.navigate(
                        FamilyExpenseCreateRoute(
                            title = title,
                            amountCents = amountCents,
                            date = date,
                        ),
                    )
                },
                viewModel = hiltViewModel(),
            )
        }
        composable<SharedNoteRoute> {
            SharedNoteScreen(
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(MainRoute) {
                            popUpTo(navController.graph.id) { inclusive = true }
                        }
                    }
                },
                onSignIn = { navController.navigate(SignInRoute) },
                onImported = { id ->
                    navController.navigate(MainRoute) { launchSingleTop = true }
                    navController.navigate(ExpenseDetailRoute(id))
                },
            )
        }
        composable<ExpenseDetailRoute> {
            ExpenseDetailScreen(
                onBack = { navController.popBackStack() },
                onEdit = { id -> navController.navigate(ExpenseEditRoute(id)) },
                onDeleted = { id ->
                    navController
                        .getBackStackEntry<MainRoute>()
                        .savedStateHandle[DELETED_EXPENSE_ID_KEY] = id
                    navController.popBackStack()
                },
            )
        }
        composable<ExpenseEditRoute> {
            ExpenseEditScreen(
                onSaved = { navController.popBackStack() },
                onCancel = { navController.popBackStack() },
            )
        }
        composable<AccountSettingsRoute> {
            AccountSettingsScreen(
                onBack = { navController.popBackStack() },
                onChangeEmail = { navController.navigate(ChangeEmailRoute) },
                onChangePassword = { navController.navigate(ChangePasswordRoute) },
                onDeleteAccount = { navController.navigate(DeleteAccountRoute) },
                onSessionEnded = { navController.enterMain() },
            )
        }
        composable<ChangeEmailRoute> {
            ChangeEmailScreen(
                onBack = { navController.popBackStack() },
                onSessionEnded = { navController.enterMain() },
            )
        }
        composable<ChangePasswordRoute> {
            ChangePasswordScreen(
                onBack = { navController.popBackStack() },
                onSessionEnded = { navController.enterMain() },
            )
        }
        composable<DeleteAccountRoute> {
            DeleteAccountScreen(
                onBack = { navController.popBackStack() },
                onContinue = { navController.enterMain() },
            )
        }
        composable<FamilyCreateRoute> {
            FamilyFormScreen(
                onBack = { navController.popBackStack() },
                onSaved = { id ->
                    navController.navigate(FamilyManageRoute(id)) {
                        popUpTo<FamilyCreateRoute> { inclusive = true }
                    }
                },
            )
        }
        composable<FamilyEditRoute> {
            FamilyFormScreen(
                onBack = { navController.popBackStack() },
                onSaved = { _ -> navController.popBackStack() },
            )
        }
        composable<FamilyManageRoute> { entry ->
            val familyId = entry.toRoute<FamilyManageRoute>().familyId
            FamilyManageScreen(
                onBack = { navController.popBackStack() },
                onEdit = { navController.navigate(FamilyEditRoute(familyId)) },
                onClose = { navController.popBackStack() },
                onCreateExpense = {
                    navController.navigate(FamilyExpenseCreateRoute(familyId = familyId))
                },
                onOpenExpense = { id -> navController.navigate(FamilyExpenseDetailRoute(id)) },
                onCreateEvent = { navController.navigate(EventCreateRoute(familyId = familyId)) },
                onOpenEvent = { id -> navController.navigate(EventDetailRoute(id)) },
            )
        }
        composable<FamilyExpenseCreateRoute> { entry ->
            val seriesId = entry.toRoute<FamilyExpenseCreateRoute>().seriesId
            FamilyExpenseCreateScreen(
                onBack = { navController.popBackStack() },
                onSaved = { expenseId ->
                    navController.navigate(FamilyExpenseSplitRoute(expenseId, seriesId)) {
                        popUpTo<FamilyExpenseCreateRoute> { inclusive = true }
                    }
                },
                onSignIn = { navController.navigate(SignInRoute) },
            )
        }
        composable<FamilyExpenseSplitRoute> { entry ->
            val route = entry.toRoute<FamilyExpenseSplitRoute>()
            val expenseId = route.expenseId
            // Veio da etapa de um evento da família: a despesa já está apontada, volta ao evento.
            val backToEvent = route.seriesId.isNotBlank()
            val toEvent = { navController.popBackStack<EventDetailRoute>(inclusive = false) }
            FamilyExpenseSplitScreen(
                onBack = {
                    if (backToEvent) toEvent() else navController.popBackStack()
                },
                onSaved = {
                    if (backToEvent) {
                        toEvent()
                    } else {
                        navController.navigate(FamilyExpenseDetailRoute(expenseId)) {
                            popUpTo<FamilyExpenseSplitRoute> { inclusive = true }
                        }
                    }
                },
            )
        }
        composable<FamilyExpensePayRoute> { entry ->
            val expenseId = entry.toRoute<FamilyExpensePayRoute>().expenseId
            FamilyExpensePayScreen(
                onBack = { navController.popBackStack() },
                onSaved = {
                    navController.navigate(FamilyExpenseDetailRoute(expenseId)) {
                        popUpTo<FamilyExpensePayRoute> { inclusive = true }
                    }
                },
            )
        }
        composable<FamilyExpenseDetailRoute> { entry ->
            val expenseId = entry.toRoute<FamilyExpenseDetailRoute>().expenseId
            FamilyExpenseDetailScreen(
                onBack = { navController.popBackStack() },
                onSplit = { navController.navigate(FamilyExpenseSplitRoute(expenseId)) },
                onPay = { navController.navigate(FamilyExpensePayRoute(expenseId)) },
            )
        }
    }
    val backStack by navController.currentBackStackEntryAsState()
    val signingIn =
        backStack?.destination?.hasRoute<SignInRoute>() == true ||
            backStack?.destination?.hasRoute<SignUpRoute>() == true
    FamilyInvitePromptHost(
        onSignIn = { navController.navigate(SignInRoute) { launchSingleTop = true } },
        onJoined = { id ->
            navController.navigate(FamilyManageRoute(id)) { launchSingleTop = true }
        },
        viewModel = inviteViewModel,
        hideAccountPrompt = signingIn,
    )
}

/**
 * Entra no app depois do Bem-vindo ou de um login. Se a Home já está na pilha (login aberto pelo
 * Perfil), só volta para ela; senão abre a Home e tira o Bem-vindo da pilha, para o voltar do
 * sistema não retornar a ele.
 */
private fun NavController.afterAuth(offerGuestMigration: Boolean = false) {
    if (popBackStack<SharedNoteRoute>(inclusive = false)) return
    enterMain(offerGuestMigration)
}

private fun NavController.enterMain(offerGuestMigration: Boolean = false) {
    // A Home pode já estar na pilha (login aberto pelo Perfil). A flag precisa existir antes
    // de voltar para ela; no caminho do Bem-vindo, a Home só nasce no navigate abaixo.
    if (offerGuestMigration) {
        runCatching { getBackStackEntry<MainRoute>() }
            .getOrNull()
            ?.savedStateHandle
            ?.set(OFFER_GUEST_MIGRATION_KEY, true)
    }
    if (popBackStack<MainRoute>(inclusive = false)) return
    navigate(MainRoute) {
        popUpTo<WelcomeRoute> { inclusive = true }
        launchSingleTop = true
    }
    if (offerGuestMigration) {
        getBackStackEntry<MainRoute>().savedStateHandle[OFFER_GUEST_MIGRATION_KEY] = true
    }
}

/** Abre Entrar e tira da pilha as telas de recuperação que ficaram por cima da primeira tela. */
private fun NavController.openSignIn() {
    navigate(SignInRoute) {
        popUpTo(graph.findStartDestination().id) { inclusive = false }
        launchSingleTop = true
    }
}

/**
 * A etapa já está gravada. Abre a criação da despesa compartilhada com o nome e o previsto da
 * etapa e tira o formulário da etapa da pilha: voltar sem salvar volta ao evento, sem apontar.
 */
private fun NavController.createStageExpense(request: StageExpenseRequest) {
    val mode = request.division.mode ?: return
    navigate(
        FamilyExpenseCreateRoute(
            familyId = request.familyId,
            title = request.title,
            amountCents = request.amountCents,
            stageId = request.stageId,
            seriesId = request.seriesId,
            mode = mode.name,
        ),
    ) {
        popUpTo<EventDetailRoute> { inclusive = false }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(
    onScan: () -> Unit,
    onAddManually: () -> Unit,
    onEvents: () -> Unit,
    onHistory: () -> Unit,
    onTrash: () -> Unit,
    onNotifications: () -> Unit,
    onSignIn: () -> Unit,
    onManageAccount: () -> Unit,
    onSettings: () -> Unit,
    onExpenseClick: (String) -> Unit,
    onSharedExpenseClick: (String) -> Unit,
    deletedExpenseId: String?,
    onUndoConsumed: () -> Unit,
    offerGuestMigration: Boolean,
    onGuestMigrationOfferConsumed: () -> Unit,
    openFamilyTab: Boolean,
    onFamilyTabConsumed: () -> Unit,
    onCreateFamily: () -> Unit,
    onOpenFamily: (String) -> Unit,
    onRedeemInvite: (String) -> Unit,
) {
    val migrationViewModel: GuestMigrationViewModel = hiltViewModel()
    val migrationPrompt by migrationViewModel.prompt.collectAsStateWithLifecycle()
    val bellViewModel: NotificationBellViewModel = hiltViewModel()
    val familyBadge: FamilyListViewModel = hiltViewModel()
    val familyHome by familyBadge.uiState.collectAsStateWithLifecycle()
    val familyPendingCount = (familyHome as? UiState.Success)?.data?.pendingCount ?: 0
    val unreadNotifications by bellViewModel.unreadCount.collectAsStateWithLifecycle()
    val recentNotifications by bellViewModel.recentNotifications.collectAsStateWithLifecycle()
    val openTarget by bellViewModel.openTarget.collectAsStateWithLifecycle()
    val notificationActionError by bellViewModel.actionError.collectAsStateWithLifecycle()
    var notificationsDrawerOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(offerGuestMigration) {
        if (offerGuestMigration) {
            migrationViewModel.onSignedIn()
            onGuestMigrationOfferConsumed()
        }
    }
    migrationPrompt?.let { prompt ->
        GuestMigrationDialog(
            state = prompt,
            onSend = migrationViewModel::send,
            onDecline = migrationViewModel::decline,
        )
    }
    val tabNavController = rememberNavController()
    val backStackEntry by tabNavController.currentBackStackEntryAsState()
    val selectedTab =
        when {
            backStackEntry?.destination?.hasRoute<HomeRoute>() == true -> TopTab.Home
            backStackEntry?.destination?.hasRoute<FamilyRoute>() == true -> TopTab.Family
            backStackEntry?.destination?.hasRoute<ProfileRoute>() == true -> TopTab.Profile
            else -> TopTab.Home
        }
    LaunchedEffect(openTarget) {
        val target = openTarget ?: return@LaunchedEffect
        bellViewModel.consumeOpenTarget()
        notificationsDrawerOpen = false
        when (target) {
            is NotificationTarget.Expense -> onExpenseClick(target.id)
            is NotificationTarget.SharedExpense -> onSharedExpenseClick(target.id)
            NotificationTarget.Family ->
                tabNavController.navigate(FamilyRoute) {
                    popUpTo(tabNavController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            NotificationTarget.Sync -> onNotifications()
        }
    }
    LaunchedEffect(openFamilyTab) {
        if (!openFamilyTab) return@LaunchedEffect
        tabNavController.navigate(FamilyRoute) {
            popUpTo(tabNavController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
        onFamilyTabConsumed()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                OnCheckBottomBar(
                    selected = selectedTab,
                    pendingCount = familyPendingCount,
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
                if (selectedTab == TopTab.Home) {
                    FloatingActionButton(onClick = onScan) {
                        Icon(
                            Icons.Filled.PhotoCamera,
                            contentDescription = stringResource(R.string.action_scan),
                        )
                    }
                }
            },
            floatingActionButtonPosition = FabPosition.Center,
        ) { padding ->
            NavHost(
                navController = tabNavController,
                startDestination = HomeRoute,
                modifier = Modifier.padding(padding),
            ) {
                composable<HomeRoute> {
                    HomeScreen(
                        onAddManually = onAddManually,
                        onEvents = onEvents,
                        onHistory = onHistory,
                        onTrash = onTrash,
                        unreadNotifications = unreadNotifications,
                        onNotifications = { notificationsDrawerOpen = true },
                        onExpenseClick = onExpenseClick,
                        deletedExpenseId = deletedExpenseId,
                        onUndoConsumed = onUndoConsumed,
                    )
                }
                composable<FamilyRoute> {
                    FamilyScreen(
                        onCreateFamily = onCreateFamily,
                        onOpenFamily = onOpenFamily,
                        onRedeemInvite = onRedeemInvite,
                        onHistory = onHistory,
                        onTrash = onTrash,
                        unreadNotifications = unreadNotifications,
                        onNotifications = { notificationsDrawerOpen = true },
                        onSignIn = onSignIn,
                    )
                }
                composable<ProfileRoute> {
                    ProfileScreen(
                        onSignIn = onSignIn,
                        onManageAccount = onManageAccount,
                        onSettings = onSettings,
                        onHistory = onHistory,
                        onTrash = onTrash,
                        unreadNotifications = unreadNotifications,
                        onNotifications = { notificationsDrawerOpen = true },
                    )
                }
            }
        }
        NotificationDrawer(
            visible = notificationsDrawerOpen,
            unreadCount = unreadNotifications,
            notifications = recentNotifications,
            onDismiss = { notificationsDrawerOpen = false },
            onMarkAllRead = bellViewModel::markAllAsRead,
            onNotificationClick = bellViewModel::openNotification,
            onViewAll = {
                notificationsDrawerOpen = false
                onNotifications()
            },
        )
    }

    notificationActionError?.let { message ->
        AlertDialog(
            onDismissRequest = bellViewModel::consumeActionError,
            title = { Text(stringResource(R.string.notifications_action_error_title)) },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = bellViewModel::consumeActionError) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }
}
