package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.editor.BackupManager
import com.example.data.editor.MovesetEditor
import com.example.data.editor.SaveManager
import com.example.data.editor.ValidationManager
import com.example.data.parser.XfbinParser
import com.example.data.picker.XfbinFilePicker
import com.example.data.repository.XfbinRepositoryImpl
import com.example.domain.model.BackupRecord
import com.example.domain.model.MovesetCategory
import com.example.domain.model.MovesetEntry
import com.example.domain.model.ParseResult
import com.example.domain.model.XfbinDocument
import com.example.domain.model.XfbinNode
import com.example.domain.repository.XfbinRepository
import com.example.ui.state.EditorUiState
import com.example.ui.state.ParsingStatus
import com.example.ui.state.ReplaceSheetState
import com.example.ui.state.SearchScope
import com.example.ui.state.WorkspaceTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class EditorViewModel(application: Application) : AndroidViewModel(application) {

    private val filePicker = XfbinFilePicker(application.applicationContext)
    private val backupManager = BackupManager(application.applicationContext)
    private val validationManager = ValidationManager()
    private val repository: XfbinRepository = XfbinRepositoryImpl(
        filePicker = filePicker,
        parser = XfbinParser(),
        editor = MovesetEditor(),
        validationManager = validationManager,
        backupManager = backupManager,
        saveManager = SaveManager(filePicker, validationManager, backupManager),
    )

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    val filteredMovesets: StateFlow<List<MovesetEntry>> = _uiState
        .combine(_uiState) { state, _ ->
            filterMovesets(
                doc = state.document,
                query = state.searchQuery,
                scope = state.searchScope,
                characterId = state.selectedCharacterFilter,
                category = state.selectedCategoryFilter,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val filteredNodes: StateFlow<List<XfbinNode>> = _uiState
        .combine(_uiState) { state, _ ->
            filterNodes(state.document, state.searchQuery, state.selectedCharacterFilter)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        refreshBackups()
    }

    fun openXfbinFile(uri: Uri, forceReadOnly: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    parsingStatus = ParsingStatus.Working(0.05f, "Membuka file…"),
                    pendingError = null,
                )
            }
            val result = repository.loadAndParse(
                uri = uri,
                forceReadOnly = forceReadOnly,
                onProgress = { progress, msg ->
                    _uiState.update {
                        it.copy(parsingStatus = ParsingStatus.Working(progress, msg))
                    }
                },
            )
            handleParseResult(result)
        }
    }

    fun openDonorXfbinFile(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(donorParsing = true) }
            val result = repository.loadAndParse(uri = uri, forceReadOnly = true)
            when (result) {
                is ParseResult.Success -> {
                    val donor = result.document
                    val firstChar = donor.characters.firstOrNull()?.internalId
                    val firstEntry = donor.movesets.firstOrNull { it.characterId == firstChar }?.id
                        ?: donor.movesets.firstOrNull()?.id
                    _uiState.update { state ->
                        state.copy(
                            donorDocument = donor,
                            donorParsing = false,
                            replaceSheet = state.replaceSheet.copy(
                                useDonorFile = true,
                                sourceCharId = firstChar,
                                sourceEntryId = firstEntry,
                            ),
                            snackbarMessage = "File donor dimuat: ${donor.fileName} (${donor.movesets.size} moveset)",
                        )
                    }
                }
                is ParseResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            donorParsing = false,
                            snackbarMessage = "Gagal membuka donor: ${result.reason}",
                        )
                    }
                }
            }
        }
    }

    fun openPendingErrorReadOnly() {
        val error = _uiState.value.pendingError ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    pendingError = null,
                    parsingStatus = ParsingStatus.Working(0.1f, "Membuka mode Read-Only…"),
                )
            }
            val result = if (error.rawBytes != null) {
                repository.parseRawBytes(
                    fileName = error.fileName,
                    bytes = error.rawBytes,
                    uri = error.uri,
                    forceReadOnly = true,
                    onProgress = { p, m ->
                        _uiState.update { it.copy(parsingStatus = ParsingStatus.Working(p, m)) }
                    },
                )
            } else if (error.uri != null) {
                repository.loadAndParse(
                    uri = error.uri,
                    forceReadOnly = true,
                    onProgress = { p, m ->
                        _uiState.update { it.copy(parsingStatus = ParsingStatus.Working(p, m)) }
                    },
                )
            } else {
                error
            }
            handleParseResult(result)
        }
    }

    fun dismissErrorDialog() {
        _uiState.update { it.copy(pendingError = null) }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun onSearchScopeChanged(scope: SearchScope) {
        _uiState.update { it.copy(searchScope = scope) }
    }

    fun onTabSelected(tab: WorkspaceTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun onCharacterFilterSelected(characterId: String?) {
        _uiState.update { state ->
            val next = if (state.selectedCharacterFilter == characterId) null else characterId
            state.copy(selectedCharacterFilter = next)
        }
    }

    fun onCategoryFilterSelected(category: MovesetCategory?) {
        _uiState.update { state ->
            val next = if (state.selectedCategoryFilter == category) null else category
            state.copy(selectedCategoryFilter = next)
        }
    }

    fun selectMoveset(entryId: String, openSheet: Boolean) {
        _uiState.update {
            it.copy(
                selectedEntryId = entryId,
                showPropertySheet = openSheet,
            )
        }
    }

    fun dismissPropertySheet() {
        _uiState.update { it.copy(showPropertySheet = false) }
    }

    fun openReplaceSheet(presetTargetEntryId: String? = null) {
        val doc = _uiState.value.document ?: return
        if (doc.isReadOnly) {
            _uiState.update {
                it.copy(snackbarMessage = "Mode Read-Only aktif — Replace dinonaktifkan untuk menjaga keamanan file.")
            }
            return
        }
        val targetEntry = presetTargetEntryId?.let { id -> doc.movesets.find { it.id == id } }
            ?: _uiState.value.selectedEntry
            ?: doc.movesets.firstOrNull { it.isEditable }
            ?: doc.movesets.firstOrNull()

        val sourceDoc = if (_uiState.value.replaceSheet.useDonorFile && _uiState.value.donorDocument != null) {
            _uiState.value.donorDocument!!
        } else {
            doc
        }
        val defaultSource = sourceDoc.movesets.firstOrNull { it.id != targetEntry?.id }
            ?: sourceDoc.movesets.firstOrNull()

        _uiState.update {
            it.copy(
                showPropertySheet = false,
                replaceSheet = ReplaceSheetState(
                    isVisible = true,
                    useDonorFile = it.donorDocument != null && it.replaceSheet.useDonorFile,
                    sourceCharId = defaultSource?.characterId,
                    sourceEntryId = defaultSource?.id,
                    targetCharId = targetEntry?.characterId,
                    targetEntryId = targetEntry?.id,
                ),
            )
        }
    }

    fun dismissReplaceSheet() {
        _uiState.update { it.copy(replaceSheet = it.replaceSheet.copy(isVisible = false)) }
    }

    fun updateReplaceSourceMode(useDonor: Boolean) {
        val mainDoc = _uiState.value.document ?: return
        val sourceDoc = if (useDonor) _uiState.value.donorDocument else mainDoc
        val firstSource = sourceDoc?.movesets?.firstOrNull()
        _uiState.update {
            it.copy(
                replaceSheet = it.replaceSheet.copy(
                    useDonorFile = useDonor,
                    sourceCharId = firstSource?.characterId,
                    sourceEntryId = firstSource?.id,
                )
            )
        }
    }

    fun updateReplaceSourceChar(charId: String) {
        val sourceDoc = activeSourceDocument() ?: return
        val firstEntry = sourceDoc.movesets.firstOrNull { it.characterId == charId }?.id
        _uiState.update {
            it.copy(
                replaceSheet = it.replaceSheet.copy(
                    sourceCharId = charId,
                    sourceEntryId = firstEntry,
                )
            )
        }
    }

    fun updateReplaceSourceEntry(entryId: String) {
        _uiState.update {
            it.copy(replaceSheet = it.replaceSheet.copy(sourceEntryId = entryId))
        }
    }

    fun updateReplaceTargetChar(charId: String) {
        val doc = _uiState.value.document ?: return
        val firstEntry = doc.movesets.firstOrNull { it.characterId == charId && it.isEditable }?.id
            ?: doc.movesets.firstOrNull { it.characterId == charId }?.id
        _uiState.update {
            it.copy(
                replaceSheet = it.replaceSheet.copy(
                    targetCharId = charId,
                    targetEntryId = firstEntry,
                )
            )
        }
    }

    fun updateReplaceTargetEntry(entryId: String) {
        _uiState.update {
            it.copy(replaceSheet = it.replaceSheet.copy(targetEntryId = entryId))
        }
    }

    fun applyReplace() {
        val state = _uiState.value
        val doc = state.document ?: return
        val sourceDoc = activeSourceDocument() ?: return
        val sourceEntry = sourceDoc.movesets.find { it.id == state.replaceSheet.sourceEntryId }
        val targetEntry = doc.movesets.find { it.id == state.replaceSheet.targetEntryId }

        if (sourceEntry == null || targetEntry == null) {
            _uiState.update { it.copy(snackbarMessage = "Pilih karakter & bagian moveset sumber serta tujuan terlebih dahulu.") }
            return
        }

        val sourceLabel = if (state.replaceSheet.useDonorFile && state.donorDocument != null) {
            "${sourceEntry.characterId} • ${sourceEntry.displayName} (Donor)"
        } else {
            "${sourceEntry.characterId} • ${sourceEntry.displayName}"
        }

        viewModelScope.launch {
            val result = repository.replaceMoveset(doc, sourceEntry, targetEntry, sourceLabel)
            if (result.success && result.updatedDocument != null) {
                _uiState.update {
                    it.copy(
                        document = result.updatedDocument,
                        selectedEntryId = targetEntry.id,
                        replaceSheet = it.replaceSheet.copy(isVisible = false),
                        snackbarMessage = result.message,
                    )
                }
            } else {
                _uiState.update {
                    it.copy(snackbarMessage = result.message)
                }
            }
        }
    }

    fun restoreSelectedEntry(entryId: String) {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            val updated = repository.restoreEntry(doc, entryId)
            _uiState.update {
                it.copy(
                    document = updated,
                    snackbarMessage = "Moveset dikembalikan ke kondisi asli.",
                )
            }
        }
    }

    fun requestRestoreAll() {
        val doc = _uiState.value.document ?: return
        if (!doc.hasUnsavedChanges) {
            _uiState.update { it.copy(snackbarMessage = "Tidak ada perubahan yang perlu dipulihkan.") }
            return
        }
        _uiState.update { it.copy(showRestoreConfirmDialog = true) }
    }

    fun dismissRestoreConfirm() {
        _uiState.update { it.copy(showRestoreConfirmDialog = false) }
    }

    fun confirmRestoreAll() {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            val restored = repository.restoreAll(doc)
            _uiState.update {
                it.copy(
                    document = restored,
                    showRestoreConfirmDialog = false,
                    snackbarMessage = "Semua perubahan berhasil dikembalikan ke file asli.",
                )
            }
        }
    }

    fun requestSaveValidation() {
        val doc = _uiState.value.document ?: return
        if (doc.isReadOnly) {
            _uiState.update { it.copy(snackbarMessage = "File dalam mode Read-Only tidak dapat disimpan.") }
            return
        }
        viewModelScope.launch {
            val report = repository.validateDocument(doc)
            _uiState.update {
                it.copy(
                    pendingSaveReport = report,
                    showConfirmSaveDialog = true,
                )
            }
        }
    }

    fun dismissConfirmSave() {
        _uiState.update { it.copy(showConfirmSaveDialog = false) }
    }

    fun saveDocumentToUri(destinationUri: Uri) {
        val doc = _uiState.value.document ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    showConfirmSaveDialog = false,
                    isSaving = true,
                )
            }
            val result = repository.saveDocument(doc, destinationUri)
            refreshBackups()
            _uiState.update {
                it.copy(
                    isSaving = false,
                    pendingSaveReport = result.validationReport,
                    snackbarMessage = result.message,
                )
            }
        }
    }

    fun suggestedSaveFileName(): String {
        val name = _uiState.value.document?.fileName ?: "character.xfbin"
        val base = name.substringBeforeLast('.')
        return "${base}_shiden_edited.xfbin"
    }

    fun openBackupSheet() {
        refreshBackups()
        _uiState.update { it.copy(showBackupSheet = true) }
    }

    fun dismissBackupSheet() {
        _uiState.update { it.copy(showBackupSheet = false) }
    }

    fun restoreFromBackup(record: BackupRecord) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    showBackupSheet = false,
                    parsingStatus = ParsingStatus.Working(0.2f, "Memulihkan backup ${record.fileName}…"),
                )
            }
            val result = repository.restoreFromBackup(record)
            handleParseResult(result, customSuccessMessage = "Backup ${record.fileName} berhasil dimuat.")
        }
    }

    fun toggleDiagnosticsDialog(show: Boolean) {
        _uiState.update { it.copy(showDiagnosticsDialog = show) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    private fun refreshBackups() {
        viewModelScope.launch {
            val list = repository.listBackups()
            _uiState.update { it.copy(backups = list) }
        }
    }

    private fun activeSourceDocument(): XfbinDocument? {
        val state = _uiState.value
        return if (state.replaceSheet.useDonorFile && state.donorDocument != null) {
            state.donorDocument
        } else {
            state.document
        }
    }

    private fun handleParseResult(result: ParseResult, customSuccessMessage: String? = null) {
        when (result) {
            is ParseResult.Success -> {
                val doc = result.document
                val msg = customSuccessMessage ?: buildString {
                    append("${doc.fileName} dimuat (${doc.movesets.size} moveset, ${doc.nodes.size} node)")
                    if (doc.isReadOnly) append(" • READ-ONLY")
                }
                _uiState.update {
                    it.copy(
                        document = doc,
                        parsingStatus = ParsingStatus.Idle,
                        selectedEntryId = doc.movesets.firstOrNull()?.id,
                        selectedCharacterFilter = null,
                        selectedCategoryFilter = null,
                        searchQuery = "",
                        pendingError = null,
                        snackbarMessage = msg,
                    )
                }
            }
            is ParseResult.Failure -> {
                _uiState.update {
                    it.copy(
                        parsingStatus = ParsingStatus.Idle,
                        pendingError = result,
                    )
                }
            }
        }
    }

    private fun filterMovesets(
        doc: XfbinDocument?,
        query: String,
        scope: SearchScope,
        characterId: String?,
        category: MovesetCategory?,
    ): List<MovesetEntry> {
        val list = doc?.movesets ?: return emptyList()
        val trimmed = query.trim().lowercase()
        return list.filter { entry ->
            if (characterId != null && !entry.characterId.equals(characterId, ignoreCase = true)) {
                return@filter false
            }
            if (category != null && entry.category != category) {
                return@filter false
            }
            if (trimmed.isEmpty()) return@filter true
            when (scope) {
                SearchScope.ALL ->
                    entry.displayName.lowercase().contains(trimmed) ||
                        entry.internalName.lowercase().contains(trimmed) ||
                        entry.characterName.lowercase().contains(trimmed) ||
                        entry.characterId.lowercase().contains(trimmed) ||
                        entry.nodeName.lowercase().contains(trimmed) ||
                        (entry.functionName?.lowercase()?.contains(trimmed) == true) ||
                        (entry.reference?.lowercase()?.contains(trimmed) == true)
                SearchScope.CHARACTER ->
                    entry.characterName.lowercase().contains(trimmed) ||
                        entry.characterId.lowercase().contains(trimmed)
                SearchScope.FUNCTION ->
                    entry.functionName?.lowercase()?.contains(trimmed) == true ||
                        entry.internalName.lowercase().contains(trimmed)
                SearchScope.NODE ->
                    entry.nodeName.lowercase().contains(trimmed) ||
                        "node ${entry.nodeIndex}".contains(trimmed)
                SearchScope.REFERENCE ->
                    entry.reference?.lowercase()?.contains(trimmed) == true
            }
        }
    }

    private fun filterNodes(
        doc: XfbinDocument?,
        query: String,
        characterId: String?,
    ): List<XfbinNode> {
        val list = doc?.nodes ?: return emptyList()
        val trimmed = query.trim().lowercase()
        return list.filter { node ->
            if (characterId != null && !node.detectedCharacterId.equals(characterId, ignoreCase = true)) {
                return@filter false
            }
            if (trimmed.isEmpty()) return@filter true
            node.name.lowercase().contains(trimmed) ||
                node.chunkType.lowercase().contains(trimmed) ||
                node.filePath.lowercase().contains(trimmed) ||
                (node.detectedCharacterId?.lowercase()?.contains(trimmed) == true)
        }
    }
}
