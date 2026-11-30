package com.oncheck.app.ui.theme

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

@Composable
private fun ThemePreviewGallery() {
    OnCheckTheme {
        Surface {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Título da tela",
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = "Texto de corpo usando as cores padrão do tema.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Cartão de exemplo",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Superfície secundária e contraste de texto.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = true,
                        onClick = {},
                        label = { Text("Selecionado") },
                    )
                    FilterChip(
                        selected = false,
                        onClick = {},
                        label = { Text("Disponível") },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {}) {
                        Text("Confirmar")
                    }
                    OutlinedButton(onClick = {}) {
                        Text("Cancelar")
                    }
                }
                Text(
                    text = "Mensagem de erro de exemplo",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Preview(name = "Claro", showBackground = true)
@Composable
private fun ThemePreviewLight() {
    ThemePreviewGallery()
}

@Preview(name = "Escuro", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ThemePreviewDark() {
    ThemePreviewGallery()
}
