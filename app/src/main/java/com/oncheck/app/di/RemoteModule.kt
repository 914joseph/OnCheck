package com.oncheck.app.di

import com.oncheck.app.BuildConfig
import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.data.remote.SupabaseAuthDataSource
import com.oncheck.app.data.remote.SupabaseConfig
import com.oncheck.app.data.remote.SupabasePostgrestDataSource
import com.oncheck.app.data.remote.SupabaseStorageDataSource
import com.oncheck.app.domain.remote.RemoteAuthDataSource
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteStorageDataSource
import com.oncheck.app.domain.repository.SessionManager
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RemoteModule {
    @Binds
    @Singleton
    abstract fun bindRemoteAuthDataSource(implementation: SupabaseAuthDataSource): RemoteAuthDataSource

    @Binds
    @Singleton
    abstract fun bindRemoteDataSource(implementation: SupabasePostgrestDataSource): RemoteDataSource

    @Binds
    @Singleton
    abstract fun bindRemoteStorageDataSource(implementation: SupabaseStorageDataSource): RemoteStorageDataSource

    @Binds
    @Singleton
    abstract fun bindSessionManager(implementation: SessionManagerImpl): SessionManager

    companion object {
        /** A chave é a publicável do projeto (pública por desenho); nunca a `service_role`. */
        @Provides
        @Singleton
        fun provideSupabaseConfig(): SupabaseConfig =
            SupabaseConfig(
                url = BuildConfig.SUPABASE_URL,
                publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
            )
    }
}
