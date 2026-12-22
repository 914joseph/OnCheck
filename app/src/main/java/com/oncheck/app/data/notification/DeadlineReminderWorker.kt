package com.oncheck.app.data.notification

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Não usa [HiltWorker]: o WorkManager padrão sobe sem factory customizada.
 */
class DeadlineReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val runner =
            EntryPointAccessors
                .fromApplication(applicationContext, DeadlineReminderWorkerEntryPoint::class.java)
                .deadlineRunner()
        return runner.run(inputData)
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface DeadlineReminderWorkerEntryPoint {
        fun deadlineRunner(): DeadlineReminderRunner
    }
}
