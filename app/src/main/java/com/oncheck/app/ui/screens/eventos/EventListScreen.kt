package com.oncheck.app.ui.screens.eventos

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.oncheck.app.R
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.ui.common.UiState
import com.oncheck.app.ui.common.formatDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EventListScreen(
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onOpen: (String) -> Unit,
    viewModel: EventListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.event_list_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Filled.ChevronLeft,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        when (val state = uiState) {
            UiState.Loading ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            is UiState.Error ->
                Box(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(state.message, color = MaterialTheme.colorScheme.error)
                }
            is UiState.Success ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Button(onClick = onCreate, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.event_create))
                        }
                    }
                    if (state.data.isEmpty()) {
                        item {
                            Text(stringResource(R.string.event_empty))
                        }
                    } else {
                        items(state.data, key = EventListItem::seriesId) { item ->
                            EventListRow(item = item, onOpen = onOpen)
                        }
                    }
                }
        }
    }
}

@Composable
private fun EventListRow(
    item: EventListItem,
    onOpen: (String) -> Unit,
) {
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onOpen(item.seriesId) },
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(item.name, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(
                    R.string.event_interval,
                    formatDate(item.startsAt),
                    formatDate(item.endsAt),
                ),
            )
            Text(stringResource(item.status.labelRes()))
        }
    }
}

internal fun EventEditionStatus.labelRes(): Int =
    when (this) {
        EventEditionStatus.PLANEJANDO -> R.string.event_status_planning
        EventEditionStatus.EM_ANDAMENTO -> R.string.event_status_in_progress
        EventEditionStatus.ENCERRADO -> R.string.event_status_closed
        EventEditionStatus.CANCELADO -> R.string.event_status_cancelled
    }
