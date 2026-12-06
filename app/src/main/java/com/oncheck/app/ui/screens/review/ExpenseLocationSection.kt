package com.oncheck.app.ui.screens.review

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oncheck.app.R
import com.oncheck.app.domain.location.LocationEvent
import com.oncheck.app.domain.location.LocationFailure
import com.oncheck.app.domain.location.LocationLookup
import com.oncheck.app.domain.location.LocationUiState

/** A seção "Local" do formulário. Só desenha o estado e repassa os eventos. */
@Composable
internal fun LocationSection(
    locationText: String,
    state: LocationUiState,
    onTextChange: (String) -> Unit,
    onEvent: (LocationEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val permissionRequest =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            onEvent(LocationEvent.PermissionResult(granted))
        }

    val looking = state.lookup == LocationLookup.Looking
    val failure = (state.lookup as? LocationLookup.Failed)?.failure
    val message =
        when {
            state.permissionDenied -> R.string.location_error_permission_denied
            failure != null -> failure.messageResource()
            else -> null
        }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        OutlinedTextField(
            value = locationText,
            onValueChange = onTextChange,
            label = { Text(stringResource(R.string.location_field_label)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        TextButton(
            onClick = { onEvent(LocationEvent.UseCurrentLocation) },
            enabled = !looking,
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
            if (looking) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                )
            } else {
                Icon(Icons.Filled.MyLocation, contentDescription = null)
            }
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (looking) R.string.location_looking else R.string.location_use_current))
        }
        if (message != null) {
            Text(
                stringResource(message),
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    // O pedido do sistema sai só do toque em "Permitir": é o que impede o diálogo de voltar sozinho
    // depois de negado.
    if (state.rationaleVisible) {
        AlertDialog(
            onDismissRequest = { onEvent(LocationEvent.PermissionNotNow) },
            title = { Text(stringResource(R.string.location_permission_title)) },
            text = { Text(stringResource(R.string.location_permission_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onEvent(LocationEvent.PermissionAllowed)
                        permissionRequest.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    },
                ) {
                    Text(stringResource(R.string.location_permission_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { onEvent(LocationEvent.PermissionNotNow) }) {
                    Text(stringResource(R.string.location_permission_not_now))
                }
            },
        )
    }
}

@StringRes
internal fun LocationFailure.messageResource(): Int =
    when (this) {
        LocationFailure.PERMISSION_DENIED -> R.string.location_error_permission_denied
        LocationFailure.LOCATION_DISABLED -> R.string.location_error_disabled
        LocationFailure.LOCATION_TIMEOUT -> R.string.location_error_timeout
        LocationFailure.ADDRESS_UNAVAILABLE -> R.string.location_error_unavailable
        LocationFailure.ADDRESS_NOT_FOUND -> R.string.location_error_not_found
        LocationFailure.UNKNOWN -> R.string.location_error_unknown
    }
