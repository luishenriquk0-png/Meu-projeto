package com.example.astra.settings

import android.content.Context
import com.example.ui.theme.AstraThemeMode
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

class SettingsRepository(private val context: Context) {

  private val sessionDir: File by lazy {
    File(context.filesDir, ".astra_session").apply { mkdirs() }
  }

  private val draftsDir: File by lazy {
    File(sessionDir, "drafts").apply { mkdirs() }
  }

  private val stateFile: File by lazy { File(sessionDir, "state.json") }

  fun loadSession(): SessionSnapshot {
    if (!stateFile.exists()) return SessionSnapshot()
    return runCatching {
      val root = JSONObject(stateFile.readText(Charsets.UTF_8))
      val settingsObj = root.optJSONObject("settings") ?: JSONObject()
      val settings =
        EditorSettings(
          themeMode = AstraThemeMode.fromId(settingsObj.optString("themeMode", "graphite")),
          fontSizeSp = settingsObj.optInt("fontSizeSp", 13).coerceIn(10, 24),
          zoomPercent =
            settingsObj
              .optInt("zoomPercent", EditorSettings.DEFAULT_ZOOM_PERCENT)
              .coerceIn(EditorSettings.MIN_ZOOM_PERCENT, EditorSettings.MAX_ZOOM_PERCENT),
          showLineNumbers = settingsObj.optBoolean("showLineNumbers", true),
          wordWrap = settingsObj.optBoolean("wordWrap", false),
          showSidebar = settingsObj.optBoolean("showSidebar", true),
          showBottomPanel = settingsObj.optBoolean("showBottomPanel", false),
          tabSize = settingsObj.optInt("tabSize", 4).coerceIn(2, 8),
          autoCloseBrackets = settingsObj.optBoolean("autoCloseBrackets", true),
          autoIndent = settingsObj.optBoolean("autoIndent", true),
        )

      val tabsArray = root.optJSONArray("openTabs") ?: JSONArray()
      val tabs =
        buildList {
          for (i in 0 until tabsArray.length()) {
            val obj = tabsArray.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            val title = obj.optString("title")
            val pathOrUri = obj.optString("pathOrUri")
            if (id.isNotBlank() && title.isNotBlank()) {
              add(
                TabSnapshot(
                  id = id,
                  title = title,
                  pathOrUri = pathOrUri,
                  isSafUri = obj.optBoolean("isSafUri", false),
                  cursorStart = obj.optInt("cursorStart", 0).coerceAtLeast(0),
                  cursorEnd = obj.optInt("cursorEnd", 0).coerceAtLeast(0),
                  isDirty = obj.optBoolean("isDirty", false),
                  hasDraft = obj.optBoolean("hasDraft", false),
                )
              )
            }
          }
        }

      SessionSnapshot(
        settings = settings,
        workspaceRootPath = root.optString("workspaceRootPath").takeIf { it.isNotBlank() },
        workspaceSafUri = root.optString("workspaceSafUri").takeIf { it.isNotBlank() },
        openTabs = tabs,
        activeTabId = root.optString("activeTabId").takeIf { it.isNotBlank() },
      )
    }.getOrDefault(SessionSnapshot())
  }

  fun saveSession(snapshot: SessionSnapshot) {
    runCatching {
      val root = JSONObject()
      val settingsObj =
        JSONObject().apply {
          put("themeMode", snapshot.settings.themeMode.id)
          put("fontSizeSp", snapshot.settings.fontSizeSp)
          put("zoomPercent", snapshot.settings.zoomPercent)
          put("showLineNumbers", snapshot.settings.showLineNumbers)
          put("wordWrap", snapshot.settings.wordWrap)
          put("showSidebar", snapshot.settings.showSidebar)
          put("showBottomPanel", snapshot.settings.showBottomPanel)
          put("tabSize", snapshot.settings.tabSize)
          put("autoCloseBrackets", snapshot.settings.autoCloseBrackets)
          put("autoIndent", snapshot.settings.autoIndent)
        }
      root.put("settings", settingsObj)
      root.put("workspaceRootPath", snapshot.workspaceRootPath ?: "")
      root.put("workspaceSafUri", snapshot.workspaceSafUri ?: "")
      root.put("activeTabId", snapshot.activeTabId ?: "")

      val tabsArray = JSONArray()
      snapshot.openTabs.forEach { tab ->
        tabsArray.put(
          JSONObject().apply {
            put("id", tab.id)
            put("title", tab.title)
            put("pathOrUri", tab.pathOrUri)
            put("isSafUri", tab.isSafUri)
            put("cursorStart", tab.cursorStart)
            put("cursorEnd", tab.cursorEnd)
            put("isDirty", tab.isDirty)
            put("hasDraft", tab.hasDraft)
          }
        )
      }
      root.put("openTabs", tabsArray)

      val tempFile = File(sessionDir, "state.json.tmp")
      tempFile.writeText(root.toString(), Charsets.UTF_8)
      if (!tempFile.renameTo(stateFile)) {
        stateFile.writeText(root.toString(), Charsets.UTF_8)
        tempFile.delete()
      }
    }
  }

  fun saveDraft(tabId: String, content: String) {
    runCatching {
      val safeId = tabId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
      File(draftsDir, "$safeId.draft").writeText(content, Charsets.UTF_8)
    }
  }

  fun loadDraft(tabId: String): String? {
    val safeId = tabId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    val file = File(draftsDir, "$safeId.draft")
    return if (file.exists()) runCatching { file.readText(Charsets.UTF_8) }.getOrNull() else null
  }

  fun deleteDraft(tabId: String) {
    val safeId = tabId.replace(Regex("[^a-zA-Z0-9._-]"), "_")
    File(draftsDir, "$safeId.draft").delete()
  }

  fun pruneDrafts(activeTabIds: Set<String>) {
    val safeIds = activeTabIds.map { it.replace(Regex("[^a-zA-Z0-9._-]"), "_") + ".draft" }.toSet()
    draftsDir.listFiles()?.forEach { file ->
      if (file.name !in safeIds) {
        file.delete()
      }
    }
  }
}
