package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.CharacterInfo
import com.example.domain.model.MovesetEntry
import com.example.domain.model.XfbinDocument
import com.example.ui.state.ReplaceSheetState
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.ShidenAmber
import com.example.ui.theme.ShidenCyan
import com.example.ui.theme.ShidenRose
import com.example.ui.theme.ShidenVioletBright
import java.nio.charset.StandardCharsets

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplaceMovesetSheet(
    mainDocument: XfbinDocument,
    donorDocument: XfbinDocument?,
    donorParsing: Boolean,
    state: ReplaceSheetState,
    onDismiss: () -> Unit,
    onPickDonorFile: () -> Unit,
    onSourceModeChanged: (Boolean) -> Unit,
    onSourceCharChanged: (String) -> Unit,
    onSourceEntryChanged: (String) -> Unit,
    onTargetCharChanged: (String) -> Unit,
    onTargetEntryChanged: (String) -> Unit,
    onApplyReplace: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sourceDoc = if (state.useDonorFile && donorDocument != null) donorDocument else mainDocument

    val sourceEntriesForChar = sourceDoc.movesets.filter {
        state.sourceCharId == null || it.characterId.equals(state.sourceCharId, ignoreCase = true)
    }
    val targetEntriesForChar = mainDocument.movesets.filter {
        state.targetCharId == null || it.characterId.equals(state.targetCharId, ignoreCase = true)
    }

    val selectedSourceEntry = sourceEntriesForChar.find { it.id == state.sourceEntryId }
        ?: sourceEntriesForChar.firstOrNull()
    val selectedTargetEntry = targetEntriesForChar.find { it.id == state.targetEntryId }
        ?: targetEntriesForChar.firstOrNull()

    val sourceRefLen = (selectedSourceEntry?.reference ?: selectedSourceEntry?.internalName ?: "")
        .toByteArray(StandardCharsets.US_ASCII).size
    val targetCap = selectedTargetEntry?.referenceLength ?: selectedTargetEntry?.length ?: 0
    val exceedsCapacity = selectedTargetEntry != null && selectedSourceEntry != null &&
        selectedTargetEntry.patchMode != com.example.domain.model.PatchMode.UINT32_POINTER &&
        sourceRefLen > targetCap

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("replace_moveset_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
                Column {
                    Text(
                        text = stringResource(R.string.dialog_replace_title),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = "Tukar referensi moveset secara aman tanpa menggeser offset",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Source file toggle: same file vs external donor XFBIN
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = !state.useDonorFile,
                    onClick = { onSourceModeChanged(false) },
                    label = { Text("Dalam File Ini", style = MaterialTheme.typography.labelLarge) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                )
                FilterChip(
                    selected = state.useDonorFile && donorDocument != null,
                    onClick = {
                        if (donorDocument != null) {
                            onSourceModeChanged(true)
                        } else {
                            onPickDonorFile()
                        }
                    },
                    label = {
                        Text(
                            text = if (donorDocument != null) "Donor: ${donorDocument.fileName.take(12)}" else "File Donor",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                )
                if (donorParsing) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            }

            if (donorDocument != null && state.useDonorFile) {
                OutlinedButton(
                    onClick = onPickDonorFile,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Ganti File Donor (${donorDocument.fileName})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            // SOURCE section
            SectionBox(
                title = "SUMBER (SOURCE)",
                accent = ShidenCyan,
            ) {
                CharacterDropdown(
                    label = "Karakter Sumber",
                    characters = sourceDoc.characters,
                    selectedId = state.sourceCharId,
                    onSelect = onSourceCharChanged,
                )
                MovesetDropdown(
                    label = "Bagian Moveset Sumber",
                    entries = sourceEntriesForChar,
                    selectedId = selectedSourceEntry?.id,
                    onSelect = onSourceEntryChanged,
                )
            }

            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.ArrowDownward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }

            // TARGET section
            SectionBox(
                title = "TUJUAN (TARGET)",
                accent = ShidenAmber,
            ) {
                CharacterDropdown(
                    label = "Karakter Tujuan",
                    characters = mainDocument.characters,
                    selectedId = state.targetCharId,
                    onSelect = onTargetCharChanged,
                )
                MovesetDropdown(
                    label = "Bagian Moveset Tujuan",
                    entries = targetEntriesForChar,
                    selectedId = selectedTargetEntry?.id,
                    onSelect = onTargetEntryChanged,
                )
            }

            // Slot safety indicator
            if (selectedSourceEntry != null && selectedTargetEntry != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (exceedsCapacity || !selectedTargetEntry.isEditable) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(
                        1.dp,
                        if (exceedsCapacity || !selectedTargetEntry.isEditable) {
                            ShidenRose
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = if (exceedsCapacity) {
                                "Kapasitas slot tidak cukup ($sourceRefLen B > $targetCap B)"
                            } else if (!selectedTargetEntry.isEditable) {
                                selectedTargetEntry.editRestrictionReason ?: "Target tidak dapat diedit"
                            } else {
                                "Aman untuk di-patch • Slot ${targetCap} B (Sumber ${sourceRefLen} B)"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (exceedsCapacity || !selectedTargetEntry.isEditable) ShidenRose else ShidenCyan,
                        )
                        Text(
                            text = "${selectedSourceEntry.reference ?: selectedSourceEntry.internalName} → ${formatHexOffset(selectedTargetEntry.referenceOffset ?: selectedTargetEntry.offset)}",
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = onApplyReplace,
                    enabled = selectedSourceEntry != null &&
                        selectedTargetEntry != null &&
                        selectedTargetEntry.isEditable &&
                        !exceedsCapacity,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("confirm_apply_replace_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ShidenVioletBright,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.action_apply_replace))
                }
            }
        }
    }
}

@Composable
private fun SectionBox(
    title: String,
    accent: Color,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
            )
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CharacterDropdown(
    label: String,
    characters: List<CharacterInfo>,
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = characters.find { it.internalId.equals(selectedId, ignoreCase = true) }
        ?: characters.firstOrNull()

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
    ) {
        OutlinedTextField(
            value = selected?.let { "${it.displayName} (${it.internalId})" } ?: "-",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            characters.forEach { character ->
                DropdownMenuItem(
                    text = {
                        Text("${character.displayName} (${character.internalId})")
                    },
                    onClick = {
                        onSelect(character.internalId)
                        expanded = false
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MovesetDropdown(
    label: String,
    entries: List<MovesetEntry>,
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = entries.find { it.id == selectedId } ?: entries.firstOrNull()

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
    ) {
        OutlinedTextField(
            value = selected?.let { "${it.displayName} • ${it.internalName}" } ?: "Tidak ada moveset",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            entries.forEach { entry ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = entry.displayName + if (!entry.isEditable) " (Terkunci)" else "",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = "${entry.internalName} @ ${formatHexOffset(entry.offset)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    onClick = {
                        onSelect(entry.id)
                        expanded = false
                    },
                )
            }
        }
    }
}
