package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.LocalAppLanguage
import com.example.core.tr

private val FLOOR_PRESETS = listOf("Ground", "1st", "2nd", "3rd", "4th", "5th")
private val FLAT_SIDE_PRESETS = listOf("Front", "Left", "Right", "Back")

/**
 * Shared Floor (Ground, 1st, 2nd, 3rd...) and Flat Side (Front, Left, Right, Back)
 * quick-select chips paired with editable text fields for custom values.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FloorFlatFields(
    flatSide: String,
    floor: String,
    onFlatSideChange: (String) -> Unit,
    onFloorChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lang = LocalAppLanguage.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = flatSide,
                onValueChange = onFlatSideChange,
                label = { Text(tr(lang, "ফ্ল্যাট / সাইড", "Flat / Side")) },
                placeholder = { Text("Front / Left / Right") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("flat_side_input"),
            )
            OutlinedTextField(
                value = floor,
                onValueChange = onFloorChange,
                label = { Text(tr(lang, "তলা (Floor)", "Floor")) },
                placeholder = { Text("1st / 2nd / 3rd") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("floor_input"),
            )
        }
        Text(
            text = tr(lang, "ফ্ল্যাট অবস্থান:", "Flat side:"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FLAT_SIDE_PRESETS.forEach { preset ->
                FilterChip(
                    selected = flatSide.equals(preset, ignoreCase = true),
                    onClick = { onFlatSideChange(if (flatSide.equals(preset, ignoreCase = true)) "" else preset) },
                    label = { Text(preset) },
                )
            }
        }
        Text(
            text = tr(lang, "কত তলা:", "Floor level:"),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            FLOOR_PRESETS.forEach { preset ->
                FilterChip(
                    selected = floor.equals(preset, ignoreCase = true),
                    onClick = { onFloorChange(if (floor.equals(preset, ignoreCase = true)) "" else preset) },
                    label = { Text(preset) },
                )
            }
        }
    }
}

fun formatFlatFloorSummary(flatSide: String, floor: String): String =
    listOfNotNull(
        flatSide.trim().takeIf { it.isNotBlank() }?.let { "Flat: $it" },
        floor.trim().takeIf { it.isNotBlank() }?.let { "Floor: $it" },
    ).joinToString(" • ")
