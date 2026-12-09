package com.example.astra.editor

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.astra.language.LanguageDefinition
import com.example.astra.language.LexedLine
import kotlin.math.abs

@Stable
class EditorTabState(
  val id: String,
  title: String,
  pathOrUri: String?,
  isSafUri: Boolean,
  initialContent: String,
  savedContent: String,
  language: LanguageDefinition,
  initialSelectionStart: Int = 0,
  initialSelectionEnd: Int = 0,
) {
  var title by mutableStateOf(title)
  var pathOrUri by mutableStateOf(pathOrUri)
  var isSafUri by mutableStateOf(isSafUri)
  var language by mutableStateOf(language)
  var savedContent by mutableStateOf(savedContent)

  var textFieldValue by
    mutableStateOf(
      TextFieldValue(
        text = initialContent,
        selection =
          TextRange(
            initialSelectionStart.coerceIn(0, initialContent.length),
            initialSelectionEnd.coerceIn(0, initialContent.length),
          ),
      )
    )

  var isDirty by mutableStateOf(initialContent != savedContent)
  var cursorLine by mutableIntStateOf(1)
  var cursorColumn by mutableIntStateOf(1)
  var selectionLength by mutableIntStateOf(0)
  var totalLines by mutableIntStateOf(1)
  var matchingBrackets by mutableStateOf<Pair<Int, Int>?>(null)

  // Cached line-start offsets for O(log N) cursor & gutter lookups
  var lineStartOffsets: IntArray = EditorTextEngine.computeLineStartOffsets(initialContent)
    private set
  private var lastIndexedText: String = initialContent

  // Incremental syntax highlighting state
  var lexedLines: List<LexedLine> = emptyList()
  var highlightedText by mutableStateOf(AnnotatedString(initialContent))

  // Undo / Redo history
  private val undoStack = ArrayDeque<TextFieldValue>()
  private val redoStack = ArrayDeque<TextFieldValue>()
  private var lastUndoPushTimeMs: Long = 0L

  var canUndo by mutableStateOf(false)
    private set
  var canRedo by mutableStateOf(false)
    private set

  // In-file search state
  var searchMatches by mutableStateOf<List<TextSearchRange>>(emptyList())
  var activeSearchIndex by mutableIntStateOf(-1)

  init {
    totalLines = lineStartOffsets.size
    refreshCursorMetrics(textChanged = false)
  }

  fun refreshCursorMetrics(textChanged: Boolean = true) {
    val text = textFieldValue.text
    if (textChanged && text !== lastIndexedText && text.length <= LARGE_DOCUMENT_THRESHOLD) {
      lineStartOffsets = EditorTextEngine.computeLineStartOffsets(text)
      lastIndexedText = text
      totalLines = lineStartOffsets.size
    }

    val safeOffset = textFieldValue.selection.start.coerceIn(0, text.length)
    val lineIndex = findLineIndexForOffset(lineStartOffsets, safeOffset)
    cursorLine = lineIndex + 1
    cursorColumn = (safeOffset - lineStartOffsets[lineIndex]) + 1
    selectionLength = abs(textFieldValue.selection.end - textFieldValue.selection.start)
    matchingBrackets =
      if (text.length <= LARGE_DOCUMENT_THRESHOLD) {
        EditorTextEngine.findMatchingBrackets(text, safeOffset)
      } else {
        null
      }
  }

  /** Apply a line index built off the UI thread; stale results are discarded. */
  fun applyBackgroundLineIndex(indexedText: String, offsets: IntArray) {
    if (textFieldValue.text != indexedText) return
    lineStartOffsets = offsets
    lastIndexedText = indexedText
    totalLines = offsets.size.coerceAtLeast(1)
    refreshCursorMetrics(textChanged = false)
  }

  private fun findLineIndexForOffset(offsets: IntArray, offset: Int): Int {
    if (offsets.isEmpty()) return 0
    val bs = offsets.binarySearch(offset)
    return if (bs >= 0) bs else ((-bs - 1) - 1).coerceIn(0, offsets.lastIndex)
  }

  fun recordUndoSnapshot(previous: TextFieldValue, forceDiscrete: Boolean = false) {
    val now = System.currentTimeMillis()
    val lenDiff = abs(textFieldValue.text.length - previous.text.length)
    val shouldCoalesce =
      !forceDiscrete &&
        undoStack.isNotEmpty() &&
        (now - lastUndoPushTimeMs) < 650L &&
        lenDiff <= 1

    if (!shouldCoalesce) {
      if (undoStack.size >= MAX_UNDO_ENTRIES) {
        undoStack.removeFirst()
      }
      undoStack.addLast(previous)
    }
    lastUndoPushTimeMs = now
    redoStack.clear()
    canUndo = undoStack.isNotEmpty()
    canRedo = false
  }

  fun undo(): Boolean {
    val prev = undoStack.removeLastOrNull() ?: return false
    redoStack.addLast(textFieldValue)
    textFieldValue = prev
    isDirty = (prev.text != savedContent)
    refreshCursorMetrics(textChanged = true)
    canUndo = undoStack.isNotEmpty()
    canRedo = redoStack.isNotEmpty()
    return true
  }

  fun redo(): Boolean {
    val next = redoStack.removeLastOrNull() ?: return false
    undoStack.addLast(textFieldValue)
    textFieldValue = next
    isDirty = (next.text != savedContent)
    refreshCursorMetrics(textChanged = true)
    canUndo = undoStack.isNotEmpty()
    canRedo = redoStack.isNotEmpty()
    return true
  }

  fun markSaved(newSavedContent: String = textFieldValue.text) {
    savedContent = newSavedContent
    isDirty = (textFieldValue.text != savedContent)
  }

  companion object {
    private const val MAX_UNDO_ENTRIES = 120
    private const val LARGE_DOCUMENT_THRESHOLD = 60_000
  }
}
