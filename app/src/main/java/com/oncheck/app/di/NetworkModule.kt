package com.oncheck.app.di

import com.oncheck.app.data.remote.GeminiReceiptAnalyzer
import com.oncheck.app.data.remote.MlKitReceiptTextRecognizer
import com.oncheck.app.domain.repository.ReceiptAnalyzer
import com.oncheck.app.domain.repository.ReceiptTextRecognizer
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class NetworkModule {
    @Binds
    @Singleton
    abstract fun bindReceiptTextRecognizer(recognizer: MlKitReceiptTextRecognizer): ReceiptTextRecognizer

    companion object {
        @Provides
        @Singleton
        fun provideReceiptAnalyzer(): ReceiptAnalyzer = GeminiReceiptAnalyzer()
    }
}
