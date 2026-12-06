package com.oncheck.app.di

import com.oncheck.app.data.local.DeviceLocationProvider
import com.oncheck.app.data.local.GeoMapOpener
import com.oncheck.app.data.remote.AndroidGeocoderAddressSearch
import com.oncheck.app.domain.repository.AddressSearch
import com.oncheck.app.domain.repository.LocationProvider
import com.oncheck.app.domain.repository.MapOpener
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class LocationModule {
    @Binds
    @Singleton
    abstract fun bindLocationProvider(implementation: DeviceLocationProvider): LocationProvider

    @Binds
    @Singleton
    abstract fun bindAddressSearch(implementation: AndroidGeocoderAddressSearch): AddressSearch

    @Binds
    @Singleton
    abstract fun bindMapOpener(implementation: GeoMapOpener): MapOpener
}
