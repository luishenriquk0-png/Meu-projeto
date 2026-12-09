package com.example.astra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.astra.files.FileNode
import com.example.astra.language.LanguageRegistry
import com.example.ui.theme.AstraTheme
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun IdeDialogs(
  dialogState: IdeDialogState,
  currentFontSizeSp: Int,
  currentZoomPercent: Int,
  initialProjectQuery: String,
  onDismiss: () -> Unit,
  onCreateFile: (String, FileNode?) -> Unit,
  onCreateFolder: (String, FileNode?) -> Unit,
  onRenameNode: (FileNode, String) -> Unit,
  onDeleteNode: (FileNode) -> Unit,
  onSaveAsLocal: (String, String) -> Unit,
  onUnsavedSave: (UnsavedAction) -> Unit,
  onUnsavedDiscard: (UnsavedAction) -> Unit,
  onGoToLine: (Int) -> Unit,
  onProjectSearch: (String) -> Unit,
  onSelectFontSize: (Int) -> Unit,
  onZoomIn: () -> Unit,
  onZoomOut: () -> Unit,
  onResetZoom: () -> Unit,
  onSelectZoomPercent: (Int) -> Unit,
) {
  when (dialogState) {
    IdeDialogState.None -> Unit

    is IdeDialogState.NewFile -> {
      TextPromptDialog(
        title = "Novo arquivo",
        subtitle =
          dialogState.parentDir?.takeIf { it.isDirectory }?.let { "Em: ${it.name}" }
            ?: "Na pasta atual do projeto",
        initialValue = "",
        placeholder = "ex: Main.kt ou script.sh",
        confirmLabel = "Criar",
        onDismiss = onDismiss,
        onConfirm = { name ->
          onDismiss()
          onCreateFile(name, dialogState.parentDir)
        },
      )
    }

    is IdeDialogState.NewFolder -> {
      TextPromptDialog(
        title = "Nova pasta",
        subtitle =
          dialogState.parentDir?.takeIf { it.isDirectory }?.let { "Em: ${it.name}" }
            ?: "Na pasta atual do projeto",
        initialValue = "",
        placeholder = "ex: utils",
        confirmLabel = "Criar",
        onDismiss = onDismiss,
        onConfirm = { name ->
          onDismiss()
          onCreateFolder(name, dialogState.parentDir)
        },
      )
    }

    is IdeDialogState.RenameNode -> {
      TextPromptDialog(
        title = "Renomear",
        subtitle = "Atual: ${dialogState.node.name}",
        initialValue = dialogState.node.name,
        placeholder = "Novo nome",
        confirmLabel = "Renomear",
        onDismiss = onDismiss,
        onConfirm = { newName ->
          onDismiss()
          onRenameNode(dialogState.node, newName)
        },
      )
    }

    is IdeDialogState.DeleteNode -> {
      IdeDialogFrame(title = "Confirmar exclusao", onDismiss = onDismiss) {
        Text(
          text =
            if (dialogState.node.isDirectory)
              "Excluir a pasta '${dialogState.node.name}' e todo o seu conteudo?"
            else "Excluir o arquivo '${dialogState.node.name}'?",
          color = AstraTheme.palette.textPrimary,
          fontFamily = InterFontFamily,
          fontSize = 12.sp,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
        ) {
          DialogButton("Cancelar", "dlg_cancel", onClick = onDismiss)
          Spacer(modifier = Modifier.padding(horizontal = 4.dp))
          DialogButton("Excluir", "dlg_confirm_delete", isPrimary = true) {
            onDismiss()
            onDeleteNode(dialogState.node)
          }
        }
      }
    }

    is IdeDialogState.SaveAs -> {
      TextPromptDialog(
        title = "Salvar como",
        subtitle = "Informe o nome do arquivo no workspace",
        initialValue = "novo_arquivo.txt",
        placeholder = "nome_do_arquivo.ext",
        confirmLabel = "Salvar",
        onDismiss = onDismiss,
        onConfirm = { name ->
          onDismiss()
          onSaveAsLocal(dialogState.tabId, name)
        },
      )
    }

    is IdeDialogState.UnsavedPrompt -> {
      IdeDialogFrame(title = "Alteracoes nao salvas", onDismiss = onDismiss) {
        Text(
          text = "O arquivo '${dialogState.fileName}' possui alteracoes nao salvas. Deseja salvar antes de continuar?",
          color = AstraTheme.palette.textPrimary,
          fontFamily = InterFontFamily,
          fontSize = 12.sp,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
        ) {
          DialogButton("Cancelar", "dlg_unsaved_cancel", onClick = onDismiss)
          Spacer(modifier = Modifier.padding(horizontal = 3.dp))
          DialogButton("Descartar", "dlg_unsaved_discard") {
            onUnsavedDiscard(dialogState.action)
          }
          Spacer(modifier = Modifier.padding(horizontal = 3.dp))
          DialogButton("Salvar", "dlg_unsaved_save", isPrimary = true) {
            onUnsavedSave(dialogState.action)
          }
        }
      }
    }

    IdeDialogState.GoToLine -> {
      TextPromptDialog(
        title = "Ir para linha",
        subtitle = "Digite o numero da linha de destino",
        initialValue = "",
        placeholder = "Numero da linha",
        confirmLabel = "Ir",
        numericOnly = true,
        onDismiss = onDismiss,
        onConfirm = { raw ->
          val num = raw.trim().toIntOrNull()
          if (num != null && num > 0) {
            onGoToLine(num)
          } else {
            onDismiss()
          }
        },
      )
    }

    IdeDialogState.ProjectSearch -> {
      TextPromptDialog(
        title = "Pesquisar em todos os arquivos",
        subtitle = "Busca texto em todos os arquivos do projeto atual",
        initialValue = initialProjectQuery,
        placeholder = "Termo de busca...",
        confirmLabel = "Pesquisar",
        onDismiss = onDismiss,
        onConfirm = { query -> onProjectSearch(query) },
      )
    }

    IdeDialogState.FontSizePicker -> {
      val palette = AstraTheme.palette
      val sizes = listOf(10, 11, 12, 13, 14, 16, 18, 20, 22)
      IdeDialogFrame(title = "Tamanho da fonte do editor", onDismiss = onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          sizes.chunked(3).forEach { rowSizes ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              rowSizes.forEach { sz ->
                val active = sz == currentFontSizeSp
                Box(
                  modifier =
                    Modifier.weight(1f)
                      .height(28.dp)
                      .background(if (active) palette.accentSubtle else palette.editorBg)
                      .border(1.dp, if (active) palette.accent else palette.border)
                      .clickable {
                        onSelectFontSize(sz)
                        onDismiss()
                      },
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = "${sz}sp",
                    color = palette.textPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                  )
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          DialogButton("Fechar", "dlg_close_font", onClick = onDismiss)
        }
      }
    }

    IdeDialogState.ZoomPicker -> {
      val palette = AstraTheme.palette
      val presets = listOf(75, 90, 100, 110, 125, 150, 175, 200)
      IdeDialogFrame(title = "Zoom do editor ($currentZoomPercent%)", onDismiss = onDismiss) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          DialogButton("-10%", "dlg_zoom_out") { onZoomOut() }
          DialogButton("100%", "dlg_zoom_reset") { onResetZoom() }
          DialogButton("+10%", "dlg_zoom_in") { onZoomIn() }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          presets.chunked(4).forEach { rowZooms ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              rowZooms.forEach { z ->
                val active = z == currentZoomPercent
                Box(
                  modifier =
                    Modifier.weight(1f)
                      .height(28.dp)
                      .background(if (active) palette.accentSubtle else palette.editorBg)
                      .border(1.dp, if (active) palette.accent else palette.border)
                      .clickable {
                        onSelectZoomPercent(z)
                        onDismiss()
                      }
                      .testTag("dlg_zoom_$z"),
                  contentAlignment = Alignment.Center,
                ) {
                  Text(
                    text = "$z%",
                    color = palette.textPrimary,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                  )
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          DialogButton("Fechar", "dlg_close_zoom", onClick = onDismiss)
        }
      }
    }

    is IdeDialogState.HelpInfo -> {
      val palette = AstraTheme.palette
      IdeDialogFrame(title = dialogState.topic.title, onDismiss = onDismiss) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .height(220.dp)
              .verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          when (dialogState.topic) {
            HelpTopic.LANGUAGES -> {
              LanguageRegistry.allLanguages().forEach { lang ->
                Text(
                  text = "${lang.id.displayName}: ${lang.extensions.joinToString(", ") { ".$it" }}",
                  color = palette.textPrimary,
                  fontFamily = JetBrainsMonoFontFamily,
                  fontSize = 11.sp,
                )
              }
            }
            HelpTopic.SHORTCUTS -> {
              val lines =
                listOf(
                  "Arquivo: criar, abrir arquivos/pastas externos (SAF), salvar, recarregar e gerenciar abas.",
                  "Editar: desfazer/refazer, area de transferencia, localizar/substituir e formatacao estrutural.",
                  "Exibir: alternar paineis, zoom (pinca com 2 dedos, Ctrl++/Ctrl+-/Ctrl+0 ou menu), fonte (10sp-24sp), temas, numeracao e quebra de linha.",
                  "Pesquisar: busca no arquivo atual, busca global no projeto e Ir para linha.",
                  "Selecionar: selecionar linha/palavra, duplicar linha e comentar/descomentar bloco.",
                  "Executar: executa scripts Shell (.sh) reais via /system/bin/sh ou interpretadores disponiveis.",
                  "Terminal: sessoes reais independentes com /system/bin/sh, historico e diretorio do projeto.",
                  "Autocompletar: sugestoes baseadas na linguagem ativa e simbolos declarados no documento.",
                )
              lines.forEach { info ->
                Text(
                  text = "- $info",
                  color = palette.textPrimary,
                  fontFamily = InterFontFamily,
                  fontSize = 11.sp,
                )
              }
            }
            HelpTopic.ABOUT -> {
              Text(
                text = "ASTRA EDITOR v1.0",
                color = palette.accent,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
              )
              Text(
                text =
                  "Ambiente de desenvolvimento compacto e funcional para Android em Kotlin e Jetpack Compose, " +
                    "projetado com interface tecnica cinza grafite, destaque de sintaxe incremental, " +
                    "autocompletar extensivel para LSP e terminal real integrado.",
                color = palette.textPrimary,
                fontFamily = InterFontFamily,
                fontSize = 11.sp,
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
          DialogButton("Fechar", "dlg_help_close", onClick = onDismiss)
        }
      }
    }
  }
}

@Composable
private fun TextPromptDialog(
  title: String,
  subtitle: String,
  initialValue: String,
  placeholder: String,
  confirmLabel: String,
  numericOnly: Boolean = false,
  onDismiss: () -> Unit,
  onConfirm: (String) -> Unit,
) {
  val palette = AstraTheme.palette
  var value by remember { mutableStateOf(initialValue) }

  IdeDialogFrame(title = title, onDismiss = onDismiss) {
    Text(
      text = subtitle,
      color = palette.textSecondary,
      fontFamily = InterFontFamily,
      fontSize = 11.sp,
    )
    Spacer(modifier = Modifier.height(6.dp))
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .height(30.dp)
          .background(palette.editorBg)
          .border(1.dp, palette.borderStrong)
          .padding(horizontal = 8.dp),
      contentAlignment = Alignment.CenterStart,
    ) {
      if (value.isEmpty()) {
        Text(
          text = placeholder,
          color = palette.textMuted,
          fontFamily = JetBrainsMonoFontFamily,
          fontSize = 11.sp,
        )
      }
      BasicTextField(
        value = value,
        onValueChange = { value = it },
        singleLine = true,
        textStyle =
          TextStyle(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            color = palette.textPrimary,
          ),
        cursorBrush = SolidColor(palette.cursorColor),
        keyboardOptions =
          KeyboardOptions(
            keyboardType = if (numericOnly) KeyboardType.Number else KeyboardType.Text,
            autoCorrectEnabled = false,
          ),
        modifier = Modifier.fillMaxWidth().testTag("dialog_text_input"),
      )
    }
    Spacer(modifier = Modifier.height(12.dp))
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.End,
    ) {
      DialogButton("Cancelar", "dlg_cancel", onClick = onDismiss)
      Spacer(modifier = Modifier.padding(horizontal = 4.dp))
      DialogButton(confirmLabel, "dlg_confirm", isPrimary = true) {
        onConfirm(value)
      }
    }
  }
}

@Composable
private fun IdeDialogFrame(
  title: String,
  onDismiss: () -> Unit,
  content: @Composable () -> Unit,
) {
  val palette = AstraTheme.palette
  Dialog(onDismissRequest = onDismiss) {
    Column(
      modifier =
        Modifier.widthIn(min = 260.dp, max = 380.dp)
          .background(palette.surfaceElevated)
          .border(1.dp, palette.borderStrong)
    ) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .background(palette.chromeBg)
            .padding(horizontal = 10.dp, vertical = 7.dp)
      ) {
        Text(
          text = title,
          color = palette.textPrimary,
          fontFamily = InterFontFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = 12.sp,
        )
      }
      HorizontalDivider(thickness = 1.dp, color = palette.border)
      Column(modifier = Modifier.padding(10.dp)) {
        content()
      }
    }
  }
}

@Composable
private fun DialogButton(
  label: String,
  tag: String,
  isPrimary: Boolean = false,
  onClick: () -> Unit,
) {
  val palette = AstraTheme.palette
  Box(
    modifier =
      Modifier.height(26.dp)
        .background(if (isPrimary) palette.accentSubtle else palette.panelBg)
        .border(1.dp, if (isPrimary) palette.accent else palette.borderStrong)
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp)
        .testTag(tag),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      color = palette.textPrimary,
      fontFamily = InterFontFamily,
      fontSize = 11.sp,
    )
  }
}
