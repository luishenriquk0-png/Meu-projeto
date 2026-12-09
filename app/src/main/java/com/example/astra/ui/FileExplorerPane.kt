package com.example.astra.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.astra.files.FileNode
import com.example.astra.files.WorkspaceRoot
import com.example.ui.theme.AstraTheme
import com.example.ui.theme.InterFontFamily

@Composable
fun FileExplorerPane(
  workspaceRoot: WorkspaceRoot,
  hasActiveWorkspace: Boolean,
  nodes: List<FileNode>,
  selectedNode: FileNode?,
  activeFilePathOrUri: String?,
  modifier: Modifier = Modifier,
  onNodeClick: (FileNode) -> Unit,
  onNewFile: () -> Unit,
  onNewFolder: () -> Unit,
  onRenameSelected: () -> Unit,
  onDeleteSelected: () -> Unit,
  onNavigateUp: () -> Unit,
  onOpenExternalFolder: () -> Unit,
  onCollapse: () -> Unit,
) {
  val palette = AstraTheme.palette

  Column(
    modifier =
      modifier
        .fillMaxHeight()
        .background(palette.panelBg)
  ) {
    // Clean header
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .height(26.dp)
          .background(palette.chromeBg)
          .padding(horizontal = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = if (hasActiveWorkspace) workspaceRoot.displayName else "Explorador",
        color = palette.textPrimary,
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = "Ocultar",
        color = palette.textMuted,
        fontFamily = InterFontFamily,
        fontSize = 10.sp,
        modifier =
          Modifier.clip(RoundedCornerShape(3.dp))
            .clickable(onClick = onCollapse)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag("collapse_sidebar_button"),
      )
    }

    HorizontalDivider(thickness = 1.dp, color = palette.border)

    // Compact action strip with full clear words
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .height(26.dp)
          .horizontalScroll(rememberScrollState())
          .padding(horizontal = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      ExplorerActionButton("Novo", "btn_new_file", enabled = true, onClick = onNewFile)
      ExplorerActionButton("Pasta", "btn_new_folder", enabled = true, onClick = onNewFolder)
      ExplorerActionButton(
        "Renomear",
        "btn_rename_node",
        enabled = selectedNode != null,
        onClick = onRenameSelected,
      )
      ExplorerActionButton(
        "Excluir",
        "btn_delete_node",
        enabled = selectedNode != null,
        onClick = onDeleteSelected,
      )
      if (!workspaceRoot.isSafUri && hasActiveWorkspace) {
        ExplorerActionButton("Subir", "btn_nav_up", enabled = true, onClick = onNavigateUp)
      }
      ExplorerActionButton("Abrir", "btn_open_folder", enabled = true, onClick = onOpenExternalFolder)
    }

    HorizontalDivider(thickness = 1.dp, color = palette.border)

    LazyColumn(
      modifier = Modifier.weight(1f).fillMaxWidth().testTag("file_tree_list"),
    ) {
      if (!hasActiveWorkspace || nodes.isEmpty()) {
        item {
          Text(
            text = if (!hasActiveWorkspace) "Nenhuma pasta aberta" else "Pasta vazia",
            color = palette.textMuted,
            fontFamily = InterFontFamily,
            fontSize = 11.sp,
            modifier = Modifier.padding(10.dp),
          )
        }
      } else {
        items(nodes, key = { it.id }) { node ->
          val isOpenInEditor = !node.isDirectory && node.pathOrUri == activeFilePathOrUri
          val isSelected = selectedNode?.id == node.id
          val bgColor =
            when {
              isSelected -> palette.accentSubtle
              isOpenInEditor -> palette.surfaceElevated
              else -> palette.panelBg
            }

          Row(
            modifier =
              Modifier.fillMaxWidth()
                .height(25.dp)
                .background(bgColor)
                .clickable { onNodeClick(node) }
                .padding(start = (8 + node.depth * 12).dp, end = 6.dp)
                .testTag("tree_node_${node.name}"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            TreeGlyph(
              isDirectory = node.isDirectory,
              isExpanded = node.isExpanded,
              color = if (node.isDirectory) palette.accent else palette.textMuted,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = node.name,
              color =
                when {
                  isOpenInEditor || node.isDirectory -> palette.textPrimary
                  else -> palette.textSecondary
                },
              fontFamily = InterFontFamily,
              fontWeight = if (isOpenInEditor) FontWeight.Medium else FontWeight.Normal,
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

/** Discreet geometric outline glyph exclusively for directory tree items. */
@Composable
private fun TreeGlyph(
  isDirectory: Boolean,
  isExpanded: Boolean,
  color: Color,
) {
  Canvas(modifier = Modifier.size(11.dp)) {
    val stroke = Stroke(width = 1.1.dp.toPx())
    if (isDirectory) {
      // Minimalist folder outline
      drawRoundRect(
        color = color,
        topLeft = Offset(0.5f, size.height * 0.25f),
        size = Size(size.width - 1f, size.height * 0.7f),
        cornerRadius = CornerRadius(1.5f, 1.5f),
        style = if (isExpanded) stroke else stroke,
      )
      drawLine(
        color = color,
        start = Offset(1f, size.height * 0.25f),
        end = Offset(size.width * 0.48f, size.height * 0.1f),
        strokeWidth = 1.1.dp.toPx(),
      )
      if (isExpanded) {
        drawLine(
          color = color,
          start = Offset(size.width * 0.28f, size.height * 0.6f),
          end = Offset(size.width * 0.72f, size.height * 0.6f),
          strokeWidth = 1.dp.toPx(),
        )
      }
    } else {
      // Minimalist file outline
      drawRoundRect(
        color = color,
        topLeft = Offset(size.width * 0.15f, 0.5f),
        size = Size(size.width * 0.7f, size.height - 1f),
        cornerRadius = CornerRadius(1.5f, 1.5f),
        style = stroke,
      )
    }
  }
}

@Composable
private fun ExplorerActionButton(
  label: String,
  tag: String,
  enabled: Boolean,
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
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 6.dp)
        .testTag(tag),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      color = if (enabled) palette.textPrimary else palette.textMuted,
      fontFamily = InterFontFamily,
      fontSize = 10.sp,
    )
  }
}
