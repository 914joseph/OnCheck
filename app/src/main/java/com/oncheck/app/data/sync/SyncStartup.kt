package com.oncheck.app.data.sync

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.oncheck.app.data.remote.RecoverySessionGuard
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.repository.DeadlineReminderScheduler
import com.oncheck.app.domain.repository.EventStageReminderScheduler
import com.oncheck.app.domain.repository.SessionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SyncStartup
    @Inject
    constructor(
        private val sessionManager: SessionManager,
        private val coordinator: SyncCoordinator,
        private val recoveryGuard: RecoverySessionGuard,
        private val reminders: DeadlineReminderScheduler,
        private val stageReminders: EventStageReminderScheduler,
    ) {
        // Vive com o processo: o observer de sessão não tem tela dona.
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

        fun start() {
            ProcessLifecycleOwner.get().lifecycle.addObserver(
                object : DefaultLifecycleObserver {
                    override fun onStart(owner: LifecycleOwner) {
                        coordinator.onForeground()
                        scope.launch {
                            reminders.rescheduleAll()
                            stageReminders.rescheduleAll()
                        }
                    }
                },
            )
            scope.launch {
                sessionManager.session.collect { session ->
                    // A sessão de recuperação existe só para gravar a senha; não é um login.
                    if (session is Session.Authenticated && !recoveryGuard.isActive()) {
                        coordinator.onSessionAvailable()
                    }
                    reminders.rescheduleAll()
                    stageReminders.rescheduleAll()
                }
            }
        }
    }
