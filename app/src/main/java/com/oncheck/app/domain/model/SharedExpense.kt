package com.oncheck.app.domain.model

import java.util.UUID

enum class Recurrence { ONCE, MONTHLY }

enum class RecurrenceStatus { ACTIVE, PAUSED, ENDED }

enum class RegistrationMode { ONE_PAYS_FOR_ALL, EACH_PAYS_OWN }

enum class RecordingPermission { CREATOR_ONLY, ALL_MEMBERS, SPECIFIC_MEMBERS }

enum class SplitMethod { EQUAL, BY_AMOUNT, BY_PERCENT }

enum class CycleStatus { OPEN, OVERDUE, PAID }

enum class ShareStatus { PENDING, PAID }

data class SharedExpense(
    val id: String = UUID.randomUUID().toString(),
    val familyId: String,
    val title: String,
    val amountCents: Long,
    val recurrence: Recurrence,
    val dueDay: Int? = null,
    val registrationMode: RegistrationMode,
    val recordingPermission: RecordingPermission = RecordingPermission.ALL_MEMBERS,
    val splitMethod: SplitMethod = SplitMethod.EQUAL,
    val createdBy: String,
    val recurrenceStatus: RecurrenceStatus = RecurrenceStatus.ACTIVE,
)

data class SharedExpenseRecorder(
    val id: String = UUID.randomUUID().toString(),
    val sharedExpenseId: String,
    val memberId: String,
)

data class SharedExpenseCycle(
    val id: String = UUID.randomUUID().toString(),
    val sharedExpenseId: String,
    val competenceYear: Int,
    val competenceMonth: Int,
    val dueAt: Long,
    val status: CycleStatus = CycleStatus.OPEN,
)

data class Share(
    val id: String = UUID.randomUUID().toString(),
    val cycleId: String,
    val memberId: String,
    val amountCents: Long,
    val status: ShareStatus = ShareStatus.PENDING,
)

data class Payment(
    val id: String = UUID.randomUUID().toString(),
    val cycleId: String,
    val memberId: String,
    val amountCents: Long,
    val paidAt: Long,
    val receiptPhotoPath: String? = null,
)
