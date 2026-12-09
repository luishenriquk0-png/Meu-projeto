package com.example.astra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.astra.editor.EditorTabState
import com.example.ui.theme.AstraTheme
import com.example.ui.theme.InterFontFamily

@Composable
fun TabStrip(
  tabs: List<EditorTabState>,
  activeTabIndex: Int,
  onSelectTab: (Int) -> Unit,
  onCloseTab: (String) -> Unit,
  onNewUntitledTab: () -> Unit,
) {
  val palette = AstraTheme.palette

  Column(modifier = Modifier.fillMaxWidth().background(palette.tabInactiveBg)) {
    LazyRow(
      modifier =
        Modifier.fillMaxWidth()
          .height(27.dp)
          .padding(horizontal = 4.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      itemsIndexed(tabs, key = { _, tab -> tab.id }) { index, tab ->
        val isActive = index == activeTabIndex
        val tabShape =
          RoundedCornerShape(
            topStart = AstraTheme.TabTopRadius,
            topEnd = AstraTheme.TabTopRadius,
            bottomStart = 2.dp,
            bottomEnd = 2.dp,
          )
        Column(
          modifier =
            Modifier.fillMaxHeight()
              .clip(tabShape)
              .background(if (isActive) palette.tabActiveBg else palette.panelBg.copy(alpha = 0.55f))
              .clickable { onSelectTab(index) }
              .testTag("editor_tab_${tab.title}"),
        ) {
          if (isActive) {
            Box(modifier = Modifier.fillMaxWidth().height(1.5.dp).background(palette.accent))
          }
          Row(
            modifier = Modifier.weight(1f).padding(start = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (tab.isDirty) "${tab.title} *" else tab.title,
              color =
                when {
                  tab.isDirty -> palette.modifiedIndicator
                  isActive -> palette.textPrimary
                  else -> palette.textSecondary
                },
              fontFamily = InterFontFamily,
              fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal,
              fontSize = 11.sp,
              maxLines = 1,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
              modifier =
                Modifier.clip(RoundedCornerShape(3.dp))
                  .clickable { onCloseTab(tab.id) }
                  .padding(horizontal = 4.dp, vertical = 1.dp)
                  .testTag("close_tab_${tab.title}"),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = "x",
                color = palette.textMuted,
                fontFamily = InterFontFamily,
                fontSize = 10.sp,
              )
            }
          }
        }
      }

      item {
        Box(
          modifier =
            Modifier.fillMaxHeight()
            .clip(RoundedCornerShape(AstraTheme.ControlRadius))
            .clickable(onClick = onNewUntitledTab)
            .padding(horizontal = 8.dp)
            .testTag("new_tab_button"),
        contentAlignment = Alignment.Center,
      ) {
          Text(
            text = "+",
            color = palette.textSecondary,
            fontFamily = InterFontFamily,
            fontSize = 12.sp,
          )
        }
      }
    }
    HorizontalDivider(thickness = 1.dp, color = palette.border)
  }
}
