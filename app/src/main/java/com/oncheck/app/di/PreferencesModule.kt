package com.oncheck.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.oncheck.app.data.local.APPEARANCE_PREFERENCES_FILE
import com.oncheck.app.data.local.AppearanceDataStore
import com.oncheck.app.data.local.REMINDER_PREFERENCES_FILE
import com.oncheck.app.data.local.ReminderDataStore
import com.oncheck.app.data.local.appearanceDataStore
import com.oncheck.app.data.local.reminderDataStore
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object PreferencesModule {
    @Provides
    @Singleton
    @ReminderDataStore
    fun provideReminderDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = reminderDataStore(context.preferencesDataStoreFile(REMINDER_PREFERENCES_FILE))

    @Provides
    @Singleton
    @AppearanceDataStore
    fun provideAppearanceDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = appearanceDataStore(context.preferencesDataStoreFile(APPEARANCE_PREFERENCES_FILE))
}
