package com.oncheck.app.di

import com.oncheck.app.BuildConfig
import com.oncheck.app.data.remote.CredentialManagerGoogleIdTokenRequester
import com.oncheck.app.data.remote.GoogleAvatarFetcherImpl
import com.oncheck.app.data.remote.GoogleIdTokenRequester
import com.oncheck.app.data.remote.GoogleWebClientId
import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.data.remote.SupabaseAuthDataSource
import com.oncheck.app.data.remote.SupabaseConfig
import com.oncheck.app.data.remote.SupabasePostgrestDataSource
import com.oncheck.app.data.remote.SupabaseStorageDataSource
import com.oncheck.app.domain.remote.RemoteAuthDataSource
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteStorageDataSource
import com.oncheck.app.domain.repository.GoogleAvatarFetcher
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

    @Binds
    abstract fun bindGoogleIdTokenRequester(
        implementation: CredentialManagerGoogleIdTokenRequester,
    ): GoogleIdTokenRequester

    @Binds
    abstract fun bindGoogleAvatarFetcher(implementation: GoogleAvatarFetcherImpl): GoogleAvatarFetcher

    companion object {
        /** A chave é a publicável do projeto (pública por desenho); nunca a `service_role`. */
        @Provides
        @Singleton
        fun provideSupabaseConfig(): SupabaseConfig =
            SupabaseConfig(
                url = BuildConfig.SUPABASE_URL,
                publishableKey = BuildConfig.SUPABASE_PUBLISHABLE_KEY,
            )

        /** ID público do cliente OAuth Web. O segredo fica só no provedor Google do Supabase. */
        @Provides
        @Singleton
        fun provideGoogleWebClientId(): GoogleWebClientId = GoogleWebClientId(BuildConfig.GOOGLE_WEB_CLIENT_ID)
    }
}
