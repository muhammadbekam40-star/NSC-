package com.example.ui.screen

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.MovesetCategory
import com.example.domain.model.MovesetEntry
import com.example.domain.model.XfbinDocument
import com.example.domain.model.XfbinNode
import com.example.ui.components.BackupHistorySheet
import com.example.ui.components.CharacterInfoCard
import com.example.ui.components.ConfirmSaveDialog
import com.example.ui.components.DiagnosticsDialog
import com.example.ui.components.EmptyWorkspaceView
import com.example.ui.components.MovesetListItem
import com.example.ui.components.ParseErrorDialog
import com.example.ui.components.PropertyPanelContent
import com.example.ui.components.PropertyPanelSheet
import com.example.ui.components.ReplaceMovesetSheet
import com.example.ui.components.RestoreConfirmDialog
import com.example.ui.components.ShidenTopBar
import com.example.ui.components.StatusBarFooter
import com.example.ui.components.formatByteSize
import com.example.ui.components.formatHexOffset
import com.example.ui.state.EditorUiState
import com.example.ui.state.ParsingStatus
import com.example.ui.state.SearchScope
import com.example.ui.state.WorkspaceTab
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.ShidenAmber
import com.example.ui.theme.ShidenCyan
import com.example.ui.theme.ShidenEmerald
import com.example.ui.theme.ShidenVioletBright
import com.example.ui.viewmodel.EditorViewModel

@Composable
fun ShidenEditorScreen(
    viewModel: EditorViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val filteredMovesets by viewModel.filteredMovesets.collectAsStateWithLifecycle()
    val filteredNodes by viewModel.filteredNodes.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Zero-permission Android Storage Access Framework launchers
    val openFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.openXfbinFile(uri)
        }
    }

    val openDonorLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewModel.openDonorXfbinFile(uri)
        }
    }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            viewModel.saveDocumentToUri(uri)
        }
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            ShidenTopBar(
                document = state.document,
                backupCount = state.backups.size,
                onOpenFile = { openFileLauncher.launch(arrayOf("*/*")) },
                onOpenBackups = viewModel::openBackupSheet,
                onOpenDiagnostics = { viewModel.toggleDiagnosticsDialog(true) },
            )
        },
        bottomBar = {
            Column {
                val doc = state.document
                if (doc != null) {
                    EditorActionBar(
                        document = doc,
                        isSaving = state.isSaving,
                        onReplace = { viewModel.openReplaceSheet() },
                        onRestore = viewModel::requestRestoreAll,
                        onSave = viewModel::requestSaveValidation,
                    )
                }
                StatusBarFooter(
                    document = doc,
                    statusText = state.statusText,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            val doc = state.document
            if (doc == null) {
                EmptyWorkspaceView(
                    backupCount = state.backups.size,
                    onOpenFile = { openFileLauncher.launch(arrayOf("*/*")) },
                    onOpenBackups = viewModel::openBackupSheet,
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isWideLayout = maxWidth >= 720.dp
                    if (isWideLayout) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            WorkspaceColumn(
                                document = doc,
                                state = state,
                                movesets = filteredMovesets,
                                nodes = filteredNodes,
                                onSearchQuery = viewModel::onSearchQueryChanged,
                                onSearchScope = viewModel::onSearchScopeChanged,
                                onSelectCharFilter = viewModel::onCharacterFilterSelected,
                                onSelectCategoryFilter = viewModel::onCategoryFilterSelected,
                                onTabSelected = viewModel::onTabSelected,
                                onSelectMoveset = { id -> viewModel.selectMoveset(id, openSheet = false) },
                                onQuickReplace = { id -> viewModel.openReplaceSheet(id) },
                                modifier = Modifier
                                    .weight(1.25f)
                                    .fillMaxHeight(),
                            )
                            // Supporting Property Panel on tablets / foldables
                            Surface(
                                modifier = Modifier
                                    .weight(0.95f)
                                    .fillMaxHeight()
                                    .padding(end = 16.dp, top = 8.dp, bottom = 10.dp),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                val selected = state.selectedEntry
                                if (selected != null) {
                                    PropertyPanelContent(
                                        entry = selected,
                                        onReplaceClicked = { viewModel.openReplaceSheet(selected.id) },
                                        onRestoreClicked = { viewModel.restoreSelectedEntry(selected.id) },
                                        modifier = Modifier.padding(16.dp),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.fillMaxSize().padding(20.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "Pilih moveset untuk melihat Property Panel",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        WorkspaceColumn(
                            document = doc,
                            state = state,
                            movesets = filteredMovesets,
                            nodes = filteredNodes,
                            onSearchQuery = viewModel::onSearchQueryChanged,
                            onSearchScope = viewModel::onSearchScopeChanged,
                            onSelectCharFilter = viewModel::onCharacterFilterSelected,
                            onSelectCategoryFilter = viewModel::onCategoryFilterSelected,
                            onTabSelected = viewModel::onTabSelected,
                            onSelectMoveset = { id -> viewModel.selectMoveset(id, openSheet = true) },
                            onQuickReplace = { id -> viewModel.openReplaceSheet(id) },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }

            // Parsing progress overlay
            AnimatedVisibility(
                visible = state.parsingStatus is ParsingStatus.Working,
                enter = fadeIn(),
                exit = fadeOut(),
            ) {
                val status = state.parsingStatus as? ParsingStatus.Working
                if (status != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .padding(28.dp)
                                .fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(22.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = "Memproses File XFBIN",
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                LinearProgressIndicator(
                                    progress = { status.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp),
                                    color = ShidenCyan,
                                    trackColor = MaterialTheme.colorScheme.surfaceContainer,
                                )
                                Text(
                                    text = status.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Modal Property Panel for Compact phones
    val selectedForSheet = state.selectedEntry
    if (state.showPropertySheet && selectedForSheet != null) {
        PropertyPanelSheet(
            entry = selectedForSheet,
            onDismiss = viewModel::dismissPropertySheet,
            onReplaceClicked = { viewModel.openReplaceSheet(selectedForSheet.id) },
            onRestoreClicked = { viewModel.restoreSelectedEntry(selectedForSheet.id) },
        )
    }

    // Replace Moveset Modal Sheet
    val mainDoc = state.document
    if (state.replaceSheet.isVisible && mainDoc != null) {
        ReplaceMovesetSheet(
            mainDocument = mainDoc,
            donorDocument = state.donorDocument,
            donorParsing = state.donorParsing,
            state = state.replaceSheet,
            onDismiss = viewModel::dismissReplaceSheet,
            onPickDonorFile = { openDonorLauncher.launch(arrayOf("*/*")) },
            onSourceModeChanged = viewModel::updateReplaceSourceMode,
            onSourceCharChanged = viewModel::updateReplaceSourceChar,
            onSourceEntryChanged = viewModel::updateReplaceSourceEntry,
            onTargetCharChanged = viewModel::updateReplaceTargetChar,
            onTargetEntryChanged = viewModel::updateReplaceTargetEntry,
            onApplyReplace = viewModel::applyReplace,
        )
    }

    // Pre-save confirmation & validation dialog
    val saveReport = state.pendingSaveReport
    if (state.showConfirmSaveDialog && saveReport != null && mainDoc != null) {
        ConfirmSaveDialog(
            report = saveReport,
            editCount = mainDoc.editHistory.size,
            onDismiss = viewModel::dismissConfirmSave,
            onProceedSave = {
                viewModel.dismissConfirmSave()
                saveFileLauncher.launch(viewModel.suggestedSaveFileName())
            },
        )
    }

    // Parse error dialog with Read-Only option
    val pendingError = state.pendingError
    if (pendingError != null) {
        ParseErrorDialog(
            error = pendingError,
            onDismiss = viewModel::dismissErrorDialog,
            onOpenReadOnly = viewModel::openPendingErrorReadOnly,
        )
    }

    // Restore all confirm dialog
    if (state.showRestoreConfirmDialog && mainDoc != null) {
        RestoreConfirmDialog(
            editCount = mainDoc.editHistory.size,
            onDismiss = viewModel::dismissRestoreConfirm,
            onConfirm = viewModel::confirmRestoreAll,
        )
    }

    // Diagnostics dialog
    if (state.showDiagnosticsDialog && mainDoc != null) {
        DiagnosticsDialog(
            document = mainDoc,
            onDismiss = { viewModel.toggleDiagnosticsDialog(false) },
        )
    }

    // Backup history sheet
    if (state.showBackupSheet) {
        BackupHistorySheet(
            backups = state.backups,
            onDismiss = viewModel::dismissBackupSheet,
            onRestoreBackup = viewModel::restoreFromBackup,
        )
    }
}

@Composable
private fun WorkspaceColumn(
    document: XfbinDocument,
    state: EditorUiState,
    movesets: List<MovesetEntry>,
    nodes: List<XfbinNode>,
    onSearchQuery: (String) -> Unit,
    onSearchScope: (SearchScope) -> Unit,
    onSelectCharFilter: (String?) -> Unit,
    onSelectCategoryFilter: (MovesetCategory?) -> Unit,
    onTabSelected: (WorkspaceTab) -> Unit,
    onSelectMoveset: (String) -> Unit,
    onQuickReplace: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Spacer(modifier = Modifier.height(2.dp))
        CharacterInfoCard(
            document = document,
            selectedCharacterFilter = state.selectedCharacterFilter,
            onSelectCharacterFilter = onSelectCharFilter,
        )

        // Search bar
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchQuery,
            placeholder = {
                Text(
                    text = stringResource(R.string.search_placeholder),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQuery("") }) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_search_clear),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_input"),
        )

        // Search scope filter chips (Function, Character, Node, Reference)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SearchScope.entries.forEach { scope ->
                FilterChip(
                    selected = state.searchScope == scope,
                    onClick = { onSearchScope(scope) },
                    label = {
                        Text(scope.label, style = MaterialTheme.typography.labelLarge)
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = ShidenCyan,
                    ),
                    modifier = Modifier.testTag("scope_chip_${scope.name.lowercase()}"),
                )
            }
        }

        // Tabs: Moveset vs Node XFBIN
        TabRow(
            selectedTabIndex = state.activeTab.ordinal,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.primary,
            indicator = { tabPositions ->
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(tabPositions[state.activeTab.ordinal]),
                    color = MaterialTheme.colorScheme.primary,
                )
            },
        ) {
            Tab(
                selected = state.activeTab == WorkspaceTab.MOVESETS,
                onClick = { onTabSelected(WorkspaceTab.MOVESETS) },
                text = { Text("Moveset (${movesets.size})", style = MaterialTheme.typography.labelLarge) },
                modifier = Modifier.testTag("tab_movesets"),
            )
            Tab(
                selected = state.activeTab == WorkspaceTab.NODES,
                onClick = { onTabSelected(WorkspaceTab.NODES) },
                text = { Text("Node XFBIN (${nodes.size})", style = MaterialTheme.typography.labelLarge) },
                modifier = Modifier.testTag("tab_nodes"),
            )
        }

        if (state.activeTab == WorkspaceTab.MOVESETS) {
            // Optional quick category chips
            val availableCats = remember(document.movesets) {
                document.movesets.map { it.category }.distinct().sortedBy { it.sortOrder }
            }
            if (availableCats.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    availableCats.forEach { cat ->
                        FilterChip(
                            selected = state.selectedCategoryFilter == cat,
                            onClick = { onSelectCategoryFilter(cat) },
                            label = {
                                Text(cat.shortBadge, style = MaterialTheme.typography.labelSmall)
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }
            }

            if (movesets.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Tidak ada moveset yang cocok dengan filter pencarian.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .testTag("moveset_list"),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(movesets, key = { it.id }) { entry ->
                        MovesetListItem(
                            entry = entry,
                            isSelected = state.selectedEntryId == entry.id,
                            onClick = { onSelectMoveset(entry.id) },
                            onQuickReplace = { onQuickReplace(entry.id) },
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("node_list"),
                contentPadding = PaddingValues(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(nodes, key = { "${it.index}_${it.payloadOffset}" }) { node ->
                    NodeItemCard(node = node)
                }
            }
        }
    }
}

@Composable
private fun NodeItemCard(node: XfbinNode) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.AccountTree,
                contentDescription = null,
                tint = if (node.isRecognized) ShidenEmerald else ShidenAmber,
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "#${node.index} • ${node.name}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = node.chunkType,
                    style = MonoCodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Offset ${formatHexOffset(node.payloadOffset)} • ${formatByteSize(node.payloadSize.toLong())}" +
                        (if (!node.isRecognized) " • Dipertahankan utuh" else ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (node.isRecognized) ShidenCyan else ShidenAmber,
                )
            }
        }
    }
}

@Composable
private fun EditorActionBar(
    document: XfbinDocument,
    isSaving: Boolean,
    onReplace: () -> Unit,
    onRestore: () -> Unit,
    onSave: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = onRestore,
                enabled = document.hasUnsavedChanges && !isSaving,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("action_restore_button"),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.action_restore),
                    maxLines = 1,
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            Button(
                onClick = onReplace,
                enabled = !document.isReadOnly && !isSaving,
                modifier = Modifier
                    .weight(1.1f)
                    .height(48.dp)
                    .testTag("action_replace_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = ShidenCyan,
                ),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.action_replace),
                    maxLines = 1,
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            Button(
                onClick = onSave,
                enabled = !document.isReadOnly && !isSaving,
                modifier = Modifier
                    .weight(1.1f)
                    .height(48.dp)
                    .testTag("action_save_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShidenVioletBright,
                    contentColor = Color.White,
                ),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.action_save),
                    maxLines = 1,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
