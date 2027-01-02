package com.oncheck.app.di

import android.content.Context
import androidx.room.Room
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.AppearancePreferencesStore
import com.oncheck.app.data.local.AvatarEncoderImpl
import com.oncheck.app.data.local.CategoryDao
import com.oncheck.app.data.local.ContentResolverCsvWriter
import com.oncheck.app.data.local.EventContributionDao
import com.oncheck.app.data.local.EventEditionDao
import com.oncheck.app.data.local.EventLimitDao
import com.oncheck.app.data.local.EventLinkDao
import com.oncheck.app.data.local.EventSeriesDao
import com.oncheck.app.data.local.EventStageDao
import com.oncheck.app.data.local.ExpenseDao
import com.oncheck.app.data.local.ExpenseImageShareStoreImpl
import com.oncheck.app.data.local.ExpenseItemDao
import com.oncheck.app.data.local.ExpenseShareLinkDao
import com.oncheck.app.data.local.FamilyDao
import com.oncheck.app.data.local.FamilyInviteDao
import com.oncheck.app.data.local.FamilyMemberDao
import com.oncheck.app.data.local.FamilyPhotoStoreImpl
import com.oncheck.app.data.local.GuestModePreferences
import com.oncheck.app.data.local.MonthlyCategoryLimitDao
import com.oncheck.app.data.local.NotificationDao
import com.oncheck.app.data.local.PaymentDao
import com.oncheck.app.data.local.PaymentReceiptStoreImpl
import com.oncheck.app.data.local.ProfileDisplayCacheImpl
import com.oncheck.app.data.local.ReminderPreferencesStore
import com.oncheck.app.data.local.ShareDao
import com.oncheck.app.data.local.SharedExpenseCycleDao
import com.oncheck.app.data.local.SharedExpenseDao
import com.oncheck.app.data.local.SharedExpenseRecorderDao
import com.oncheck.app.data.notification.AndroidNotificationPermission
import com.oncheck.app.data.notification.AndroidSystemNotifier
import com.oncheck.app.data.notification.WorkManagerDeadlineReminderScheduler
import com.oncheck.app.data.notification.WorkManagerEventStageReminderScheduler
import com.oncheck.app.data.repository.AccountRepositoryImpl
import com.oncheck.app.data.repository.AuthRepositoryImpl
import com.oncheck.app.data.repository.EventExpensePhotoRepositoryImpl
import com.oncheck.app.data.repository.EventFamilySyncRepositoryImpl
import com.oncheck.app.data.repository.EventRepositoryImpl
import com.oncheck.app.data.repository.ExpenseRepositoryImpl
import com.oncheck.app.data.repository.ExpenseShareRepositoryImpl
import com.oncheck.app.data.repository.FamilyInviteRepositoryImpl
import com.oncheck.app.data.repository.FamilyRepositoryImpl
import com.oncheck.app.data.repository.MonthlyLimitRepositoryImpl
import com.oncheck.app.data.repository.NotificationRepositoryImpl
import com.oncheck.app.data.repository.PaymentReceiptRepositoryImpl
import com.oncheck.app.data.repository.ProfileRepositoryImpl
import com.oncheck.app.data.repository.SharedExpenseRepositoryImpl
import com.oncheck.app.data.repository.SyncRepositoryImpl
import com.oncheck.app.data.sync.SyncCoordinator
import com.oncheck.app.data.sync.SyncScheduler
import com.oncheck.app.data.sync.WorkManagerSyncScheduler
import com.oncheck.app.domain.repository.AccountRepository
import com.oncheck.app.domain.repository.AppearancePreferences
import com.oncheck.app.domain.repository.AuthRepository
import com.oncheck.app.domain.repository.AvatarEncoder
import com.oncheck.app.domain.repository.CsvWriter
import com.oncheck.app.domain.repository.DeadlineReminderScheduler
import com.oncheck.app.domain.repository.EventExpensePhotoRepository
import com.oncheck.app.domain.repository.EventFamilySyncRepository
import com.oncheck.app.domain.repository.EventRepository
import com.oncheck.app.domain.repository.EventStageReminderScheduler
import com.oncheck.app.domain.repository.ExpenseImageShareStore
import com.oncheck.app.domain.repository.ExpenseRepository
import com.oncheck.app.domain.repository.ExpenseShareRepository
import com.oncheck.app.domain.repository.FamilyInviteRepository
import com.oncheck.app.domain.repository.FamilyPhotoStore
import com.oncheck.app.domain.repository.FamilyRepository
import com.oncheck.app.domain.repository.GuestModeStore
import com.oncheck.app.domain.repository.MonthlyLimitRepository
import com.oncheck.app.domain.repository.NotificationPermission
import com.oncheck.app.domain.repository.NotificationRepository
import com.oncheck.app.domain.repository.PaymentReceiptRepository
import com.oncheck.app.domain.repository.PaymentReceiptStore
import com.oncheck.app.domain.repository.ProfileDisplayCache
import com.oncheck.app.domain.repository.ProfileRepository
import com.oncheck.app.domain.repository.ReminderPreferences
import com.oncheck.app.domain.repository.SharedExpenseRepository
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.domain.repository.SyncTrigger
import com.oncheck.app.domain.repository.SystemNotifier
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindExpenseRepository(implementation: ExpenseRepositoryImpl): ExpenseRepository

    @Binds
    @Singleton
    abstract fun bindExpenseShareRepository(implementation: ExpenseShareRepositoryImpl): ExpenseShareRepository

    @Binds
    @Singleton
    abstract fun bindExpenseImageShareStore(implementation: ExpenseImageShareStoreImpl): ExpenseImageShareStore

    @Binds
    @Singleton
    abstract fun bindCsvWriter(implementation: ContentResolverCsvWriter): CsvWriter

    @Binds
    @Singleton
    abstract fun bindAuthRepository(implementation: AuthRepositoryImpl): AuthRepository

    @Binds
    @Singleton
    abstract fun bindAccountRepository(implementation: AccountRepositoryImpl): AccountRepository

    @Binds
    @Singleton
    abstract fun bindSyncRepository(implementation: SyncRepositoryImpl): SyncRepository

    @Binds
    @Singleton
    abstract fun bindNotificationRepository(implementation: NotificationRepositoryImpl): NotificationRepository

    @Binds
    @Singleton
    abstract fun bindReminderPreferences(implementation: ReminderPreferencesStore): ReminderPreferences

    @Binds
    @Singleton
    abstract fun bindAppearancePreferences(implementation: AppearancePreferencesStore): AppearancePreferences

    @Binds
    @Singleton
    abstract fun bindNotificationPermission(implementation: AndroidNotificationPermission): NotificationPermission

    @Binds
    @Singleton
    abstract fun bindSystemNotifier(implementation: AndroidSystemNotifier): SystemNotifier

    @Binds
    @Singleton
    abstract fun bindDeadlineReminderScheduler(
        implementation: WorkManagerDeadlineReminderScheduler,
    ): DeadlineReminderScheduler

    @Binds
    @Singleton
    abstract fun bindEventStageReminderScheduler(
        implementation: WorkManagerEventStageReminderScheduler,
    ): EventStageReminderScheduler

    @Binds
    @Singleton
    abstract fun bindSyncTrigger(implementation: SyncCoordinator): SyncTrigger

    @Binds
    @Singleton
    abstract fun bindSyncScheduler(implementation: WorkManagerSyncScheduler): SyncScheduler

    @Binds
    @Singleton
    abstract fun bindGuestModeStore(implementation: GuestModePreferences): GuestModeStore

    @Binds
    @Singleton
    abstract fun bindProfileRepository(implementation: ProfileRepositoryImpl): ProfileRepository

    @Binds
    @Singleton
    abstract fun bindProfileDisplayCache(implementation: ProfileDisplayCacheImpl): ProfileDisplayCache

    @Binds
    abstract fun bindAvatarEncoder(implementation: AvatarEncoderImpl): AvatarEncoder

    @Binds
    @Singleton
    abstract fun bindFamilyRepository(implementation: FamilyRepositoryImpl): FamilyRepository

    @Binds
    abstract fun bindFamilyPhotoStore(implementation: FamilyPhotoStoreImpl): FamilyPhotoStore

    @Binds
    abstract fun bindPaymentReceiptStore(implementation: PaymentReceiptStoreImpl): PaymentReceiptStore

    @Binds
    @Singleton
    abstract fun bindPaymentReceiptRepository(implementation: PaymentReceiptRepositoryImpl): PaymentReceiptRepository

    @Binds
    @Singleton
    abstract fun bindFamilyInviteRepository(implementation: FamilyInviteRepositoryImpl): FamilyInviteRepository

    @Binds
    @Singleton
    abstract fun bindSharedExpenseRepository(implementation: SharedExpenseRepositoryImpl): SharedExpenseRepository

    @Binds
    @Singleton
    abstract fun bindEventRepository(implementation: EventRepositoryImpl): EventRepository

    @Binds
    @Singleton
    abstract fun bindEventFamilySyncRepository(
        implementation: EventFamilySyncRepositoryImpl,
    ): EventFamilySyncRepository

    @Binds
    @Singleton
    abstract fun bindEventExpensePhotoRepository(
        implementation: EventExpensePhotoRepositoryImpl,
    ): EventExpensePhotoRepository

    @Binds
    @Singleton
    abstract fun bindMonthlyLimitRepository(implementation: MonthlyLimitRepositoryImpl): MonthlyLimitRepository
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
    ): AppDatabase =
        Room
            .databaseBuilder(context, AppDatabase::class.java, "oncheck.db")
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
                AppDatabase.MIGRATION_4_5,
                AppDatabase.MIGRATION_5_6,
                AppDatabase.MIGRATION_6_7,
                AppDatabase.MIGRATION_7_8,
                AppDatabase.MIGRATION_8_9,
                AppDatabase.MIGRATION_9_10,
                AppDatabase.MIGRATION_10_11,
                AppDatabase.MIGRATION_11_12,
                AppDatabase.MIGRATION_12_13,
                AppDatabase.MIGRATION_13_14,
                AppDatabase.MIGRATION_14_15,
            ).addCallback(AppDatabase.CALLBACK)
            .build()

    @Provides
    fun provideExpenseDao(database: AppDatabase): ExpenseDao = database.expenseDao()

    @Provides
    fun provideCategoryDao(database: AppDatabase): CategoryDao = database.categoryDao()

    @Provides
    fun provideExpenseItemDao(database: AppDatabase): ExpenseItemDao = database.expenseItemDao()

    @Provides
    fun provideNotificationDao(database: AppDatabase): NotificationDao = database.notificationDao()

    @Provides
    fun provideFamilyDao(database: AppDatabase): FamilyDao = database.familyDao()

    @Provides
    fun provideFamilyMemberDao(database: AppDatabase): FamilyMemberDao = database.familyMemberDao()

    @Provides
    fun provideFamilyInviteDao(database: AppDatabase): FamilyInviteDao = database.familyInviteDao()

    @Provides
    fun provideSharedExpenseDao(database: AppDatabase): SharedExpenseDao = database.sharedExpenseDao()

    @Provides
    fun provideSharedExpenseCycleDao(database: AppDatabase): SharedExpenseCycleDao = database.sharedExpenseCycleDao()

    @Provides
    fun provideShareDao(database: AppDatabase): ShareDao = database.shareDao()

    @Provides
    fun providePaymentDao(database: AppDatabase): PaymentDao = database.paymentDao()

    @Provides
    fun provideSharedExpenseRecorderDao(database: AppDatabase): SharedExpenseRecorderDao =
        database.sharedExpenseRecorderDao()

    @Provides
    fun provideExpenseShareLinkDao(database: AppDatabase): ExpenseShareLinkDao = database.expenseShareLinkDao()

    @Provides
    fun provideEventSeriesDao(database: AppDatabase): EventSeriesDao = database.eventSeriesDao()

    @Provides
    fun provideEventEditionDao(database: AppDatabase): EventEditionDao = database.eventEditionDao()

    @Provides
    fun provideEventStageDao(database: AppDatabase): EventStageDao = database.eventStageDao()

    @Provides
    fun provideEventLimitDao(database: AppDatabase): EventLimitDao = database.eventLimitDao()

    @Provides
    fun provideEventLinkDao(database: AppDatabase): EventLinkDao = database.eventLinkDao()

    @Provides
    fun provideEventContributionDao(database: AppDatabase): EventContributionDao = database.eventContributionDao()

    @Provides
    fun provideMonthlyCategoryLimitDao(database: AppDatabase): MonthlyCategoryLimitDao =
        database.monthlyCategoryLimitDao()
}
