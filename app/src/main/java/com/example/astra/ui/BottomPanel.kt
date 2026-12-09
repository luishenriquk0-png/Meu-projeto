package com.example.astra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.astra.files.SearchMatch
import com.example.astra.terminal.ExecutionState
import com.example.astra.terminal.TerminalSessionState
import com.example.astra.terminal.TerminalStreamType
import com.example.ui.theme.AstraTheme
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun BottomPanel(
  activeTab: BottomPanelTab,
  sessions: List<TerminalSessionState>,
  activeSessionId: String?,
  executionState: ExecutionState,
  projectSearchQuery: String,
  projectSearchResults: List<SearchMatch>,
  isSearchingProject: Boolean,
  modifier: Modifier = Modifier,
  onSelectTab: (BottomPanelTab) -> Unit,
  onSelectSession: (String) -> Unit,
  onCreateSession: () -> Unit,
  onCloseSession: (String) -> Unit,
  onClearSession: (String) -> Unit,
  onInterruptSession: (String) -> Unit,
  onExecuteCommand: (String, String) -> Unit,
  onRunActiveFile: () -> Unit,
  onStopExecution: () -> Unit,
  onClearExecution: () -> Unit,
  onOpenSearchMatch: (SearchMatch) -> Unit,
  onHidePanel: () -> Unit,
) {
  val palette = AstraTheme.palette

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .background(palette.terminalBg)
        .testTag("bottom_panel")
  ) {
    HorizontalDivider(thickness = 1.dp, color = palette.borderStrong)

    Row(
      modifier =
        Modifier.fillMaxWidth()
          .height(26.dp)
          .background(palette.chromeBg)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      val tabShape = RoundedCornerShape(AstraTheme.ControlRadius)
      BottomPanelTab.entries.forEach { tab ->
        val selected = tab == activeTab
        val badge =
          when (tab) {
            BottomPanelTab.ERRORS ->
              if (executionState.errorLines.isNotEmpty()) " (${executionState.errorLines.size})" else ""
            BottomPanelTab.PROJECT_SEARCH ->
              if (projectSearchResults.isNotEmpty()) " (${projectSearchResults.size})" else ""
            else -> ""
          }
        Box(
          modifier =
            Modifier.height(20.dp)
              .clip(tabShape)
              .background(if (selected) palette.terminalBg else palette.chromeBg)
              .border(1.dp, if (selected) palette.accent else palette.border, tabShape)
              .clickable { onSelectTab(tab) }
              .padding(horizontal = 7.dp)
              .testTag("bottom_tab_${tab.name.lowercase()}"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = tab.label + badge,
            color = if (selected) palette.textPrimary else palette.textSecondary,
            fontFamily = InterFontFamily,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            fontSize = 10.sp,
          )
        }
      }

      Spacer(modifier = Modifier.weight(1f, fill = false))

      if (activeTab == BottomPanelTab.TERMINAL) {
        PanelActionBtn("Nova", "term_new_session", onCreateSession)
        activeSessionId?.let { id ->
          PanelActionBtn("Limpar", "term_clear") { onClearSession(id) }
          PanelActionBtn("Parar", "term_interrupt") { onInterruptSession(id) }
          PanelActionBtn("Fechar", "term_close") { onCloseSession(id) }
        }
      } else if (activeTab == BottomPanelTab.OUTPUT || activeTab == BottomPanelTab.ERRORS) {
        PanelActionBtn("Executar", "run_exec_btn", onRunActiveFile)
        if (executionState.isRunning) {
          PanelActionBtn("Parar", "run_stop_btn", onStopExecution)
        }
        PanelActionBtn("Limpar", "run_clear_btn", onClearExecution)
      }

      PanelActionBtn("Ocultar", "bottom_hide_btn", onHidePanel)
    }

    HorizontalDivider(thickness = 1.dp, color = palette.border)

    when (activeTab) {
      BottomPanelTab.TERMINAL ->
        TerminalView(
          sessions = sessions,
          activeSessionId = activeSessionId,
          onSelectSession = onSelectSession,
          onExecuteCommand = onExecuteCommand,
        )
      BottomPanelTab.OUTPUT ->
        ExecutionOutputView(
          title = executionState.targetFileName ?: "Sem arquivo",
          lines = executionState.outputLines,
          isError = false,
          isRunning = executionState.isRunning,
          exitCode = executionState.exitCode,
        )
      BottomPanelTab.ERRORS ->
        ExecutionOutputView(
          title = executionState.targetFileName ?: "Sem arquivo",
          lines = executionState.errorLines,
          isError = true,
          isRunning = executionState.isRunning,
          exitCode = executionState.exitCode,
        )
      BottomPanelTab.PROJECT_SEARCH ->
        ProjectSearchResultsView(
          query = projectSearchQuery,
          results = projectSearchResults,
          isSearching = isSearchingProject,
          onOpenMatch = onOpenSearchMatch,
        )
    }
  }
}

@Composable
private fun TerminalView(
  sessions: List<TerminalSessionState>,
  activeSessionId: String?,
  onSelectSession: (String) -> Unit,
  onExecuteCommand: (String, String) -> Unit,
) {
  val palette = AstraTheme.palette
  val activeSession = sessions.firstOrNull { it.id == activeSessionId } ?: sessions.lastOrNull()

  Column(modifier = Modifier.fillMaxSize()) {
    if (sessions.size > 1 || activeSession != null) {
      LazyRow(
        modifier =
          Modifier.fillMaxWidth()
            .height(21.dp)
            .background(palette.panelBg)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        items(sessions, key = { it.id }) { s ->
          val isCur = s.id == activeSession?.id
          Text(
            text = if (s.isRunning) "${s.title}*" else s.title,
            color = if (isCur) palette.accent else palette.textMuted,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            modifier =
              Modifier.clip(RoundedCornerShape(3.dp))
                .clickable { onSelectSession(s.id) }
                .padding(horizontal = 4.dp, vertical = 1.dp)
                .testTag("terminal_session_${s.title}"),
          )
        }
        activeSession?.let { s ->
          item {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = s.workingDirectory,
              color = palette.textMuted,
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 9.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
      HorizontalDivider(thickness = 1.dp, color = palette.border)
    }

    if (activeSession == null) {
      Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
          text = "Sem sessao ativa.",
          color = palette.textMuted,
          fontFamily = InterFontFamily,
          fontSize = 11.sp,
        )
      }
      return
    }

    val listState = rememberLazyListState()
    LaunchedEffect(activeSession.lines.size) {
      if (activeSession.lines.isNotEmpty()) {
        listState.scrollToItem(activeSession.lines.lastIndex)
      }
    }

    LazyColumn(
      state = listState,
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .padding(horizontal = 8.dp, vertical = 4.dp)
          .testTag("terminal_output_list"),
    ) {
      items(activeSession.lines, key = { it.id }) { line ->
        val color =
          when (line.streamType) {
            TerminalStreamType.COMMAND -> palette.accent
            TerminalStreamType.STDOUT -> palette.textPrimary
            TerminalStreamType.STDERR -> palette.errorText
            TerminalStreamType.INFO -> palette.textMuted
          }
        Text(
          text = line.text,
          color = color,
          fontFamily = JetBrainsMonoFontFamily,
          fontSize = 11.sp,
          lineHeight = 15.sp,
        )
      }
    }

    HorizontalDivider(thickness = 1.dp, color = palette.border)

    var commandText by remember(activeSession.id) { mutableStateOf("") }
    var historyCursor by remember(activeSession.id) { mutableIntStateOf(-1) }

    val submitCommand = {
      val trimmed = commandText.trim()
      if (trimmed.isNotEmpty()) {
        onExecuteCommand(activeSession.id, trimmed)
        commandText = ""
        historyCursor = -1
      }
    }

    Row(
      modifier =
        Modifier.fillMaxWidth()
          .height(29.dp)
          .background(palette.panelBg)
          .padding(horizontal = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = "$",
        color = palette.accent,
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 11.sp,
      )
      Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
        if (commandText.isEmpty()) {
          Text(
            text = "Comando sh",
            color = palette.textMuted,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        BasicTextField(
          value = commandText,
          onValueChange = { commandText = it },
          singleLine = true,
          textStyle =
            TextStyle(
              fontFamily = JetBrainsMonoFontFamily,
              fontSize = 11.sp,
              color = palette.textPrimary,
            ),
          cursorBrush = SolidColor(palette.cursorColor),
          keyboardOptions =
            KeyboardOptions(
              capitalization = KeyboardCapitalization.None,
              autoCorrectEnabled = false,
              imeAction = ImeAction.Send,
            ),
          keyboardActions = KeyboardActions(onSend = { submitCommand() }),
          modifier = Modifier.fillMaxWidth().testTag("terminal_command_input"),
        )
      }

      PanelActionBtn("Ant", "term_hist_up") {
        val hist = activeSession.commandHistory
        if (hist.isNotEmpty()) {
          historyCursor =
            if (historyCursor < 0) hist.lastIndex else (historyCursor - 1).coerceAtLeast(0)
          commandText = hist[historyCursor]
        }
      }
      PanelActionBtn("Prox", "term_hist_down") {
        val hist = activeSession.commandHistory
        if (historyCursor >= 0) {
          if (historyCursor + 1 < hist.size) {
            historyCursor++
            commandText = hist[historyCursor]
          } else {
            historyCursor = -1
            commandText = ""
          }
        }
      }
      PanelActionBtn("Exec", "term_exec_btn") { submitCommand() }
    }
  }
}

@Composable
private fun ExecutionOutputView(
  title: String,
  lines: List<String>,
  isError: Boolean,
  isRunning: Boolean,
  exitCode: Int?,
) {
  val palette = AstraTheme.palette
  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .height(21.dp)
          .background(palette.panelBg)
          .padding(horizontal = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text =
          buildString {
            append(title)
            if (isRunning) append(" [executando]")
            else if (exitCode != null) append(" [codigo $exitCode]")
          },
        color = palette.textSecondary,
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 10.sp,
      )
    }
    HorizontalDivider(thickness = 1.dp, color = palette.border)
    if (lines.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize().padding(10.dp)) {
        Text(
          text = if (isError) "Sem erros." else "Sem saida.",
          color = palette.textMuted,
          fontFamily = JetBrainsMonoFontFamily,
          fontSize = 11.sp,
        )
      }
    } else {
      LazyColumn(
        modifier =
          Modifier.fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(if (isError) "execution_errors_list" else "execution_output_list"),
      ) {
        items(lines) { line ->
          Text(
            text = line,
            color = if (isError) palette.errorText else palette.textPrimary,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            lineHeight = 15.sp,
          )
        }
      }
    }
  }
}

@Composable
private fun ProjectSearchResultsView(
  query: String,
  results: List<SearchMatch>,
  isSearching: Boolean,
  onOpenMatch: (SearchMatch) -> Unit,
) {
  val palette = AstraTheme.palette
  Column(modifier = Modifier.fillMaxSize()) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .height(21.dp)
          .background(palette.panelBg)
          .padding(horizontal = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text =
          when {
            isSearching -> "Pesquisando '$query'..."
            query.isEmpty() -> "Nenhuma busca executada"
            else -> "'$query': ${results.size} ocorrencias"
          },
        color = palette.textSecondary,
        fontFamily = InterFontFamily,
        fontSize = 10.sp,
      )
    }
    HorizontalDivider(thickness = 1.dp, color = palette.border)
    LazyColumn(
      modifier = Modifier.fillMaxSize().testTag("project_search_results"),
    ) {
      items(results) { match ->
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clickable { onOpenMatch(match) }
              .padding(horizontal = 8.dp, vertical = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${match.fileNode.name}:${match.lineNumber}  ",
            color = palette.accent,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
          )
          Text(
            text = match.linePreview,
            color = palette.textPrimary,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        HorizontalDivider(thickness = 1.dp, color = palette.border.copy(alpha = 0.4f))
      }
    }
  }
}

@Composable
private fun PanelActionBtn(
  label: String,
  tag: String,
  onClick: () -> Unit,
) {
  val palette = AstraTheme.palette
  val shape = RoundedCornerShape(AstraTheme.ControlRadius)
  Box(
    modifier =
      Modifier.height(20.dp)
        .clip(shape)
        .background(palette.surfaceElevated)
        .border(1.dp, palette.border, shape)
        .clickable(onClick = onClick)
        .padding(horizontal = 6.dp)
        .testTag(tag),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      color = palette.textPrimary,
      fontFamily = InterFontFamily,
      fontSize = 10.sp,
    )
  }
}
