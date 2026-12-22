package com.oncheck.app.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.oncheck.app.R
import com.oncheck.app.domain.model.OpenSourceCatalog
import com.oncheck.app.domain.model.OpenSourceLibrary
import com.oncheck.app.domain.model.OpenSourceLicense

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsLicensesScreen(
    onBack: () -> Unit,
    onOpenLicense: (String) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Default.ChevronLeft,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                title = { Text(stringResource(R.string.settings_about_licenses)) },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding),
        ) {
            items(OpenSourceCatalog.libraries, key = { it.id }) { library ->
                LicenseRow(library = library, onClick = { onOpenLicense(library.id) })
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun LicenseRow(
    library: OpenSourceLibrary,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(library.name) },
        supportingContent = { Text(library.license.label) },
        trailingContent = {
            Icon(Icons.Default.ChevronRight, contentDescription = null)
        },
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsLicenseDetailScreen(
    libraryId: String,
    onBack: () -> Unit,
) {
    val library = OpenSourceCatalog.find(libraryId)
    val context = LocalContext.current
    val text =
        remember(libraryId) {
            val license = library?.license ?: return@remember ""
            context.resources
                .openRawResource(license.rawRes())
                .bufferedReader()
                .use { it.readText() }
        }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Default.ChevronLeft,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                title = { Text(library?.name ?: stringResource(R.string.settings_about_licenses)) },
            )
        },
    ) { padding ->
        Text(
            text = text.ifBlank { stringResource(R.string.settings_license_missing) },
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPrivacyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val text =
        remember {
            context.resources
                .openRawResource(R.raw.privacidade)
                .bufferedReader()
                .use { it.readText() }
        }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.Default.ChevronLeft,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                title = { Text(stringResource(R.string.settings_about_privacy)) },
            )
        },
    ) { padding ->
        Text(
            text = text,
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
        )
    }
}

private fun OpenSourceLicense.rawRes(): Int =
    when (this) {
        OpenSourceLicense.APACHE_2_0 -> R.raw.license_apache_2_0
        OpenSourceLicense.MIT -> R.raw.license_mit
        OpenSourceLicense.GOOGLE_APIS -> R.raw.license_google_apis
    }
