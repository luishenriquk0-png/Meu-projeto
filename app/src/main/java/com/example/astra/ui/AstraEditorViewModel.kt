package com.example.astra.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.astra.autocomplete.AstraCompletionEngine
import com.example.astra.autocomplete.CompletionItem
import com.example.astra.autocomplete.LspCompletionRequest
import com.example.astra.editor.EditorTabState
import com.example.astra.editor.EditorTextEngine
import com.example.astra.files.FileNode
import com.example.astra.files.SearchMatch
import com.example.astra.files.WorkspaceManager
import com.example.astra.files.WorkspaceRoot
import com.example.astra.language.CodeFormatter
import com.example.astra.language.IncrementalLexer
import com.example.astra.language.LanguageRegistry
import com.example.astra.settings.EditorSettings
import com.example.astra.settings.SessionSnapshot
import com.example.astra.settings.SettingsRepository
import com.example.astra.settings.TabSnapshot
import com.example.astra.terminal.ExecutionState
import com.example.astra.terminal.TerminalEngine
import com.example.astra.terminal.TerminalSessionState
import com.example.ui.theme.AstraThemeMode
import com.example.ui.theme.DarkPalette
import com.example.ui.theme.GraphitePalette
import com.example.ui.theme.LightPalette
import com.example.ui.theme.SyntaxPalette
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class BottomPanelTab(val label: String) {
  TERMINAL("Terminal"),
  OUTPUT("Saida"),
  ERRORS("Erros"),
  PROJECT_SEARCH("Busca no Projeto"),
}

sealed interface UnsavedAction {
  data class CloseTab(val tabId: String) : UnsavedAction
  data object CloseAllTabs : UnsavedAction
  data class ReloadTab(val tabId: String) : UnsavedAction
}

sealed interface IdeDialogState {
  data object None : IdeDialogState
  data class NewFile(val parentDir: FileNode? = null) : IdeDialogState
  data class NewFolder(val parentDir: FileNode? = null) : IdeDialogState
  data class RenameNode(val node: FileNode) : IdeDialogState
  data class DeleteNode(val node: FileNode) : IdeDialogState
  data class SaveAs(val tabId: String) : IdeDialogState
  data class UnsavedPrompt(val action: UnsavedAction, val fileName: String) : IdeDialogState
  data object GoToLine : IdeDialogState
  data object ProjectSearch : IdeDialogState
  data object FontSizePicker : IdeDialogState
  data object ZoomPicker : IdeDialogState
  data class HelpInfo(val topic: HelpTopic) : IdeDialogState
}

enum class HelpTopic(val title: String) {
  SHORTCUTS("Comandos e Fluxo do Editor"),
  LANGUAGES("Linguagens Suportadas"),
  ABOUT("Sobre o Astra Editor"),
}

class AstraEditorViewModel(application: Application) : AndroidViewModel(application) {

  private val workspaceManager = WorkspaceManager(application)
  private val settingsRepository = SettingsRepository(application)
  private val lexer = IncrementalLexer()
  private val completionEngine = AstraCompletionEngine()

  var settings by mutableStateOf(EditorSettings())
    private set

  var workspaceRoot by mutableStateOf(workspaceManager.getLocalWorkspaceRoot())
    private set

  var fileTreeNodes by mutableStateOf<List<FileNode>>(emptyList())
    private set

  var selectedFileNode by mutableStateOf<FileNode?>(null)
    private set

  private val expandedFolderIds = mutableSetOf<String>()

  val openTabs = mutableStateListOf<EditorTabState>()

  var activeTabIndex by mutableIntStateOf(-1)
    private set

  val activeTab: EditorTabState?
    get() = openTabs.getOrNull(activeTabIndex)

  // Find & Replace inline bar
  var showFindReplaceBar by mutableStateOf(false)
    private set
  var showReplaceRow by mutableStateOf(false)
    private set
  var findQuery by mutableStateOf("")
    private set
  var replaceQuery by mutableStateOf("")
    private set
  var findCaseSensitive by mutableStateOf(false)
    private set

  // Autocomplete
  var completionItems by mutableStateOf<List<CompletionItem>>(emptyList())
    private set
  var selectedCompletionIndex by mutableIntStateOf(0)
    private set
  var showCompletions by mutableStateOf(false)
    private set
  private var completionPrefixStart: Int = 0

  // Bottom Panel & Global Search
  var activeBottomTab by mutableStateOf(BottomPanelTab.TERMINAL)
    private set
  var projectSearchQuery by mutableStateOf("")
    private set
  var projectSearchResults by mutableStateOf<List<SearchMatch>>(emptyList())
    private set
  var isSearchingProject by mutableStateOf(false)
    private set

  // Dialogs & Status feedback
  var dialogState by mutableStateOf<IdeDialogState>(IdeDialogState.None)
    private set
  var statusMessage by mutableStateOf("Pronto")
    private set
  var zoomBadgeVisible by mutableStateOf(false)
    private set

  // Scroll-to-offset signal for editor
  var pendingScrollToOffset by mutableStateOf<Pair<String, Int>?>(null)
    private set

  val terminalEngine =
    TerminalEngine(
      scope = viewModelScope,
      defaultWorkingDirProvider = {
        if (!workspaceRoot.isSafUri) File(workspaceRoot.pathOrUri)
        else workspaceManager.defaultWorkspaceDir
      },
    )

  val terminalSessions: StateFlow<List<TerminalSessionState>> = terminalEngine.sessions
  val activeTerminalSessionId: StateFlow<String?> = terminalEngine.activeSessionId
  val executionState: StateFlow<ExecutionState> = terminalEngine.executionState

  private val lexJobs = mutableMapOf<String, Job>()
  private var completionJob: Job? = null
  private var findJob: Job? = null
  private var fileTreeJob: Job? = null
  private var projectSearchJob: Job? = null
  private var persistSessionJob: Job? = null
  private var statusClearJob: Job? = null
  private var zoomBadgeJob: Job? = null

  init {
    restoreInitialSession()
  }

  private fun restoreInitialSession() {
    viewModelScope.launch {
      val snapshot = withContext(Dispatchers.IO) { settingsRepository.loadSession() }
      settings = snapshot.settings

      val restoredRoot =
        when {
          !snapshot.workspaceSafUri.isNullOrBlank() ->
            WorkspaceRoot(
              displayName =
                workspaceManager.resolveUriDisplayName(Uri.parse(snapshot.workspaceSafUri)),
              pathOrUri = snapshot.workspaceSafUri,
              isSafUri = true,
            )
          !snapshot.workspaceRootPath.isNullOrBlank() && File(snapshot.workspaceRootPath).isDirectory ->
            WorkspaceRoot(
              displayName = File(snapshot.workspaceRootPath).name.ifBlank { snapshot.workspaceRootPath },
              pathOrUri = snapshot.workspaceRootPath,
              isSafUri = false,
            )
          else -> workspaceManager.getLocalWorkspaceRoot()
        }
      workspaceRoot = restoredRoot

      // Restore tabs
      for (tabSnap in snapshot.openTabs) {
        val draft =
          if (tabSnap.hasDraft) withContext(Dispatchers.IO) { settingsRepository.loadDraft(tabSnap.id) }
          else null

        val diskContent =
          if (tabSnap.pathOrUri.isNotBlank()) {
            workspaceManager.readFileContent(tabSnap.pathOrUri, tabSnap.isSafUri).getOrNull()
          } else null

        val content = draft ?: diskContent ?: continue
        val saved = diskContent ?: content
        val lang = LanguageRegistry.detectFromFileName(tabSnap.title)
        val tab =
          EditorTabState(
            id = tabSnap.id,
            title = tabSnap.title,
            pathOrUri = tabSnap.pathOrUri.takeIf { it.isNotBlank() },
            isSafUri = tabSnap.isSafUri,
            initialContent = content,
            savedContent = saved,
            language = lang,
            initialSelectionStart = tabSnap.cursorStart,
            initialSelectionEnd = tabSnap.cursorEnd,
          )
        openTabs.add(tab)
        refreshHighlighting(tab, immediate = true)
      }

      if (openTabs.isEmpty()) {
        val defaultMain = File(workspaceManager.defaultWorkspaceDir, "src/Main.kt")
        val defaultScript = File(workspaceManager.defaultWorkspaceDir, "scripts/hello.sh")
        if (defaultMain.exists()) {
          openLocalFileInternal(defaultMain)
        }
        if (defaultScript.exists()) {
          openLocalFileInternal(defaultScript, makeActive = false)
        }
      } else {
        val targetIdx =
          openTabs.indexOfFirst { it.id == snapshot.activeTabId }.takeIf { it >= 0 } ?: 0
        activeTabIndex = targetIdx
      }

      refreshFileTree()
      if (settings.showBottomPanel) {
        terminalEngine.ensureInitialSession()
      }
    }
  }

  private suspend fun openLocalFileInternal(file: File, makeActive: Boolean = true) {
    val content = workspaceManager.readFileContent(file.absolutePath, isSafUri = false).getOrNull() ?: return
    val lang = LanguageRegistry.detectFromFileName(file.name)
    val tab =
      EditorTabState(
        id = UUID.randomUUID().toString(),
        title = file.name,
        pathOrUri = file.absolutePath,
        isSafUri = false,
        initialContent = content,
        savedContent = content,
        language = lang,
      )
    openTabs.add(tab)
    refreshHighlighting(tab, immediate = true)
    if (makeActive || activeTabIndex < 0) {
      activeTabIndex = openTabs.lastIndex
    }
  }

  fun refreshFileTree() {
    fileTreeJob?.cancel()
    val rootSnapshot = workspaceRoot
    val expandedSnapshot = expandedFolderIds.toSet()
    fileTreeJob = viewModelScope.launch {
      val nodes = workspaceManager.listTree(rootSnapshot, expandedSnapshot)
      if (workspaceRoot == rootSnapshot) fileTreeNodes = nodes
    }
  }

  fun onFileNodeClicked(node: FileNode) {
    selectedFileNode = node
    if (node.isDirectory) {
      if (node.id in expandedFolderIds) expandedFolderIds.remove(node.id)
      else expandedFolderIds.add(node.id)
      refreshFileTree()
    } else {
      openFileNode(node)
    }
  }

  fun openFileNode(node: FileNode, jumpToLine: Int? = null) {
    val existingIndex = openTabs.indexOfFirst { it.pathOrUri == node.pathOrUri }
    if (existingIndex >= 0) {
      activeTabIndex = existingIndex
      val tab = openTabs[existingIndex]
      if (jumpToLine != null) {
        jumpToLineInTab(tab, jumpToLine)
      }
      scheduleSessionSave()
      return
    }

    viewModelScope.launch {
      val result = workspaceManager.readFileContent(node.pathOrUri, node.isSafUri)
      result
        .onSuccess { content ->
          val lang = LanguageRegistry.detectFromFileName(node.name)
          val tab =
            EditorTabState(
              id = UUID.randomUUID().toString(),
              title = node.name,
              pathOrUri = node.pathOrUri,
              isSafUri = node.isSafUri,
              initialContent = content,
              savedContent = content,
              language = lang,
            )
          openTabs.add(tab)
          activeTabIndex = openTabs.lastIndex
          refreshHighlighting(tab, immediate = true)
          if (jumpToLine != null) {
            jumpToLineInTab(tab, jumpToLine)
          }
          if (showFindReplaceBar && findQuery.isNotEmpty()) {
            updateFindMatchesForActiveTab()
          }
          setStatus("Aberto: ${node.name}")
          scheduleSessionSave()
        }
        .onFailure { err -> setStatus("Erro ao abrir ${node.name}: ${err.message}") }
    }
  }

  fun openExternalFileUri(uri: Uri) {
    workspaceManager.persistUriPermission(uri, writeAccess = true)
    val name = workspaceManager.resolveUriDisplayName(uri)
    val node =
      FileNode(
        id = uri.toString(),
        name = name,
        pathOrUri = uri.toString(),
        parentPathOrUri = null,
        isDirectory = false,
        isSafUri = true,
      )
    openFileNode(node)
  }

  fun openExternalFolderUri(uri: Uri) {
    workspaceManager.persistUriPermission(uri, writeAccess = true)
    val name = workspaceManager.resolveUriDisplayName(uri)
    expandedFolderIds.clear()
    workspaceRoot =
      WorkspaceRoot(displayName = name, pathOrUri = uri.toString(), isSafUri = true)
    selectedFileNode = null
    refreshFileTree()
    setStatus("Pasta aberta: $name")
    scheduleSessionSave()
  }

  fun navigateParentDirectory() {
    val parent = workspaceManager.navigateParentLocal(workspaceRoot)
    if (parent != null) {
      expandedFolderIds.clear()
      workspaceRoot = parent
      selectedFileNode = null
      refreshFileTree()
      setStatus("Diretorio: ${parent.pathOrUri}")
      scheduleSessionSave()
    } else {
      setStatus("Ja esta no diretorio raiz acessivel")
    }
  }

  fun enterSelectedDirectory() {
    val selected = selectedFileNode
    if (selected != null && selected.isDirectory && !selected.isSafUri) {
      expandedFolderIds.clear()
      workspaceRoot =
        WorkspaceRoot(
          displayName = selected.name,
          pathOrUri = selected.pathOrUri,
          isSafUri = false,
        )
      selectedFileNode = null
      refreshFileTree()
      setStatus("Diretorio: ${selected.pathOrUri}")
      scheduleSessionSave()
    }
  }

  fun openLocalDefaultWorkspace() {
    expandedFolderIds.clear()
    workspaceRoot = workspaceManager.getLocalWorkspaceRoot()
    selectedFileNode = null
    refreshFileTree()
    setStatus("Workspace local restaurado")
    scheduleSessionSave()
  }

  fun createUntitledTab() {
    val untitledNumber =
      (1..99).firstOrNull { n -> openTabs.none { it.title == "sem_titulo_$n.txt" } } ?: 1
    val title = "sem_titulo_$untitledNumber.txt"
    val tab =
      EditorTabState(
        id = UUID.randomUUID().toString(),
        title = title,
        pathOrUri = null,
        isSafUri = false,
        initialContent = "",
        savedContent = "",
        language = LanguageRegistry.detectFromFileName(title),
      )
    openTabs.add(tab)
    activeTabIndex = openTabs.lastIndex
    refreshHighlighting(tab, immediate = true)
    scheduleSessionSave()
  }

  fun createNewFile(fileName: String, parentDir: FileNode?) {
    viewModelScope.launch {
      workspaceManager
        .createFile(workspaceRoot, parentDir, fileName)
        .onSuccess { node ->
          if (parentDir != null) expandedFolderIds.add(parentDir.id)
          refreshFileTree()
          openFileNode(node)
          setStatus("Arquivo criado: ${node.name}")
        }
        .onFailure { err -> setStatus("Erro: ${err.message}") }
    }
  }

  fun createNewFolder(folderName: String, parentDir: FileNode?) {
    viewModelScope.launch {
      workspaceManager
        .createFolder(workspaceRoot, parentDir, folderName)
        .onSuccess { node ->
          if (parentDir != null) expandedFolderIds.add(parentDir.id)
          refreshFileTree()
          setStatus("Pasta criada: ${node.name}")
        }
        .onFailure { err -> setStatus("Erro: ${err.message}") }
    }
  }

  fun renameNode(node: FileNode, newName: String) {
    viewModelScope.launch {
      workspaceManager
        .renameNode(node, newName)
        .onSuccess { updated ->
          openTabs.forEach { tab ->
            if (tab.pathOrUri == node.pathOrUri) {
              tab.title = updated.name
              tab.pathOrUri = updated.pathOrUri
              tab.language = LanguageRegistry.detectFromFileName(updated.name)
              refreshHighlighting(tab, immediate = true)
            }
          }
          if (selectedFileNode?.id == node.id) {
            selectedFileNode = updated
          }
          refreshFileTree()
          setStatus("Renomeado para: ${updated.name}")
          scheduleSessionSave()
        }
        .onFailure { err -> setStatus("Erro ao renomear: ${err.message}") }
    }
  }

  fun deleteNode(node: FileNode) {
    viewModelScope.launch {
      workspaceManager
        .deleteNode(node)
        .onSuccess {
          val toClose = openTabs.filter { it.pathOrUri == node.pathOrUri }.map { it.id }
          toClose.forEach { forceCloseTab(it) }
          if (selectedFileNode?.id == node.id) selectedFileNode = null
          refreshFileTree()
          setStatus("Excluido: ${node.name}")
        }
        .onFailure { err -> setStatus("Erro ao excluir: ${err.message}") }
    }
  }

  fun selectTab(index: Int) {
    if (index in openTabs.indices) {
      activeTabIndex = index
      dismissCompletions()
      if (showFindReplaceBar && findQuery.isNotEmpty()) {
        updateFindMatchesForActiveTab()
      }
      scheduleSessionSave()
    }
  }

  fun requestCloseTab(tabId: String) {
    val tab = openTabs.firstOrNull { it.id == tabId } ?: return
    if (tab.isDirty) {
      dialogState = IdeDialogState.UnsavedPrompt(UnsavedAction.CloseTab(tabId), tab.title)
    } else {
      forceCloseTab(tabId)
    }
  }

  fun requestCloseAllTabs() {
    val firstDirty = openTabs.firstOrNull { it.isDirty }
    if (firstDirty != null) {
      dialogState = IdeDialogState.UnsavedPrompt(UnsavedAction.CloseAllTabs, firstDirty.title)
    } else {
      openTabs.clear()
      activeTabIndex = -1
      viewModelScope.launch(Dispatchers.IO) { settingsRepository.pruneDrafts(emptySet()) }
      scheduleSessionSave()
    }
  }

  fun requestReloadActiveTab() {
    val tab = activeTab ?: return
    if (tab.pathOrUri == null) {
      setStatus("Arquivo ainda nao foi salvo em disco")
      return
    }
    if (tab.isDirty) {
      dialogState = IdeDialogState.UnsavedPrompt(UnsavedAction.ReloadTab(tab.id), tab.title)
    } else {
      forceReloadTab(tab.id)
    }
  }

  fun confirmUnsavedSaveAndProceed(action: UnsavedAction) {
    dialogState = IdeDialogState.None
    when (action) {
      is UnsavedAction.CloseTab -> {
        val tab = openTabs.firstOrNull { it.id == action.tabId } ?: return
        saveTab(tab) { forceCloseTab(tab.id) }
      }
      is UnsavedAction.CloseAllTabs -> {
        val dirtyTabs = openTabs.filter { it.isDirty }
        viewModelScope.launch {
          var allSaved = true
          for (tab in dirtyTabs) {
            val path = tab.pathOrUri
            if (path == null) {
              allSaved = false
              dialogState = IdeDialogState.SaveAs(tab.id)
              break
            } else {
              val res =
                workspaceManager.writeFileContent(path, tab.isSafUri, tab.textFieldValue.text)
              if (res.isSuccess) {
                tab.markSaved()
                settingsRepository.deleteDraft(tab.id)
              } else {
                allSaved = false
                setStatus("Erro ao salvar ${tab.title}")
                break
              }
            }
          }
          if (allSaved) {
            openTabs.clear()
            activeTabIndex = -1
            scheduleSessionSave()
          }
        }
      }
      is UnsavedAction.ReloadTab -> {
        val tab = openTabs.firstOrNull { it.id == action.tabId } ?: return
        saveTab(tab) { forceReloadTab(tab.id) }
      }
    }
  }

  fun confirmUnsavedDiscardAndProceed(action: UnsavedAction) {
    dialogState = IdeDialogState.None
    when (action) {
      is UnsavedAction.CloseTab -> forceCloseTab(action.tabId)
      is UnsavedAction.CloseAllTabs -> {
        openTabs.clear()
        activeTabIndex = -1
        viewModelScope.launch(Dispatchers.IO) { settingsRepository.pruneDrafts(emptySet()) }
        scheduleSessionSave()
      }
      is UnsavedAction.ReloadTab -> forceReloadTab(action.tabId)
    }
  }

  private fun forceCloseTab(tabId: String) {
    val idx = openTabs.indexOfFirst { it.id == tabId }
    if (idx < 0) return
    lexJobs.remove(tabId)?.cancel()
    openTabs.removeAt(idx)
    activeTabIndex =
      when {
        openTabs.isEmpty() -> -1
        activeTabIndex >= openTabs.size -> openTabs.lastIndex
        idx < activeTabIndex -> activeTabIndex - 1
        else -> activeTabIndex
      }
    viewModelScope.launch(Dispatchers.IO) { settingsRepository.deleteDraft(tabId) }
    scheduleSessionSave()
  }

  private fun forceReloadTab(tabId: String) {
    val tab = openTabs.firstOrNull { it.id == tabId } ?: return
    val path = tab.pathOrUri ?: return
    viewModelScope.launch {
      workspaceManager
        .readFileContent(path, tab.isSafUri)
        .onSuccess { fresh ->
          tab.recordUndoSnapshot(tab.textFieldValue, forceDiscrete = true)
          val previousText = tab.textFieldValue.text
          tab.textFieldValue = TextFieldValue(fresh, TextRange(0))
          tab.markSaved(fresh)
          tab.refreshCursorMetrics(
            previousText = previousText,
            replacedStart = 0,
            replacedEnd = previousText.length,
          )
          refreshHighlighting(tab, immediate = true)
          setStatus("Recarregado: ${tab.title}")
          scheduleSessionSave()
        }
        .onFailure { err -> setStatus("Erro ao recarregar: ${err.message}") }
    }
  }

  fun saveActiveTab() {
    val tab = activeTab ?: return
    saveTab(tab)
  }

  private fun saveTab(tab: EditorTabState, onSaved: (() -> Unit)? = null) {
    val path = tab.pathOrUri
    if (path == null) {
      dialogState = IdeDialogState.SaveAs(tab.id)
      return
    }
    viewModelScope.launch {
      val content = tab.textFieldValue.text
      workspaceManager
        .writeFileContent(path, tab.isSafUri, content)
        .onSuccess {
          tab.markSaved(content)
          withContext(Dispatchers.IO) { settingsRepository.deleteDraft(tab.id) }
          refreshFileTree()
          setStatus("Salvo: ${tab.title}")
          scheduleSessionSave()
          onSaved?.invoke()
        }
        .onFailure { err -> setStatus("Erro ao salvar: ${err.message}") }
    }
  }

  fun saveTabAsLocal(tabId: String, fileName: String) {
    val tab = openTabs.firstOrNull { it.id == tabId } ?: return
    if (workspaceRoot.isSafUri) {
      setStatus("Use 'Salvar como (Sistema)' para pastas externas SAF")
      return
    }
    val cleanName = fileName.trim()
    if (cleanName.isEmpty()) return
    val targetDir =
      selectedFileNode?.let {
        if (it.isDirectory) File(it.pathOrUri) else File(it.pathOrUri).parentFile
      } ?: File(workspaceRoot.pathOrUri)
    val targetFile = File(targetDir, cleanName)
    viewModelScope.launch {
      val content = tab.textFieldValue.text
      workspaceManager
        .writeFileContent(targetFile.absolutePath, false, content)
        .onSuccess {
          tab.title = targetFile.name
          tab.pathOrUri = targetFile.absolutePath
          tab.isSafUri = false
          tab.language = LanguageRegistry.detectFromFileName(targetFile.name)
          tab.markSaved(content)
          withContext(Dispatchers.IO) { settingsRepository.deleteDraft(tab.id) }
          refreshHighlighting(tab, immediate = true)
          refreshFileTree()
          setStatus("Salvo como: ${targetFile.name}")
          scheduleSessionSave()
        }
        .onFailure { err -> setStatus("Erro ao salvar como: ${err.message}") }
    }
  }

  fun saveActiveTabToExternalUri(uri: Uri) {
    val tab = activeTab ?: return
    workspaceManager.persistUriPermission(uri, writeAccess = true)
    val name = workspaceManager.resolveUriDisplayName(uri)
    viewModelScope.launch {
      val content = tab.textFieldValue.text
      workspaceManager
        .writeFileContent(uri.toString(), true, content)
        .onSuccess {
          tab.title = name
          tab.pathOrUri = uri.toString()
          tab.isSafUri = true
          tab.language = LanguageRegistry.detectFromFileName(name)
          tab.markSaved(content)
          withContext(Dispatchers.IO) { settingsRepository.deleteDraft(tab.id) }
          refreshHighlighting(tab, immediate = true)
          setStatus("Salvo em: $name")
          scheduleSessionSave()
        }
        .onFailure { err -> setStatus("Erro ao salvar: ${err.message}") }
    }
  }

  fun onEditorValueChange(newValue: TextFieldValue) {
    val tab = activeTab ?: return
    val oldValue = tab.textFieldValue

    if (newValue.text == oldValue.text) {
      // Pure selection/cursor movement
      tab.textFieldValue = newValue
      tab.refreshCursorMetrics()
      updateCompletions(tab)
      return
    }

    val processed = EditorTextEngine.processTextEdit(oldValue, newValue, tab.language, settings)
    tab.recordUndoSnapshot(oldValue)
    tab.textFieldValue = processed
    tab.isDirty = (processed.text != tab.savedContent)
    tab.refreshCursorMetrics(
      previousText = oldValue.text,
      replacedStart = oldValue.selection.min,
      replacedEnd = oldValue.selection.max,
    )

    // Keep keystrokes on the UI thread lightweight; syntax analysis runs asynchronously.
    refreshHighlighting(tab, immediate = false)
    updateCompletions(tab)
    if (showFindReplaceBar && findQuery.isNotEmpty()) {
      updateFindMatchesForActiveTab()
    }
    scheduleSessionSave(saveDraftTabId = tab.id)
  }

  fun insertSymbol(symbol: String) {
    val tab = activeTab ?: return
    val oldValue = tab.textFieldValue
    val updated = EditorTextEngine.insertSymbolOrWrap(oldValue, symbol, settings.tabSize)
    applyProgrammaticEdit(tab, updated, forceUndo = true)
  }

  fun undo() {
    val tab = activeTab ?: return
    if (tab.undo()) {
      refreshHighlighting(tab, immediate = false)
      dismissCompletions()
      scheduleSessionSave(saveDraftTabId = tab.id)
    }
  }

  fun redo() {
    val tab = activeTab ?: return
    if (tab.redo()) {
      refreshHighlighting(tab, immediate = tab.textFieldValue.text.length <= 40_000)
      dismissCompletions()
      scheduleSessionSave(saveDraftTabId = tab.id)
    }
  }

  fun getSelectedText(): String? {
    val tab = activeTab ?: return null
    val valState = tab.textFieldValue
    val min = valState.selection.min
    val max = valState.selection.max
    return if (min < max) valState.text.substring(min, max) else null
  }

  fun cutSelection(): String? {
    val tab = activeTab ?: return null
    val valState = tab.textFieldValue
    val min = valState.selection.min
    val max = valState.selection.max
    if (min >= max) return null
    val cut = valState.text.substring(min, max)
    val updated = valState.text.removeRange(min, max)
    applyProgrammaticEdit(tab, TextFieldValue(updated, TextRange(min)), forceUndo = true)
    return cut
  }

  fun pasteText(clipboardText: String) {
    val tab = activeTab ?: return
    val valState = tab.textFieldValue
    val min = valState.selection.min.coerceIn(0, valState.text.length)
    val max = valState.selection.max.coerceIn(0, valState.text.length)
    val updated = valState.text.replaceRange(min, max, clipboardText)
    applyProgrammaticEdit(
      tab,
      TextFieldValue(updated, TextRange(min + clipboardText.length)),
      forceUndo = true,
    )
  }

  fun selectAll() {
    val tab = activeTab ?: return
    tab.textFieldValue = tab.textFieldValue.copy(selection = TextRange(0, tab.textFieldValue.text.length))
    tab.refreshCursorMetrics()
  }

  fun selectCurrentLine() {
    val tab = activeTab ?: return
    tab.textFieldValue = EditorTextEngine.selectCurrentLine(tab.textFieldValue)
    tab.refreshCursorMetrics()
  }

  fun selectCurrentWord() {
    val tab = activeTab ?: return
    tab.textFieldValue = EditorTextEngine.selectWordAtCursor(tab.textFieldValue)
    tab.refreshCursorMetrics()
  }

  fun duplicateLine() {
    val tab = activeTab ?: return
    applyProgrammaticEdit(tab, EditorTextEngine.duplicateCurrentLine(tab.textFieldValue), forceUndo = true)
  }

  fun toggleCommentLine() {
    val tab = activeTab ?: return
    applyProgrammaticEdit(
      tab,
      EditorTextEngine.toggleLineComment(tab.textFieldValue, tab.language),
      forceUndo = true,
    )
  }

  fun formatActiveCode() {
    val tab = activeTab ?: return
    val formatted = CodeFormatter.format(tab.textFieldValue.text, tab.language, settings.tabSize)
    if (formatted == tab.textFieldValue.text) {
      setStatus("Codigo ja esta formatado")
      return
    }
    val clampedCursor = tab.textFieldValue.selection.start.coerceIn(0, formatted.length)
    applyProgrammaticEdit(tab, TextFieldValue(formatted, TextRange(clampedCursor)), forceUndo = true)
    setStatus("Codigo formatado (${tab.language.id.displayName})")
  }

  private fun applyProgrammaticEdit(
    tab: EditorTabState,
    newValue: TextFieldValue,
    forceUndo: Boolean,
  ) {
    val oldValue = tab.textFieldValue
    tab.recordUndoSnapshot(oldValue, forceDiscrete = forceUndo)
    tab.textFieldValue = newValue
    tab.isDirty = (newValue.text != tab.savedContent)
    tab.refreshCursorMetrics(
      previousText = oldValue.text,
      replacedStart = 0,
      replacedEnd = oldValue.text.length,
    )
    refreshHighlighting(tab, immediate = false)
    dismissCompletions()
    scheduleSessionSave(saveDraftTabId = tab.id)
  }

  // Autocomplete
  private fun updateCompletions(tab: EditorTabState) {
    completionJob?.cancel()
    val value = tab.textFieldValue
    // Symbol extraction scans the whole document. Disable it for long files so typing
    // never competes with a background indexer on low-memory Android devices.
    if (value.text.length > LARGE_DOCUMENT_THRESHOLD || tab.totalLines > 250) {
      dismissCompletions()
      return
    }
    if (!value.selection.collapsed) {
      dismissCompletions()
      return
    }

    val text = value.text
    val cursor = value.selection.start
    val (prefix, startIdx) = completionEngine.extractIdentifierPrefix(text, cursor)
    if (prefix.length < 2) {
      dismissCompletions()
      return
    }

    val documentUri = tab.pathOrUri ?: tab.id
    val languageId = tab.language.id
    val line = tab.cursorLine - 1
    val character = tab.cursorColumn - 1

    // Symbol extraction scans the document. Debounce it and keep it off the UI thread.
    completionJob = viewModelScope.launch {
      delay(90)
      val response =
        withContext(Dispatchers.Default) {
          completionEngine.provideCompletions(
            LspCompletionRequest(
              documentUri = documentUri,
              languageId = languageId,
              line = line,
              character = character,
              prefix = prefix,
              text = text,
            )
          )
        }

      val currentValue = tab.textFieldValue
      if (
        activeTab?.id != tab.id ||
          tab.language.id != languageId ||
          currentValue.text !== text ||
          currentValue.selection.start != cursor
      ) {
        return@launch
      }

      if (response.items.isEmpty()) {
        showCompletions = false
        completionItems = emptyList()
        selectedCompletionIndex = 0
      } else {
        completionItems = response.items
        selectedCompletionIndex = 0
        completionPrefixStart = startIdx
        showCompletions = true
      }
    }
  }

  fun moveCompletionSelection(delta: Int) {
    if (completionItems.isEmpty()) return
    val size = completionItems.size
    selectedCompletionIndex = ((selectedCompletionIndex + delta) % size + size) % size
  }

  fun applyCompletion(item: CompletionItem? = completionItems.getOrNull(selectedCompletionIndex)) {
    val chosen = item ?: return
    val tab = activeTab ?: return
    val value = tab.textFieldValue
    val start = completionPrefixStart.coerceIn(0, value.text.length)
    val end = value.selection.start.coerceIn(start, value.text.length)
    val updated = value.text.replaceRange(start, end, chosen.insertText)
    val cursorPos =
      if (chosen.insertText.endsWith("()")) start + chosen.insertText.length - 1
      else start + chosen.insertText.length
    applyProgrammaticEdit(tab, TextFieldValue(updated, TextRange(cursorPos)), forceUndo = true)
    dismissCompletions()
  }

  fun dismissCompletions() {
    completionJob?.cancel()
    completionJob = null
    showCompletions = false
    completionItems = emptyList()
    selectedCompletionIndex = 0
  }

  // Find & Replace
  fun openFindBar(withReplace: Boolean) {
    showFindReplaceBar = true
    showReplaceRow = withReplace
    val selected = getSelectedText()
    if (!selected.isNullOrEmpty() && !selected.contains('\n')) {
      findQuery = selected
    }
    updateFindMatchesForActiveTab()
  }

  fun closeFindBar() {
    findJob?.cancel()
    showFindReplaceBar = false
    activeTab?.let {
      it.searchMatches = emptyList()
      it.activeSearchIndex = -1
    }
  }

  fun onFindQueryChange(query: String) {
    findQuery = query
    updateFindMatchesForActiveTab()
  }

  fun onReplaceQueryChange(query: String) {
    replaceQuery = query
  }

  fun toggleFindCaseSensitive() {
    findCaseSensitive = !findCaseSensitive
    updateFindMatchesForActiveTab()
  }

  private fun updateFindMatchesForActiveTab() {
    val tab = activeTab ?: return
    val text = tab.textFieldValue.text
    val query = findQuery
    val caseSensitive = findCaseSensitive
    findJob?.cancel()
    tab.searchMatches = emptyList()
    tab.activeSearchIndex = -1

    if (query.isEmpty()) {
      tab.searchMatches = emptyList()
      tab.activeSearchIndex = -1
      return
    }

    findJob = viewModelScope.launch {
      delay(90)
      val matches = withContext(Dispatchers.Default) {
        EditorTextEngine.findAllOccurrences(text, query, caseSensitive)
      }
      if (
        activeTab?.id == tab.id &&
          tab.textFieldValue.text === text &&
          findQuery == query &&
          findCaseSensitive == caseSensitive
      ) {
        tab.searchMatches = matches
        tab.activeSearchIndex = if (matches.isEmpty()) -1 else 0
        if (matches.isEmpty()) setStatus("Nenhuma ocorrencia encontrada")
      }
    }
  }

  fun findNextOccurrence() {
    val tab = activeTab ?: return
    if (findQuery.isEmpty()) {
      openFindBar(withReplace = false)
      return
    }
    if (tab.searchMatches.isEmpty()) {
      updateFindMatchesForActiveTab()
      return
    }
    val matches = tab.searchMatches
    val nextIdx = (tab.activeSearchIndex + 1) % matches.size
    tab.activeSearchIndex = nextIdx
    val target = matches[nextIdx]
    tab.textFieldValue = tab.textFieldValue.copy(selection = TextRange(target.start, target.end))
    tab.refreshCursorMetrics()
    pendingScrollToOffset = tab.id to target.start
  }

  fun findPreviousOccurrence() {
    val tab = activeTab ?: return
    if (findQuery.isEmpty()) {
      openFindBar(withReplace = false)
      return
    }
    if (tab.searchMatches.isEmpty()) {
      updateFindMatchesForActiveTab()
      return
    }
    val matches = tab.searchMatches
    val prevIdx = if (tab.activeSearchIndex <= 0) matches.lastIndex else tab.activeSearchIndex - 1
    tab.activeSearchIndex = prevIdx
    val target = matches[prevIdx]
    tab.textFieldValue = tab.textFieldValue.copy(selection = TextRange(target.start, target.end))
    tab.refreshCursorMetrics()
    pendingScrollToOffset = tab.id to target.start
  }

  fun replaceCurrentOccurrence() {
    val tab = activeTab ?: return
    val matches = tab.searchMatches
    if (matches.isEmpty() || tab.activeSearchIndex !in matches.indices) return
    val target = matches[tab.activeSearchIndex]
    val updated = tab.textFieldValue.text.replaceRange(target.start, target.end, replaceQuery)
    applyProgrammaticEdit(
      tab,
      TextFieldValue(updated, TextRange(target.start + replaceQuery.length)),
      forceUndo = true,
    )
    updateFindMatchesForActiveTab()
  }

  fun replaceAllOccurrences() {
    val tab = activeTab ?: return
    if (findQuery.isEmpty()) return
    val (updated, count) =
      EditorTextEngine.replaceAllOccurrences(
        tab.textFieldValue.text,
        findQuery,
        replaceQuery,
        findCaseSensitive,
      )
    if (count > 0) {
      val clamped = tab.textFieldValue.selection.start.coerceIn(0, updated.length)
      applyProgrammaticEdit(tab, TextFieldValue(updated, TextRange(clamped)), forceUndo = true)
      updateFindMatchesForActiveTab()
      setStatus("$count ocorrencias substituidas")
    } else {
      setStatus("Nenhuma ocorrencia encontrada")
    }
  }

  fun goToLine(lineNumber: Int) {
    val tab = activeTab ?: return
    jumpToLineInTab(tab, lineNumber)
    dialogState = IdeDialogState.None
  }

  private fun jumpToLineInTab(tab: EditorTabState, lineNumber: Int) {
    val offset = EditorTextEngine.offsetForLine(tab.textFieldValue.text, lineNumber)
    tab.textFieldValue = tab.textFieldValue.copy(selection = TextRange(offset))
    tab.refreshCursorMetrics()
    pendingScrollToOffset = tab.id to offset
  }

  fun consumePendingScroll() {
    pendingScrollToOffset = null
  }

  // Project-wide Search
  fun runProjectSearch(query: String) {
    projectSearchQuery = query
    dialogState = IdeDialogState.None
    if (query.isBlank()) return
    settings = settings.copy(showBottomPanel = true)
    activeBottomTab = BottomPanelTab.PROJECT_SEARCH
    projectSearchJob?.cancel()
    isSearchingProject = true
    val rootSnapshot = workspaceRoot
    projectSearchJob = viewModelScope.launch {
      val results = workspaceManager.searchInWorkspace(rootSnapshot, query)
      if (projectSearchQuery == query && workspaceRoot == rootSnapshot) {
        projectSearchResults = results
        isSearchingProject = false
        setStatus("Busca global: ${results.size} ocorrencias")
      }
    }
  }

  // View Settings
  fun toggleSidebar() {
    settings = settings.copy(showSidebar = !settings.showSidebar)
    scheduleSessionSave()
  }

  fun toggleBottomPanel(preferredTab: BottomPanelTab? = null) {
    val shouldOpen =
      if (preferredTab != null && (!settings.showBottomPanel || activeBottomTab != preferredTab)) true
      else !settings.showBottomPanel

    settings = settings.copy(showBottomPanel = shouldOpen)
    if (shouldOpen) {
      if (preferredTab != null) activeBottomTab = preferredTab
      if (activeBottomTab == BottomPanelTab.TERMINAL) {
        terminalEngine.ensureInitialSession()
      }
    }
    scheduleSessionSave()
  }

  fun selectBottomTab(tab: BottomPanelTab) {
    activeBottomTab = tab
    if (!settings.showBottomPanel) {
      settings = settings.copy(showBottomPanel = true)
    }
    if (tab == BottomPanelTab.TERMINAL) {
      terminalEngine.ensureInitialSession()
    }
    scheduleSessionSave()
  }

  fun adjustFontSize(deltaSp: Int) {
    setFontSize(settings.fontSizeSp + deltaSp)
  }

  fun setFontSize(sizeSp: Int) {
    settings = settings.copy(fontSizeSp = sizeSp.coerceIn(10, 24))
    scheduleSessionSave()
  }

  fun zoomIn() {
    setZoomPercent(settings.zoomPercent + EditorSettings.ZOOM_STEP_PERCENT)
  }

  fun zoomOut() {
    setZoomPercent(settings.zoomPercent - EditorSettings.ZOOM_STEP_PERCENT)
  }

  fun resetZoom() {
    setZoomPercent(EditorSettings.DEFAULT_ZOOM_PERCENT)
  }

  fun setZoomPercent(percent: Int, persist: Boolean = true) {
    val clamped = percent.coerceIn(EditorSettings.MIN_ZOOM_PERCENT, EditorSettings.MAX_ZOOM_PERCENT)
    if (settings.zoomPercent != clamped) {
      settings = settings.copy(zoomPercent = clamped)
      if (persist) {
        setStatus("Zoom: $clamped%")
        scheduleSessionSave()
      }
    }
    showTransientZoomBadge()
  }

  fun onPinchZoomEnd() {
    setStatus("Zoom: ${settings.zoomPercent}%")
    scheduleSessionSave()
    showTransientZoomBadge()
  }

  private fun showTransientZoomBadge() {
    zoomBadgeVisible = true
    zoomBadgeJob?.cancel()
    zoomBadgeJob =
      viewModelScope.launch {
        delay(1200)
        zoomBadgeVisible = false
      }
  }

  fun setThemeMode(mode: AstraThemeMode) {
    if (settings.themeMode == mode) return
    settings = settings.copy(themeMode = mode)
    openTabs.forEach { tab -> refreshHighlighting(tab, immediate = true) }
    setStatus("Tema: ${mode.label}")
    scheduleSessionSave()
  }

  fun cycleThemeMode() {
    val modes = AstraThemeMode.entries
    val next = modes[(modes.indexOf(settings.themeMode) + 1) % modes.size]
    setThemeMode(next)
  }

  fun toggleLineNumbers() {
    settings = settings.copy(showLineNumbers = !settings.showLineNumbers)
    scheduleSessionSave()
  }

  fun toggleWordWrap() {
    settings = settings.copy(wordWrap = !settings.wordWrap)
    scheduleSessionSave()
  }

  // Run & Terminal Actions
  fun executeActiveFile() {
    val tab = activeTab
    if (tab == null) {
      setStatus("Nenhum arquivo aberto para executar")
      return
    }
    settings = settings.copy(showBottomPanel = true)
    activeBottomTab = BottomPanelTab.OUTPUT
    terminalEngine.runFile(
      fileName = tab.title,
      filePath = tab.pathOrUri,
      isSafUri = tab.isSafUri,
      content = tab.textFieldValue.text,
    )
    // Switch to Errors tab if incompatible or failed immediately
    viewModelScope.launch {
      delay(80)
      val exec = executionState.value
      if (!exec.isRunning && exec.errorLines.isNotEmpty() && exec.outputLines.isEmpty()) {
        activeBottomTab = BottomPanelTab.ERRORS
      }
    }
  }

  fun showExecutionOutput() {
    settings = settings.copy(showBottomPanel = true)
    activeBottomTab = BottomPanelTab.OUTPUT
  }

  fun showExecutionErrors() {
    settings = settings.copy(showBottomPanel = true)
    activeBottomTab = BottomPanelTab.ERRORS
  }

  fun stopActiveExecution() {
    terminalEngine.stopExecution()
    setStatus("Execucao interrompida")
  }

  fun openIntegratedTerminal() {
    settings = settings.copy(showBottomPanel = true)
    activeBottomTab = BottomPanelTab.TERMINAL
    terminalEngine.ensureInitialSession()
    scheduleSessionSave()
  }

  fun createNewTerminalSession() {
    settings = settings.copy(showBottomPanel = true)
    activeBottomTab = BottomPanelTab.TERMINAL
    terminalEngine.createSession()
  }

  fun clearActiveTerminal() {
    val id = activeTerminalSessionId.value ?: return
    terminalEngine.clearSession(id)
  }

  fun closeActiveTerminalSession() {
    val id = activeTerminalSessionId.value ?: return
    terminalEngine.closeSession(id)
  }

  fun openDialog(state: IdeDialogState) {
    dialogState = state
  }

  fun closeDialog() {
    dialogState = IdeDialogState.None
  }

  private fun syntaxPaletteForCurrentTheme(): SyntaxPalette =
    when (settings.themeMode) {
      AstraThemeMode.GRAPHITE -> GraphitePalette.syntax
      AstraThemeMode.LIGHT -> LightPalette.syntax
      AstraThemeMode.DARK -> DarkPalette.syntax
    }

  private fun refreshHighlighting(tab: EditorTabState, immediate: Boolean) {
    val text = tab.textFieldValue.text
    val lang = tab.language
    val syntaxPalette = syntaxPaletteForCurrentTheme()
    val previousLines = tab.lexedLines

    // On mobile, laying out and syntax-highlighting a long document on every edit
    // competes with the keyboard and scrolling. Keep long files plain-text and editable.
    if (text.length > LARGE_DOCUMENT_THRESHOLD || tab.totalLines > 250) {
      lexJobs[tab.id]?.cancel()
      tab.lexedLines = emptyList()
      lexJobs[tab.id] =
        viewModelScope.launch {
          delay(180)
          val offsets = withContext(Dispatchers.Default) {
            EditorTextEngine.computeLineStartOffsets(text)
          }
          if (tab.textFieldValue.text === text) {
            tab.applyBackgroundLineIndex(text, offsets)
          }
        }
      return
    }

    // Even opening a file must not lex/build AnnotatedString on the main thread.
    lexJobs[tab.id]?.cancel()
    lexJobs[tab.id] =
      viewModelScope.launch {
        if (!immediate) delay(110)
        val (lexed, annotated) =
          withContext(Dispatchers.Default) {
            val updated = lexer.updateLexedLines(text, lang, previousLines)
            val built: AnnotatedString = lexer.buildAnnotatedString(text, updated, syntaxPalette)
            updated to built
          }
        if (tab.textFieldValue.text === text) {
          tab.lexedLines = lexed
          tab.highlightedText = annotated
          tab.highlightedTextSource = text
        }
      }
  }

  private companion object {
    const val LARGE_DOCUMENT_THRESHOLD = 12_000
  }

  private fun scheduleSessionSave(saveDraftTabId: String? = null) {
    persistSessionJob?.cancel()
    persistSessionJob =
      viewModelScope.launch(Dispatchers.IO) {
        delay(250)
        if (saveDraftTabId != null) {
          openTabs.firstOrNull { it.id == saveDraftTabId }?.let { tab ->
            if (tab.isDirty) settingsRepository.saveDraft(tab.id, tab.textFieldValue.text)
            else settingsRepository.deleteDraft(tab.id)
          }
        }
        persistSessionNow()
      }
  }

  fun persistSessionNow() {
    val snapshot =
      SessionSnapshot(
        settings = settings,
        workspaceRootPath = if (!workspaceRoot.isSafUri) workspaceRoot.pathOrUri else null,
        workspaceSafUri = if (workspaceRoot.isSafUri) workspaceRoot.pathOrUri else null,
        openTabs =
          openTabs.map { tab ->
            if (tab.isDirty) settingsRepository.saveDraft(tab.id, tab.textFieldValue.text)
            TabSnapshot(
              id = tab.id,
              title = tab.title,
              pathOrUri = tab.pathOrUri ?: "",
              isSafUri = tab.isSafUri,
              cursorStart = tab.textFieldValue.selection.start,
              cursorEnd = tab.textFieldValue.selection.end,
              isDirty = tab.isDirty,
              hasDraft = tab.isDirty,
            )
          },
        activeTabId = activeTab?.id,
      )
    settingsRepository.saveSession(snapshot)
  }

  private fun setStatus(msg: String) {
    statusMessage = msg
    statusClearJob?.cancel()
    statusClearJob =
      viewModelScope.launch {
        delay(4500)
        statusMessage = "Pronto"
      }
  }

  override fun onCleared() {
    persistSessionNow()
    terminalEngine.dispose()
    super.onCleared()
  }
}
