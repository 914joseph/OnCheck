package com.oncheck.app.domain.model

import java.util.UUID

enum class FamilyRole { OWNER, ADMIN, MEMBER }

enum class MemberStatus { ACTIVE, LEFT }

enum class InviteStatus { PENDING, ACCEPTED, DECLINED, EXPIRED, REVOKED }

data class Family(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val photoPath: String? = null,
    val creatorId: String,
)

data class FamilyMember(
    val id: String = UUID.randomUUID().toString(),
    val familyId: String,
    val userId: String,
    val role: FamilyRole,
    val status: MemberStatus = MemberStatus.ACTIVE,
)

data class FamilyInvite(
    val id: String = UUID.randomUUID().toString(),
    val familyId: String,
    val code: String,
    val expiresAt: Long,
    val createdBy: String,
    val status: InviteStatus = InviteStatus.PENDING,
    val acceptedBy: String? = null,
    val inviterName: String = "",
)
