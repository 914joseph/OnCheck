package com.oncheck.app.di

import com.oncheck.app.BuildConfig
import com.oncheck.app.data.remote.GeminiReceiptAnalyzer
import com.oncheck.app.domain.repository.ReceiptAnalyzer
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun provideReceiptAnalyzer(): ReceiptAnalyzer =
        GeminiReceiptAnalyzer(BuildConfig.GEMINI_API_KEY)
}
