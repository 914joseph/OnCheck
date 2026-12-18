package com.oncheck.app.domain.repository

interface NotificationPermission {
    fun isGranted(): Boolean
}
