package com.example.ui.state

import com.example.domain.model.BackupRecord
import com.example.domain.model.MovesetCategory
import com.example.domain.model.MovesetEntry
import com.example.domain.model.ParseResult
import com.example.domain.model.ValidationReport
import com.example.domain.model.XfbinDocument

enum class SearchScope(val label: String) {
    ALL("Semua"),
    CHARACTER("Character"),
    FUNCTION("Function"),
    NODE("Node"),
    REFERENCE("Reference"),
}

enum class WorkspaceTab(val label: String) {
    MOVESETS("Moveset"),
    NODES("Node XFBIN"),
}

sealed interface ParsingStatus {
    data object Idle : ParsingStatus
    data class Working(val progress: Float, val message: String) : ParsingStatus
}

data class ReplaceSheetState(
    val isVisible: Boolean = false,
    val useDonorFile: Boolean = false,
    val sourceCharId: String? = null,
    val sourceEntryId: String? = null,
    val targetCharId: String? = null,
    val targetEntryId: String? = null,
)

data class EditorUiState(
    val document: XfbinDocument? = null,
    val donorDocument: XfbinDocument? = null,
    val parsingStatus: ParsingStatus = ParsingStatus.Idle,
    val donorParsing: Boolean = false,
    val selectedEntryId: String? = null,
    val selectedCharacterFilter: String? = null,
    val selectedCategoryFilter: MovesetCategory? = null,
    val searchQuery: String = "",
    val searchScope: SearchScope = SearchScope.ALL,
    val activeTab: WorkspaceTab = WorkspaceTab.MOVESETS,
    val showPropertySheet: Boolean = false,
    val showDiagnosticsDialog: Boolean = false,
    val showRestoreConfirmDialog: Boolean = false,
    val showBackupSheet: Boolean = false,
    val replaceSheet: ReplaceSheetState = ReplaceSheetState(),
    val pendingError: ParseResult.Failure? = null,
    val pendingSaveReport: ValidationReport? = null,
    val showConfirmSaveDialog: Boolean = false,
    val backups: List<BackupRecord> = emptyList(),
    val snackbarMessage: String? = null,
    val isSaving: Boolean = false,
) {
    val selectedEntry: MovesetEntry?
        get() = document?.movesets?.find { it.id == selectedEntryId }

    val statusText: String
        get() {
            val doc = document ?: return "Siap • 100% Offline"
            return when {
                parsingStatus is ParsingStatus.Working -> parsingStatus.message
                isSaving -> "Menyimpan file XFBIN…"
                doc.isReadOnly -> "Mode Read-Only • ${doc.fileName}"
                doc.hasUnsavedChanges -> "${doc.modifiedCount} moveset diubah (${doc.editHistory.size} aksi)"
                else -> "Siap • ${doc.parseMode.name.replace('_', ' ')}"
            }
        }
}
