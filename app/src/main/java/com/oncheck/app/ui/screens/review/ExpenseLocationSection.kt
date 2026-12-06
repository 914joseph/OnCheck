package com.oncheck.app.ui.screens.review

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oncheck.app.R
import com.oncheck.app.domain.location.LocationEvent
import com.oncheck.app.domain.location.LocationUiState

/** A seção "Local" do formulário. Só desenha o estado e repassa os eventos. */
@Composable
internal fun LocationSection(
    state: LocationUiState,
    onEvent: (LocationEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val permissionRequest =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            onEvent(LocationEvent.PermissionResult(granted))
        }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        TextButton(
            onClick = { onEvent(LocationEvent.UseCurrentLocation) },
            contentPadding = PaddingValues(horizontal = 8.dp),
        ) {
            Icon(Icons.Filled.MyLocation, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.location_use_current))
        }
        if (state.permissionDenied) {
            Text(
                stringResource(R.string.location_error_permission_denied),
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
