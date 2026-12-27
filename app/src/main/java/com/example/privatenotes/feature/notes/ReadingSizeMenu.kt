package com.example.privatenotes.feature.notes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.privatenotes.R
import com.example.privatenotes.data.ReadingSize

@Composable
internal fun ReadingSizeMenu(current: ReadingSize, onSelect: (ReadingSize) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val heading = stringResource(R.string.reader_size)
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Outlined.FormatSize, heading)
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            Text(heading, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            ReadingSize.entries.forEach { size ->
                val label = when (size) {
                    ReadingSize.SMALL -> R.string.reader_small
                    ReadingSize.NORMAL -> R.string.reader_standard
                    ReadingSize.LARGE -> R.string.reader_large
                }
                DropdownMenuItem(
                    modifier = Modifier.semantics { selected = current == size },
                    text = {
                        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge,
                            fontSize = MaterialTheme.typography.bodyLarge.fontSize * size.scale)
                    },
                    trailingIcon = {
                        if (current == size) Icon(Icons.Outlined.Check, null, tint = colors.primary)
                    },
                    onClick = {
                        expanded = false
                        onSelect(size)
                    },
                )
            }
        }
    }
}
