package com.oncheck.app.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
object MainRoute

@Serializable
object HomeRoute

@Serializable
object FamilyRoute

@Serializable
object FamilyCreateRoute

@Serializable
data class FamilyEditRoute(
    val familyId: String,
)

@Serializable
data class FamilyManageRoute(
    val familyId: String,
)

/**
 * Com [stageId], a despesa nasce de uma etapa do evento da família: ao gravar, a etapa aponta
 * para ela e o fluxo volta ao evento [seriesId] em vez de abrir o detalhe da despesa.
 */
@Serializable
data class FamilyExpenseCreateRoute(
    val familyId: String = "",
    val title: String = "",
    val amountCents: Long = -1,
    val date: String = "",
    val stageId: String = "",
    val seriesId: String = "",
    val mode: String = "",
)

/** Com [seriesId], veio da etapa de um evento da família e volta para o evento ao terminar. */
@Serializable
data class FamilyExpenseSplitRoute(
    val expenseId: String,
    val seriesId: String = "",
)

@Serializable
data class FamilyExpensePayRoute(
    val expenseId: String,
)

@Serializable
data class FamilyExpenseDetailRoute(
    val expenseId: String,
)

@Serializable
object ProfileRoute

@Serializable
object HistoryRoute

@Serializable
object EventListRoute

@Serializable
data class EventCreateRoute(
    val familyId: String = "",
)

@Serializable
data class EventDetailRoute(
    val seriesId: String,
)

@Serializable
data class EventStageCreateRoute(
    val seriesId: String,
)

@Serializable
data class EventStageEditRoute(
    val seriesId: String,
    val stageId: String,
)

@Serializable
data class EventLimitsRoute(
    val seriesId: String,
)

@Serializable
data class EventCategoryLimitRoute(
    val seriesId: String,
)

@Serializable
data class EventContributionRoute(
    val seriesId: String,
)

@Serializable
object TrashRoute

@Serializable
object NotificationsRoute

@Serializable
object ReminderPreferencesRoute

@Serializable
object AppearanceRoute

@Serializable
object SettingsRoute

@Serializable
object SettingsDataRoute

@Serializable
object SettingsAboutRoute

@Serializable
object SettingsLicensesRoute

@Serializable
data class SettingsLicenseRoute(
    val libraryId: String,
)

@Serializable
object SettingsPrivacyRoute

@Serializable
object ScannerRoute

@Serializable
object ReviewRoute

@Serializable
data class ExpenseDetailRoute(
    val id: String,
)

@Serializable
data class SharedNoteRoute(
    val token: String = "",
    val invalid: Boolean = false,
)

@Serializable
data class ExpenseEditRoute(
    val id: String,
)

@Serializable
object WelcomeRoute

@Serializable
object SignInRoute

@Serializable
object SignUpRoute

@Serializable
object ForgotPasswordRoute

@Serializable
object ResetPasswordRoute

@Serializable
object AccountSettingsRoute

@Serializable
object ChangeEmailRoute

@Serializable
object ChangePasswordRoute

@Serializable
object DeleteAccountRoute
