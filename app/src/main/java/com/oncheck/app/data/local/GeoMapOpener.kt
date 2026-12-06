package com.oncheck.app.data.local

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.oncheck.app.domain.model.ExpenseLocation
import com.oncheck.app.domain.repository.MapOpenResult
import com.oncheck.app.domain.repository.MapOpener
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Abre o local no app de mapas pela intent geo:, sem SDK de mapa. */
class GeoMapOpener
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : MapOpener {
        override fun open(location: ExpenseLocation): MapOpenResult {
            val uri = location.geoUri() ?: return MapOpenResult.NO_MAP_APP
            val intent =
                Intent(Intent.ACTION_VIEW, Uri.parse(uri))
                    // O contexto é da aplicação, então a atividade precisa de uma pilha própria.
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return try {
                context.startActivity(intent)
                MapOpenResult.OPENED
            } catch (exception: ActivityNotFoundException) {
                MapOpenResult.NO_MAP_APP
            }
        }
    }
