package com.example.astra.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.AstraEditorTheme
import com.example.ui.theme.AstraTheme

@Composable
fun AstraIdeScreen(viewModel: AstraEditorViewModel) {
  val settings = viewModel.settings
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current

  val terminalSessions by viewModel.terminalSessions.collectAsState()
  val activeTerminalSessionId by viewModel.activeTerminalSessionId.collectAsState()
  val executionState by viewModel.executionState.collectAsState()

  // Persist open tabs & drafts whenever app moves to background
  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
        viewModel.persistSessionNow()
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  // Android SAF launchers (zero broad storage permissions required)
  val openFileLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) viewModel.openExternalFileUri(uri)
    }

  val openFolderLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) viewModel.openExternalFolderUri(uri)
    }

  val saveAsExternalLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
      if (uri != null) viewModel.saveActiveTabToExternalUri(uri)
    }

  // Back button closes dialogs / find bar / autocomplete before exiting
  BackHandler(
    enabled =
      viewModel.dialogState != IdeDialogState.None ||
        viewModel.showCompletions ||
        viewModel.showFindReplaceBar
  ) {
    when {
      viewModel.dialogState != IdeDialogState.None -> viewModel.closeDialog()
      viewModel.showCompletions -> viewModel.dismissCompletions()
      viewModel.showFindReplaceBar -> viewModel.closeFindBar()
    }
  }

  val clipboard =
    context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

  AstraEditorTheme(themeMode = settings.themeMode) {
    val palette = AstraTheme.palette
    val activeTab = viewModel.activeTab

    Column(
      modifier =
        Modifier.fillMaxSize()
          .background(palette.chromeBg)
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .imePadding()
          .onPreviewKeyEvent { event ->
            if (event.type == KeyEventType.KeyDown && event.isCtrlPressed) {
              when (event.key) {
                Key.Equals,
                Key.Plus,
                Key.NumPadAdd -> {
                  viewModel.zoomIn()
                  true
                }
                Key.Minus,
                Key.NumPadSubtract -> {
                  viewModel.zoomOut()
                  true
                }
                Key.Zero,
                Key.NumPad0 -> {
                  viewModel.resetZoom()
                  true
                }
                Key.S -> {
                  viewModel.saveActiveTab()
                  true
                }
                Key.F -> {
                  viewModel.openFindBar(withReplace = false)
                  true
                }
                Key.H -> {
                  viewModel.openFindBar(withReplace = true)
                  true
                }
                Key.Z -> {
                  if (event.isShiftPressed) viewModel.redo() else viewModel.undo()
                  true
                }
                Key.Y -> {
                  viewModel.redo()
                  true
                }
                else -> false
              }
            } else {
              false
            }
          }
    ) {
      TopMenuBar(
        openFileName = activeTab?.title,
        isDirty = activeTab?.isDirty == true,
        sidebarVisible = settings.showSidebar,
        bottomPanelVisible = settings.showBottomPanel,
        showLineNumbers = settings.showLineNumbers,
        wordWrap = settings.wordWrap,
        zoomPercent = settings.zoomPercent,
        currentTheme = settings.themeMode,
        isRunningExecution = executionState.isRunning,
        canUndo = activeTab?.canUndo == true,
        canRedo = activeTab?.canRedo == true,
        onToggleSidebar = viewModel::toggleSidebar,
        onToggleTerminal = { viewModel.toggleBottomPanel(BottomPanelTab.TERMINAL) },
        onNewFile = {
          val dir = viewModel.selectedFileNode?.takeIf { it.isDirectory }
          viewModel.openDialog(IdeDialogState.NewFile(dir))
        },
        onNewUntitledTab = viewModel::createUntitledTab,
        onOpenExternalFile = { openFileLauncher.launch(arrayOf("*/*")) },
        onOpenExternalFolder = { openFolderLauncher.launch(null) },
        onResetDefaultWorkspace = viewModel::openLocalDefaultWorkspace,
        onSave = viewModel::saveActiveTab,
        onSaveAsLocal = {
          activeTab?.let { viewModel.openDialog(IdeDialogState.SaveAs(it.id)) }
        },
        onSaveAsExternal = {
          saveAsExternalLauncher.launch(activeTab?.title ?: "codigo.txt")
        },
        onReloadFile = viewModel::requestReloadActiveTab,
        onCloseFile = { activeTab?.let { viewModel.requestCloseTab(it.id) } },
        onCloseAllFiles = viewModel::requestCloseAllTabs,
        onUndo = viewModel::undo,
        onRedo = viewModel::redo,
        onCut = {
          viewModel.cutSelection()?.let { cutText ->
            clipboard?.setPrimaryClip(ClipData.newPlainText("astra_code", cutText))
          }
        },
        onCopy = {
          viewModel.getSelectedText()?.let { selected ->
            clipboard?.setPrimaryClip(ClipData.newPlainText("astra_code", selected))
          }
        },
        onPaste = {
          val clip = clipboard?.primaryClip
          if (clip != null && clip.itemCount > 0) {
            val txt = clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
            if (txt.isNotEmpty()) viewModel.pasteText(txt)
          }
        },
        onSelectAll = viewModel::selectAll,
        onOpenFind = { viewModel.openFindBar(withReplace = false) },
        onOpenReplace = { viewModel.openFindBar(withReplace = true) },
        onFormatCode = viewModel::formatActiveCode,
        onZoomIn = viewModel::zoomIn,
        onZoomOut = viewModel::zoomOut,
        onResetZoom = viewModel::resetZoom,
        onOpenZoomDialog = { viewModel.openDialog(IdeDialogState.ZoomPicker) },
        onIncreaseFont = { viewModel.adjustFontSize(1) },
        onDecreaseFont = { viewModel.adjustFontSize(-1) },
        onOpenFontSizeDialog = { viewModel.openDialog(IdeDialogState.FontSizePicker) },
        onSelectTheme = viewModel::setThemeMode,
        onToggleLineNumbers = viewModel::toggleLineNumbers,
        onToggleWordWrap = viewModel::toggleWordWrap,
        onOpenProjectSearch = { viewModel.openDialog(IdeDialogState.ProjectSearch) },
        onFindNext = viewModel::findNextOccurrence,
        onFindPrev = viewModel::findPreviousOccurrence,
        onOpenGoToLine = { viewModel.openDialog(IdeDialogState.GoToLine) },
        onSelectLine = viewModel::selectCurrentLine,
        onSelectWord = viewModel::selectCurrentWord,
        onDuplicateLine = viewModel::duplicateLine,
        onToggleComment = viewModel::toggleCommentLine,
        onExecuteFile = viewModel::executeActiveFile,
        onShowOutput = viewModel::showExecutionOutput,
        onShowErrors = viewModel::showExecutionErrors,
        onStopExecution = viewModel::stopActiveExecution,
        onOpenTerminal = viewModel::openIntegratedTerminal,
        onNewTerminalSession = viewModel::createNewTerminalSession,
        onClearTerminal = viewModel::clearActiveTerminal,
        onCloseTerminalSession = viewModel::closeActiveTerminalSession,
        onOpenHelp = { topic -> viewModel.openDialog(IdeDialogState.HelpInfo(topic)) },
      )

      // Main Workspace Area: Sidebar + Editor + Optional Bottom Panel
      BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
        val totalHeight = maxHeight
        val isWide = maxWidth >= 600.dp
        val sidebarWidth = if (isWide) 230.dp else (maxWidth * 0.44f).coerceIn(155.dp, 200.dp)
        val bottomPanelHeight =
          if (settings.showBottomPanel) (totalHeight * 0.34f).coerceIn(150.dp, 260.dp) else 0.dp

        Column(modifier = Modifier.fillMaxSize()) {
          Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (settings.showSidebar) {
              FileExplorerPane(
                workspaceRoot = viewModel.workspaceRoot,
                hasActiveWorkspace = true,
                nodes = viewModel.fileTreeNodes,
                selectedNode = viewModel.selectedFileNode,
                activeFilePathOrUri = activeTab?.pathOrUri,
                modifier = Modifier.width(sidebarWidth).fillMaxHeight(),
                onNodeClick = viewModel::onFileNodeClicked,
                onNewFile = {
                  val dir = viewModel.selectedFileNode?.takeIf { it.isDirectory }
                  viewModel.openDialog(IdeDialogState.NewFile(dir))
                },
                onNewFolder = {
                  val dir = viewModel.selectedFileNode?.takeIf { it.isDirectory }
                  viewModel.openDialog(IdeDialogState.NewFolder(dir))
                },
                onRenameSelected = {
                  viewModel.selectedFileNode?.let {
                    viewModel.openDialog(IdeDialogState.RenameNode(it))
                  }
                },
                onDeleteSelected = {
                  viewModel.selectedFileNode?.let {
                    viewModel.openDialog(IdeDialogState.DeleteNode(it))
                  }
                },
                onNavigateUp = viewModel::navigateParentDirectory,
                onOpenExternalFolder = { openFolderLauncher.launch(null) },
                onCollapse = viewModel::toggleSidebar,
              )
              VerticalDivider(thickness = 1.dp, color = palette.border)
            }

            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
              if (viewModel.openTabs.isNotEmpty()) {
                TabStrip(
                  tabs = viewModel.openTabs,
                  activeTabIndex = viewModel.activeTabIndex,
                  onSelectTab = viewModel::selectTab,
                  onCloseTab = viewModel::requestCloseTab,
                  onNewUntitledTab = viewModel::createUntitledTab,
                )
              }

              CodeEditorPane(
                tab = activeTab,
                settings = settings,
                zoomBadgeVisible = viewModel.zoomBadgeVisible,
                showFindReplaceBar = viewModel.showFindReplaceBar,
                showReplaceRow = viewModel.showReplaceRow,
                findQuery = viewModel.findQuery,
                replaceQuery = viewModel.replaceQuery,
                findCaseSensitive = viewModel.findCaseSensitive,
                completionItems = viewModel.completionItems,
                selectedCompletionIndex = viewModel.selectedCompletionIndex,
                showCompletions = viewModel.showCompletions,
                pendingScrollToOffset = viewModel.pendingScrollToOffset,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onValueChange = viewModel::onEditorValueChange,
                onInsertSymbol = viewModel::insertSymbol,
                onPinchZoomChange = viewModel::setZoomPercent,
                onPinchZoomEnd = viewModel::onPinchZoomEnd,
                onFindQueryChange = viewModel::onFindQueryChange,
                onReplaceQueryChange = viewModel::onReplaceQueryChange,
                onToggleFindCase = viewModel::toggleFindCaseSensitive,
                onFindNext = viewModel::findNextOccurrence,
                onFindPrev = viewModel::findPreviousOccurrence,
                onToggleReplaceRow = {
                  viewModel.openFindBar(withReplace = !viewModel.showReplaceRow)
                },
                onReplaceCurrent = viewModel::replaceCurrentOccurrence,
                onReplaceAll = viewModel::replaceAllOccurrences,
                onCloseFindBar = viewModel::closeFindBar,
                onApplyCompletion = viewModel::applyCompletion,
                onMoveCompletion = viewModel::moveCompletionSelection,
                onDismissCompletions = viewModel::dismissCompletions,
                onConsumePendingScroll = viewModel::consumePendingScroll,
                onNewUntitledTab = viewModel::createUntitledTab,
              )
            }
          }

          if (settings.showBottomPanel) {
            BottomPanel(
              activeTab = viewModel.activeBottomTab,
              sessions = terminalSessions,
              activeSessionId = activeTerminalSessionId,
              executionState = executionState,
              projectSearchQuery = viewModel.projectSearchQuery,
              projectSearchResults = viewModel.projectSearchResults,
              isSearchingProject = viewModel.isSearchingProject,
              modifier = Modifier.height(bottomPanelHeight).fillMaxWidth(),
              onSelectTab = viewModel::selectBottomTab,
              onSelectSession = viewModel.terminalEngine::selectSession,
              onCreateSession = viewModel::createNewTerminalSession,
              onCloseSession = viewModel.terminalEngine::closeSession,
              onClearSession = viewModel.terminalEngine::clearSession,
              onInterruptSession = viewModel.terminalEngine::interruptSession,
              onExecuteCommand = viewModel.terminalEngine::executeCommand,
              onRunActiveFile = viewModel::executeActiveFile,
              onStopExecution = viewModel::stopActiveExecution,
              onClearExecution = viewModel.terminalEngine::clearExecutionOutput,
              onOpenSearchMatch = { match ->
                viewModel.openFileNode(match.fileNode, jumpToLine = match.lineNumber)
              },
              onHidePanel = { viewModel.toggleBottomPanel(null) },
            )
          }
        }
      }

      StatusBar(
        cursorLine = activeTab?.cursorLine ?: 1,
        cursorColumn = activeTab?.cursorColumn ?: 1,
        selectionLength = activeTab?.selectionLength ?: 0,
        totalLines = activeTab?.totalLines ?: 0,
        languageName = activeTab?.language?.id?.displayName ?: "-",
        fontSizeSp = settings.fontSizeSp,
        zoomPercent = settings.zoomPercent,
        themeMode = settings.themeMode,
        statusMessage = viewModel.statusMessage,
        onClickZoom = { viewModel.openDialog(IdeDialogState.ZoomPicker) },
      )
    }

    IdeDialogs(
      dialogState = viewModel.dialogState,
      currentFontSizeSp = settings.fontSizeSp,
      currentZoomPercent = settings.zoomPercent,
      initialProjectQuery = viewModel.projectSearchQuery,
      onDismiss = viewModel::closeDialog,
      onCreateFile = viewModel::createNewFile,
      onCreateFolder = viewModel::createNewFolder,
      onRenameNode = viewModel::renameNode,
      onDeleteNode = viewModel::deleteNode,
      onSaveAsLocal = viewModel::saveTabAsLocal,
      onUnsavedSave = viewModel::confirmUnsavedSaveAndProceed,
      onUnsavedDiscard = viewModel::confirmUnsavedDiscardAndProceed,
      onGoToLine = viewModel::goToLine,
      onProjectSearch = viewModel::runProjectSearch,
      onSelectFontSize = viewModel::setFontSize,
      onZoomIn = viewModel::zoomIn,
      onZoomOut = viewModel::zoomOut,
      onResetZoom = viewModel::resetZoom,
      onSelectZoomPercent = { pct -> viewModel.setZoomPercent(pct, persist = true) },
    )
  }
}
