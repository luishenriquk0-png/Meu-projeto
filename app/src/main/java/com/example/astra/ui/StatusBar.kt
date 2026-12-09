package com.example.astra.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AstraTheme
import com.example.ui.theme.AstraThemeMode
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun StatusBar(
  cursorLine: Int,
  cursorColumn: Int,
  selectionLength: Int,
  totalLines: Int,
  languageName: String,
  fontSizeSp: Int,
  zoomPercent: Int,
  themeMode: AstraThemeMode,
  statusMessage: String,
  onClickZoom: () -> Unit,
) {
  val palette = AstraTheme.palette

  HorizontalDivider(thickness = 1.dp, color = palette.border)
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .height(22.dp)
        .background(palette.chromeBg)
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 8.dp)
        .testTag("status_bar"),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = "Ln $cursorLine, Col $cursorColumn",
      color = palette.textPrimary,
      fontFamily = JetBrainsMonoFontFamily,
      fontSize = 10.sp,
    )
    if (selectionLength > 0) {
      StatusSeparator()
      Text(
        text = "Sel $selectionLength",
        color = palette.accent,
        fontFamily = JetBrainsMonoFontFamily,
        fontSize = 10.sp,
      )
    }
    StatusSeparator()
    Text(
      text = "$totalLines lin",
      color = palette.textSecondary,
      fontFamily = JetBrainsMonoFontFamily,
      fontSize = 10.sp,
    )
    StatusSeparator()
    Text(
      text = languageName,
      color = palette.textSecondary,
      fontFamily = InterFontFamily,
      fontSize = 10.sp,
    )
    StatusSeparator()
    Text(
      text = "UTF-8",
      color = palette.textMuted,
      fontFamily = JetBrainsMonoFontFamily,
      fontSize = 10.sp,
    )
    StatusSeparator()
    Text(
      text = "${fontSizeSp}sp",
      color = palette.textMuted,
      fontFamily = JetBrainsMonoFontFamily,
      fontSize = 10.sp,
    )
    StatusSeparator()
    Text(
      text = "${zoomPercent}%",
      color = if (zoomPercent != 100) palette.accent else palette.textSecondary,
      fontFamily = JetBrainsMonoFontFamily,
      fontSize = 10.sp,
      modifier =
        Modifier.clickable(onClick = onClickZoom)
          .padding(horizontal = 4.dp)
          .testTag("status_zoom_indicator"),
    )
    StatusSeparator()
    Text(
      text = themeMode.label,
      color = palette.textMuted,
      fontFamily = InterFontFamily,
      fontSize = 10.sp,
    )
    Spacer(modifier = Modifier.weight(1f, fill = false))
    StatusSeparator()
    Text(
      text = statusMessage,
      color = palette.textSecondary,
      fontFamily = InterFontFamily,
      fontSize = 10.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun StatusSeparator() {
  Text(
    text = "  |  ",
    color = AstraTheme.palette.borderStrong,
    fontSize = 10.sp,
  )
}
