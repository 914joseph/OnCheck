package com.oncheck.app.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Não usa [HiltWorker]: o WorkManager padrão sobe sem factory customizada, e o runner
 * entra pelo entry point. Assim o teste unitário não precisa desligar o initializer.
 */
class SyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val runner =
            EntryPointAccessors
                .fromApplication(applicationContext, SyncWorkerEntryPoint::class.java)
                .runner()
        return runner.run()
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface SyncWorkerEntryPoint {
        fun runner(): SyncWorkerRunner
    }
}
