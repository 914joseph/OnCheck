package com.oncheck.app.ui.screens.family

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.oncheck.app.ui.common.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyScreen(
    onCreateFamily: () -> Unit,
    onOpenFamily: (String) -> Unit,
    viewModel: FamilyListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.tab_family)) }) },
    ) { padding ->
        when (val state = uiState) {
            UiState.Loading -> Centered(padding) { CircularProgressIndicator() }
            is UiState.Error ->
                Centered(padding) {
                    Text(state.message, color = MaterialTheme.colorScheme.error)
                }
            is UiState.Success ->
                if (!state.data.signedIn) {
                    Centered(padding) { Text(stringResource(R.string.family_placeholder)) }
                } else {
                    FamilyList(
                        families = state.data.families,
                        padding = padding,
                        onCreateFamily = onCreateFamily,
                        onOpenFamily = onOpenFamily,
                    )
                }
        }
    }
}

@Composable
private fun FamilyList(
    families: List<FamilySummary>,
    padding: PaddingValues,
    onCreateFamily: () -> Unit,
    onOpenFamily: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Button(onClick = onCreateFamily, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.family_create))
            }
        }
        if (families.isEmpty()) {
            item { Text(stringResource(R.string.family_empty)) }
        }
        items(families, key = { it.id }) { family ->
            Card(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpenFamily(family.id) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FamilyPhoto(model = familyPhotoFile(family.photoPath), size = 48.dp)
                    Text(family.name, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun Centered(
    padding: PaddingValues,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
