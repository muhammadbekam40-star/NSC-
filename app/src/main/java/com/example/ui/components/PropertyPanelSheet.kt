package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.MovesetEntry
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.ShidenAmber
import com.example.ui.theme.ShidenAmberContainer
import com.example.ui.theme.ShidenCyan
import com.example.ui.theme.ShidenEmerald
import com.example.ui.theme.ShidenEmeraldContainer
import com.example.ui.theme.ShidenRose
import com.example.ui.theme.ShidenRoseContainer
import com.example.ui.theme.ShidenVioletBright

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PropertyPanelSheet(
    entry: MovesetEntry,
    onDismiss: () -> Unit,
    onReplaceClicked: () -> Unit,
    onRestoreClicked: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        PropertyPanelContent(
            entry = entry,
            onReplaceClicked = onReplaceClicked,
            onRestoreClicked = onRestoreClicked,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        )
    }
}

@Composable
fun PropertyPanelContent(
    entry: MovesetEntry,
    onReplaceClicked: () -> Unit,
    onRestoreClicked: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = entry.category.accentColor()

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .testTag("property_panel"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = entry.category.icon(),
                    contentDescription = entry.displayName,
                    tint = accent,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.displayName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${entry.characterName} (${entry.characterId})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Editable status banner
        Surface(
            color = if (entry.isEditable) ShidenEmeraldContainer else ShidenRoseContainer,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
                1.dp,
                if (entry.isEditable) ShidenEmerald.copy(alpha = 0.45f) else ShidenRose.copy(alpha = 0.45f),
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (entry.isEditable) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (entry.isEditable) ShidenEmerald else ShidenRose,
                    modifier = Modifier.size(18.dp),
                )
                Column {
                    Text(
                        text = if (entry.isEditable) "Status: Dapat Diedit" else "Status: Tidak Dapat Diedit",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (entry.isEditable) ShidenEmerald else ShidenRose,
                    )
                    Text(
                        text = if (entry.isEditable) {
                            "Mode patch aman: ${entry.patchMode.name} (kapasitas slot ${entry.referenceLength ?: entry.length} byte)"
                        } else {
                            entry.editRestrictionReason ?: "Slot biner terkunci."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                    )
                }
            }
        }

        if (entry.isModified && entry.replacedFromSummary != null) {
            Surface(
                color = ShidenAmberContainer,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, ShidenAmber.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Diganti dari: ${entry.replacedFromSummary}",
                    style = MaterialTheme.typography.labelLarge,
                    color = ShidenAmber,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        // Key-Value properties table
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PropertyRow(label = "Nama Internal", value = entry.internalName, mono = true)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PropertyRow(label = "Function", value = entry.functionName ?: "Tidak tersedia", mono = entry.functionName != null)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PropertyRow(label = "Reference", value = entry.reference ?: "Tidak tersedia", mono = entry.reference != null, valueColor = ShidenCyan)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PropertyRow(label = "Node Induk", value = "#${entry.nodeIndex} • ${entry.nodeName}", mono = true)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PropertyRow(
                    label = "Offset / Panjang",
                    value = "${formatHexOffset(entry.offset)} (${entry.length} B)",
                    mono = true,
                    valueColor = ShidenCyan,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                PropertyRow(
                    label = "Pointer (uint32)",
                    value = entry.pointerValue?.let {
                        "${formatHexPointer(it)} @ ${entry.pointerOffset?.let(::formatHexOffset) ?: "-"}"
                    } ?: "Tidak tersedia",
                    mono = true,
                )
            }
        }

        // Hex preview box
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "HEX PREVIEW (${if (entry.isModified) "SESUDAH EDIT" else "ASLI"})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = entry.currentValueHex.ifBlank { "-" },
                    style = MonoCodeStyle,
                    color = if (entry.isModified) ShidenAmber else ShidenCyan,
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (entry.isModified) {
                OutlinedButton(
                    onClick = onRestoreClicked,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("property_restore_button"),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.action_restore))
                }
            }
            Button(
                onClick = onReplaceClicked,
                enabled = entry.isEditable,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("property_replace_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShidenVioletBright,
                    contentColor = Color.White,
                ),
            ) {
                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(6.dp))
                Text(stringResource(R.string.action_replace))
            }
        }
    }
}

@Composable
private fun PropertyRow(
    label: String,
    value: String,
    mono: Boolean = false,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = if (mono) MonoCodeStyle else MaterialTheme.typography.bodyMedium,
            color = valueColor,
        )
    }
}
