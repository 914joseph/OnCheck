package com.oncheck.app.data.sync

import androidx.work.ListenableWorker.Result
import com.oncheck.app.domain.repository.DeadlineReminderScheduler
import com.oncheck.app.domain.repository.SessionManager
import com.oncheck.app.domain.repository.SyncMode
import com.oncheck.app.domain.repository.SyncRepository
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SyncWorkerRunner
    @Inject
    constructor(
        private val repository: SyncRepository,
        private val sessionManager: SessionManager,
        private val gate: SyncGate,
        private val reminders: DeadlineReminderScheduler,
    ) {
        suspend fun run(): Result {
            if (sessionManager.currentUserId() == null) return Result.success()
            return try {
                while (true) {
                    // Zera antes do passe: escrita durante o sync liga a flag de novo.
                    gate.consume()
                    repository.syncNow(SyncMode.AUTOMATIC)
                    if (!gate.consume()) break
                }
                try {
                    reminders.rescheduleAll()
                } catch (exception: CancellationException) {
                    throw exception
                } catch (_: Exception) {
                    // O sync já terminou. Falha ao reagendar o prazo não pede nova tentativa.
                }
                Result.success()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Result.retry()
            }
        }
    }
