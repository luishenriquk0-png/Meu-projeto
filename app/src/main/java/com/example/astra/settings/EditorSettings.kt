package com.example.astra.settings

import com.example.ui.theme.AstraThemeMode

data class EditorSettings(
  val themeMode: AstraThemeMode = AstraThemeMode.GRAPHITE,
  val fontSizeSp: Int = 13,
  val zoomPercent: Int = DEFAULT_ZOOM_PERCENT,
  val showLineNumbers: Boolean = true,
  val wordWrap: Boolean = false,
  val showSidebar: Boolean = true,
  val showBottomPanel: Boolean = false,
  val tabSize: Int = 4,
  val autoCloseBrackets: Boolean = true,
  val autoIndent: Boolean = true,
) {
  val effectiveFontSizeSp: Float
    get() = (fontSizeSp * (zoomPercent / 100f)).coerceIn(8f, 36f)

  companion object {
    const val DEFAULT_ZOOM_PERCENT = 100
    const val MIN_ZOOM_PERCENT = 60
    const val MAX_ZOOM_PERCENT = 220
    const val ZOOM_STEP_PERCENT = 10
  }
}

data class TabSnapshot(
  val id: String,
  val title: String,
  val pathOrUri: String,
  val isSafUri: Boolean,
  val cursorStart: Int,
  val cursorEnd: Int,
  val isDirty: Boolean,
  val hasDraft: Boolean,
)

data class SessionSnapshot(
  val settings: EditorSettings = EditorSettings(),
  val workspaceRootPath: String? = null,
  val workspaceSafUri: String? = null,
  val openTabs: List<TabSnapshot> = emptyList(),
  val activeTabId: String? = null,
)
