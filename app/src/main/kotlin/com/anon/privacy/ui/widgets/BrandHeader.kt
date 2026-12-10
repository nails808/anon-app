package com.anon.privacy.ui.widgets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Brand mark using Material 3 type/color roles only. */
@Composable
fun BrandHeader(compact: Boolean = false, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = if (compact) 8.dp else 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Anon Privacy",
            style = if (compact) type.titleLarge else type.headlineSmall,
            color = scheme.primary,
        )
        Text(
            text = "Protection console",
            style = type.bodyMedium,
            color = scheme.onSurfaceVariant,
        )
    }
}
