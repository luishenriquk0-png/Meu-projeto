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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AstraTheme
import com.example.ui.theme.AstraThemeMode
import com.example.ui.theme.InterFontFamily

private enum class TopMenuCategory(val label: String, val tag: String) {
  FILE("Arquivo", "menu_file"),
  EDIT("Editar", "menu_edit"),
  VIEW("Exibir", "menu_view"),
  SEARCH("Pesquisar", "menu_search"),
  SELECT("Selecionar", "menu_select"),
  RUN("Executar", "menu_run"),
  TERMINAL("Terminal", "menu_terminal"),
  HELP("Ajuda", "menu_help"),
}

@Composable
fun TopMenuBar(
  openFileName: String?,
  isDirty: Boolean,
  sidebarVisible: Boolean,
  bottomPanelVisible: Boolean,
  showLineNumbers: Boolean,
  wordWrap: Boolean,
  zoomPercent: Int,
  currentTheme: AstraThemeMode,
  isRunningExecution: Boolean,
  canUndo: Boolean,
  canRedo: Boolean,
  onToggleSidebar: () -> Unit,
  onToggleTerminal: () -> Unit,
  onNewFile: () -> Unit,
  onNewUntitledTab: () -> Unit,
  onOpenExternalFile: () -> Unit,
  onOpenExternalFolder: () -> Unit,
  onResetDefaultWorkspace: () -> Unit,
  onSave: () -> Unit,
  onSaveAsLocal: () -> Unit,
  onSaveAsExternal: () -> Unit,
  onReloadFile: () -> Unit,
  onCloseFile: () -> Unit,
  onCloseAllFiles: () -> Unit,
  onUndo: () -> Unit,
  onRedo: () -> Unit,
  onCut: () -> Unit,
  onCopy: () -> Unit,
  onPaste: () -> Unit,
  onSelectAll: () -> Unit,
  onOpenFind: () -> Unit,
  onOpenReplace: () -> Unit,
  onFormatCode: () -> Unit,
  onZoomIn: () -> Unit,
  onZoomOut: () -> Unit,
  onResetZoom: () -> Unit,
  onOpenZoomDialog: () -> Unit,
  onIncreaseFont: () -> Unit,
  onDecreaseFont: () -> Unit,
  onOpenFontSizeDialog: () -> Unit,
  onSelectTheme: (AstraThemeMode) -> Unit,
  onToggleLineNumbers: () -> Unit,
  onToggleWordWrap: () -> Unit,
  onOpenProjectSearch: () -> Unit,
  onFindNext: () -> Unit,
  onFindPrev: () -> Unit,
  onOpenGoToLine: () -> Unit,
  onSelectLine: () -> Unit,
  onSelectWord: () -> Unit,
  onDuplicateLine: () -> Unit,
  onToggleComment: () -> Unit,
  onExecuteFile: () -> Unit,
  onShowOutput: () -> Unit,
  onShowErrors: () -> Unit,
  onStopExecution: () -> Unit,
  onOpenTerminal: () -> Unit,
  onNewTerminalSession: () -> Unit,
  onClearTerminal: () -> Unit,
  onCloseTerminalSession: () -> Unit,
  onOpenHelp: (HelpTopic) -> Unit,
) {
  val palette = AstraTheme.palette
  var expandedMenu by remember { mutableStateOf<TopMenuCategory?>(null) }

  Column(
    modifier =
      Modifier.fillMaxWidth()
        .background(palette.chromeBg)
  ) {
    // Title & active file status strip
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .height(28.dp)
          .padding(horizontal = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "ASTRA EDITOR",
        color = palette.textPrimary,
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 0.6.sp,
      )
      Text(
        text = "  |  ",
        color = palette.textMuted,
        fontSize = 11.sp,
      )
      Text(
        text = openFileName ?: "Sem arquivo aberto",
        color = palette.textSecondary,
        fontFamily = InterFontFamily,
        fontSize = 11.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      if (openFileName != null) {
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = if (isDirty) "Modificado" else "Salvo",
          color = if (isDirty) palette.modifiedIndicator else palette.savedIndicator,
          fontFamily = InterFontFamily,
          fontWeight = FontWeight.Medium,
          fontSize = 10.sp,
          modifier =
            Modifier.border(
                1.dp,
                if (isDirty) palette.modifiedIndicator.copy(alpha = 0.5f)
                else palette.savedIndicator.copy(alpha = 0.5f),
              )
              .padding(horizontal = 5.dp, vertical = 1.dp)
              .testTag("file_state_badge"),
        )
      }
      Spacer(modifier = Modifier.width(6.dp))
      CompactHeaderToggle(
        label = if (sidebarVisible) "Arquivos*" else "Arquivos",
        active = sidebarVisible,
        tag = "toggle_sidebar_button",
        onClick = onToggleSidebar,
      )
      Spacer(modifier = Modifier.width(4.dp))
      CompactHeaderToggle(
        label = if (bottomPanelVisible) "Terminal*" else "Terminal",
        active = bottomPanelVisible,
        tag = "toggle_terminal_button",
        onClick = onToggleTerminal,
      )
    }

    HorizontalDivider(thickness = 1.dp, color = palette.border)

    // Horizontal Menu Bar (text-only)
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .height(30.dp)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      TopMenuCategory.entries.forEach { category ->
        Box {
          Box(
            modifier =
              Modifier.height(26.dp)
                .background(
                  if (expandedMenu == category) palette.menuHoverBg else palette.chromeBg
                )
                .clickable { expandedMenu = category }
                .padding(horizontal = 8.dp)
                .testTag(category.tag),
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = category.label,
              color = palette.textPrimary,
              fontFamily = InterFontFamily,
              fontSize = 11.sp,
            )
          }

          DropdownMenu(
            expanded = expandedMenu == category,
            onDismissRequest = { expandedMenu = null },
            modifier =
              Modifier.background(palette.surfaceElevated)
                .border(1.dp, palette.borderStrong),
          ) {
            when (category) {
              TopMenuCategory.FILE -> {
                IdeMenuItem("Novo arquivo (workspace)") {
                  expandedMenu = null
                  onNewFile()
                }
                IdeMenuItem("Nova aba em branco") {
                  expandedMenu = null
                  onNewUntitledTab()
                }
                IdeMenuItem("Abrir arquivo...") {
                  expandedMenu = null
                  onOpenExternalFile()
                }
                IdeMenuItem("Abrir pasta...") {
                  expandedMenu = null
                  onOpenExternalFolder()
                }
                IdeMenuItem("Abrir workspace padrao") {
                  expandedMenu = null
                  onResetDefaultWorkspace()
                }
                HorizontalDivider(color = palette.border)
                IdeMenuItem("Salvar", enabled = openFileName != null) {
                  expandedMenu = null
                  onSave()
                }
                IdeMenuItem("Salvar como (workspace)...", enabled = openFileName != null) {
                  expandedMenu = null
                  onSaveAsLocal()
                }
                IdeMenuItem("Salvar como (sistema)...", enabled = openFileName != null) {
                  expandedMenu = null
                  onSaveAsExternal()
                }
                IdeMenuItem("Recarregar arquivo", enabled = openFileName != null) {
                  expandedMenu = null
                  onReloadFile()
                }
                HorizontalDivider(color = palette.border)
                IdeMenuItem("Fechar arquivo", enabled = openFileName != null) {
                  expandedMenu = null
                  onCloseFile()
                }
                IdeMenuItem("Fechar todos", enabled = openFileName != null) {
                  expandedMenu = null
                  onCloseAllFiles()
                }
              }

              TopMenuCategory.EDIT -> {
                IdeMenuItem("Desfazer", enabled = canUndo) {
                  expandedMenu = null
                  onUndo()
                }
                IdeMenuItem("Refazer", enabled = canRedo) {
                  expandedMenu = null
                  onRedo()
                }
                HorizontalDivider(color = palette.border)
                IdeMenuItem("Recortar", enabled = openFileName != null) {
                  expandedMenu = null
                  onCut()
                }
                IdeMenuItem("Copiar", enabled = openFileName != null) {
                  expandedMenu = null
                  onCopy()
                }
                IdeMenuItem("Colar", enabled = openFileName != null) {
                  expandedMenu = null
                  onPaste()
                }
                IdeMenuItem("Selecionar tudo", enabled = openFileName != null) {
                  expandedMenu = null
                  onSelectAll()
                }
                HorizontalDivider(color = palette.border)
                IdeMenuItem("Localizar", enabled = openFileName != null) {
                  expandedMenu = null
                  onOpenFind()
                }
                IdeMenuItem("Substituir", enabled = openFileName != null) {
                  expandedMenu = null
                  onOpenReplace()
                }
                IdeMenuItem("Formatar codigo", enabled = openFileName != null) {
                  expandedMenu = null
                  onFormatCode()
                }
              }

              TopMenuCategory.VIEW -> {
                IdeMenuItem(if (sidebarVisible) "Ocultar painel de arquivos" else "Mostrar painel de arquivos") {
                  expandedMenu = null
                  onToggleSidebar()
                }
                IdeMenuItem(if (bottomPanelVisible) "Ocultar terminal" else "Mostrar terminal") {
                  expandedMenu = null
                  onToggleTerminal()
                }
                HorizontalDivider(color = palette.border)
                IdeMenuItem("Aumentar zoom (Ctrl++)") {
                  expandedMenu = null
                  onZoomIn()
                }
                IdeMenuItem("Diminuir zoom (Ctrl+-)") {
                  expandedMenu = null
                  onZoomOut()
                }
                IdeMenuItem("Restaurar zoom 100% (Ctrl+0)") {
                  expandedMenu = null
                  onResetZoom()
                }
                IdeMenuItem("Definir zoom ($zoomPercent%)...") {
                  expandedMenu = null
                  onOpenZoomDialog()
                }
                HorizontalDivider(color = palette.border)
                IdeMenuItem("Aumentar fonte (+)") {
                  expandedMenu = null
                  onIncreaseFont()
                }
                IdeMenuItem("Diminuir fonte (-)") {
                  expandedMenu = null
                  onDecreaseFont()
                }
                IdeMenuItem("Definir tamanho da fonte...") {
                  expandedMenu = null
                  onOpenFontSizeDialog()
                }
                HorizontalDivider(color = palette.border)
                AstraThemeMode.entries.forEach { mode ->
                  val mark = if (mode == currentTheme) "[x] " else "[ ] "
                  IdeMenuItem("${mark}Tema: ${mode.label}") {
                    expandedMenu = null
                    onSelectTheme(mode)
                  }
                }
                HorizontalDivider(color = palette.border)
                IdeMenuItem("${if (showLineNumbers) "[x]" else "[ ]"} Numeracao de linhas") {
                  expandedMenu = null
                  onToggleLineNumbers()
                }
                IdeMenuItem("${if (wordWrap) "[x]" else "[ ]"} Quebra automatica de linha") {
                  expandedMenu = null
                  onToggleWordWrap()
                }
              }

              TopMenuCategory.SEARCH -> {
                IdeMenuItem("Pesquisar no arquivo atual", enabled = openFileName != null) {
                  expandedMenu = null
                  onOpenFind()
                }
                IdeMenuItem("Pesquisar em todos os arquivos...") {
                  expandedMenu = null
                  onOpenProjectSearch()
                }
                HorizontalDivider(color = palette.border)
                IdeMenuItem("Localizar proxima ocorrencia", enabled = openFileName != null) {
                  expandedMenu = null
                  onFindNext()
                }
                IdeMenuItem("Localizar ocorrencia anterior", enabled = openFileName != null) {
                  expandedMenu = null
                  onFindPrev()
                }
                IdeMenuItem("Ir para linha...", enabled = openFileName != null) {
                  expandedMenu = null
                  onOpenGoToLine()
                }
              }

              TopMenuCategory.SELECT -> {
                IdeMenuItem("Selecionar tudo", enabled = openFileName != null) {
                  expandedMenu = null
                  onSelectAll()
                }
                IdeMenuItem("Selecionar linha", enabled = openFileName != null) {
                  expandedMenu = null
                  onSelectLine()
                }
                IdeMenuItem("Selecionar palavra", enabled = openFileName != null) {
                  expandedMenu = null
                  onSelectWord()
                }
                HorizontalDivider(color = palette.border)
                IdeMenuItem("Duplicar linha", enabled = openFileName != null) {
                  expandedMenu = null
                  onDuplicateLine()
                }
                IdeMenuItem("Comentar / Descomentar linha", enabled = openFileName != null) {
                  expandedMenu = null
                  onToggleComment()
                }
              }

              TopMenuCategory.RUN -> {
                IdeMenuItem("Executar arquivo atual", enabled = openFileName != null) {
                  expandedMenu = null
                  onExecuteFile()
                }
                IdeMenuItem("Mostrar saida da execucao") {
                  expandedMenu = null
                  onShowOutput()
                }
                IdeMenuItem("Mostrar erros") {
                  expandedMenu = null
                  onShowErrors()
                }
                IdeMenuItem("Interromper execucao", enabled = isRunningExecution) {
                  expandedMenu = null
                  onStopExecution()
                }
              }

              TopMenuCategory.TERMINAL -> {
                IdeMenuItem("Abrir terminal integrado") {
                  expandedMenu = null
                  onOpenTerminal()
                }
                IdeMenuItem("Criar nova sessao") {
                  expandedMenu = null
                  onNewTerminalSession()
                }
                IdeMenuItem("Limpar terminal") {
                  expandedMenu = null
                  onClearTerminal()
                }
                IdeMenuItem("Encerrar sessao") {
                  expandedMenu = null
                  onCloseTerminalSession()
                }
              }

              TopMenuCategory.HELP -> {
                IdeMenuItem("Linguagens suportadas") {
                  expandedMenu = null
                  onOpenHelp(HelpTopic.LANGUAGES)
                }
                IdeMenuItem("Comandos e fluxo do editor") {
                  expandedMenu = null
                  onOpenHelp(HelpTopic.SHORTCUTS)
                }
                IdeMenuItem("Sobre o Astra Editor") {
                  expandedMenu = null
                  onOpenHelp(HelpTopic.ABOUT)
                }
              }
            }
          }
        }
      }
    }

    HorizontalDivider(thickness = 1.dp, color = palette.border)
  }
}

@Composable
private fun CompactHeaderToggle(
  label: String,
  active: Boolean,
  tag: String,
  onClick: () -> Unit,
) {
  val palette = AstraTheme.palette
  Box(
    modifier =
      Modifier.height(22.dp)
        .background(if (active) palette.accentSubtle else palette.surfaceElevated)
        .border(1.dp, if (active) palette.accent else palette.border)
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

@Composable
private fun IdeMenuItem(
  text: String,
  enabled: Boolean = true,
  onClick: () -> Unit,
) {
  val palette = AstraTheme.palette
  DropdownMenuItem(
    text = {
      Text(
        text = text,
        color = if (enabled) palette.textPrimary else palette.textMuted,
        fontFamily = InterFontFamily,
        fontSize = 12.sp,
      )
    },
    enabled = enabled,
    onClick = onClick,
    modifier = Modifier.height(34.dp),
  )
}
