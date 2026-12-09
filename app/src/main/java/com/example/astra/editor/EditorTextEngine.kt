package com.example.astra.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.astra.language.CommentStyle
import com.example.astra.language.LanguageDefinition
import com.example.astra.settings.EditorSettings

data class TextSearchRange(
  val start: Int,
  val end: Int,
)

object EditorTextEngine {

  private val openToClose = mapOf('(' to ')', '[' to ']', '{' to '}', '"' to '"', '\'' to '\'')
  private val closeChars = setOf(')', ']', '}', '"', '\'')

  fun processTextEdit(
    oldValue: TextFieldValue,
    newValue: TextFieldValue,
    language: LanguageDefinition,
    settings: EditorSettings,
  ): TextFieldValue {
    val oldText = oldValue.text
    val newText = newValue.text

    // Only single-cursor insertions/deletions get smart typing transforms
    if (!newValue.selection.collapsed) return newValue

    val delta = newText.length - oldText.length
    val cursor = newValue.selection.start

    // 1. Smart Enter: auto-indent & split {|}
    if (delta == 1 && cursor > 0 && newText[cursor - 1] == '\n' && settings.autoIndent) {
      if (
        oldValue.selection.collapsed &&
          oldValue.selection.start == cursor - 1 &&
          cursor - 1 <= oldText.length
      ) {
        return handleSmartEnter(oldText, cursor - 1, language, settings.tabSize)
      }
    }

    // 2. Smart Backspace for empty bracket/quote pairs: "(|)" -> "|"
    if (delta == -1 && settings.autoCloseBrackets && oldValue.selection.collapsed) {
      val delPos = newValue.selection.start
      if (delPos >= 0 && delPos < oldText.length && delPos < newText.length) {
        val deletedChar = oldText[delPos]
        val expectedClose = openToClose[deletedChar]
        if (expectedClose != null && newText[delPos] == expectedClose) {
          val updated = newText.removeRange(delPos, delPos + 1)
          return TextFieldValue(text = updated, selection = TextRange(delPos))
        }
      }
    }

    // 3. Auto-close or skip-over on single character insertion
    if (delta == 1 && settings.autoCloseBrackets && cursor > 0 && oldValue.selection.collapsed) {
      val inserted = newText[cursor - 1]
      val afterChar = newText.getOrNull(cursor)

      // Skip-over if typing a closing char that already matches the next char
      if (inserted in closeChars && afterChar == inserted) {
        // Undo the duplicate insertion by reverting to oldText and advancing cursor
        if (
          inserted != '"' && inserted != '\'' ||
            (cursor >= 2 && newText[cursor - 2] != '\\')
        ) {
          return TextFieldValue(text = oldText, selection = TextRange(cursor))
        }
      }

      // Auto-close opening char
      val closer = openToClose[inserted]
      if (closer != null) {
        val shouldAutoClose =
          when {
            inserted == '"' || inserted == '\'' -> {
              val prevChar = newText.getOrNull(cursor - 2)
              (prevChar == null || !prevChar.isLetterOrDigit() && prevChar != '\\') &&
                (afterChar == null || afterChar.isWhitespace() || afterChar in setOf(')', ']', '}', ',', ';', ':'))
            }
            else -> {
              afterChar == null || afterChar.isWhitespace() || afterChar in setOf(')', ']', '}', ',', ';', ':')
            }
          }
        if (shouldAutoClose) {
          val updated =
            StringBuilder(newText.length + 1)
              .append(newText, 0, cursor)
              .append(closer)
              .append(newText, cursor, newText.length)
              .toString()
          return TextFieldValue(text = updated, selection = TextRange(cursor))
        }
      }
    }

    return newValue
  }

  private fun handleSmartEnter(
    oldText: String,
    insertAt: Int,
    language: LanguageDefinition,
    tabSize: Int,
  ): TextFieldValue {
    val lineStart = oldText.lastIndexOf('\n', (insertAt - 1).coerceAtLeast(0)).let {
      if (insertAt == 0 || it < 0) 0 else it + 1
    }
    val lineBeforeCursor = oldText.substring(lineStart, insertAt)
    val baseIndent = lineBeforeCursor.takeWhile { it == ' ' || it == '\t' }
    val trimmedBefore = lineBeforeCursor.trimEnd()
    val indentUnit = " ".repeat(tabSize)

    val charBefore = trimmedBefore.lastOrNull()
    val charAfter = oldText.getOrNull(insertAt)

    // Split pair like {|} or (|)
    val isBracketSplit =
      (charBefore == '{' && charAfter == '}') ||
        (charBefore == '(' && charAfter == ')') ||
        (charBefore == '[' && charAfter == ']')

    if (isBracketSplit) {
      val innerIndent = baseIndent + indentUnit
      val insertion = "\n$innerIndent\n$baseIndent"
      val resultText =
        StringBuilder(oldText.length + insertion.length)
          .append(oldText, 0, insertAt)
          .append(insertion)
          .append(oldText, insertAt, oldText.length)
          .toString()
      val newCursor = insertAt + 1 + innerIndent.length
      return TextFieldValue(text = resultText, selection = TextRange(newCursor))
    }

    val shouldIncreaseIndent =
      charBefore in setOf('{', '(', '[') ||
        (language.indentAfterColon && charBefore == ':')

    val nextIndent = if (shouldIncreaseIndent) baseIndent + indentUnit else baseIndent
    val insertion = "\n$nextIndent"
    val resultText =
      StringBuilder(oldText.length + insertion.length)
        .append(oldText, 0, insertAt)
        .append(insertion)
        .append(oldText, insertAt, oldText.length)
        .toString()
    val newCursor = insertAt + insertion.length
    return TextFieldValue(text = resultText, selection = TextRange(newCursor))
  }

  fun computeLineAndColumn(text: String, offset: Int): Pair<Int, Int> {
    val safeOffset = offset.coerceIn(0, text.length)
    var line = 1
    var lastLineStart = 0
    for (i in 0 until safeOffset) {
      if (text[i] == '\n') {
        line++
        lastLineStart = i + 1
      }
    }
    val col = (safeOffset - lastLineStart) + 1
    return line to col
  }

  fun computeLineStartOffsets(text: String): IntArray {
    var count = 1
    for (i in text.indices) {
      if (text[i] == '\n') count++
    }
    val offsets = IntArray(count)
    offsets[0] = 0
    var idx = 1
    for (i in text.indices) {
      if (text[i] == '\n') {
        offsets[idx++] = i + 1
      }
    }
    return offsets
  }

  fun offsetForLine(text: String, targetLineOneBased: Int): Int {
    if (targetLineOneBased <= 1) return 0
    var currentLine = 1
    for (i in text.indices) {
      if (text[i] == '\n') {
        currentLine++
        if (currentLine == targetLineOneBased) return (i + 1).coerceAtMost(text.length)
      }
    }
    return text.length
  }

  // Bracket matching is a visual convenience; keep it bounded on mobile CPUs.
  private const val MAX_BRACKET_SCAN = 2_048

  fun findMatchingBrackets(text: String, cursorOffset: Int): Pair<Int, Int>? {
    if (text.isEmpty()) return null
    val candidates = listOf(cursorOffset - 1, cursorOffset).filter { it in text.indices }
    for (pos in candidates) {
      val ch = text[pos]
      when (ch) {
        '(', '[', '{' -> {
          val close = openToClose.getValue(ch)
          var depth = 0
          var i = pos
          // Cap the scan so a cursor on an unbalanced bracket never walks a huge file per keystroke
          val limit = minOf(text.length, pos + MAX_BRACKET_SCAN)
          while (i < limit) {
            if (text[i] == ch) depth++
            else if (text[i] == close) {
              depth--
              if (depth == 0) return pos to i
            }
            i++
          }
        }
        ')', ']', '}' -> {
          val open =
            when (ch) {
              ')' -> '('
              ']' -> '['
              else -> '{'
            }
          var depth = 0
          var i = pos
          val limit = maxOf(0, pos - MAX_BRACKET_SCAN)
          while (i >= limit) {
            if (text[i] == ch) depth++
            else if (text[i] == open) {
              depth--
              if (depth == 0) return i to pos
            }
            i--
          }
        }
      }
    }
    return null
  }

  fun insertSymbolOrWrap(
    value: TextFieldValue,
    symbol: String,
    tabSize: Int,
  ): TextFieldValue {
    val text = value.text
    val start = value.selection.min.coerceIn(0, text.length)
    val end = value.selection.max.coerceIn(0, text.length)

    if (symbol == "Tab") {
      val spaces = " ".repeat(tabSize)
      val updated = text.replaceRange(start, end, spaces)
      return TextFieldValue(updated, TextRange(start + spaces.length))
    }

    // Wrap selected text if symbol is an opener
    if (start < end && symbol.length == 1) {
      val opener = symbol[0]
      val closer = openToClose[opener]
      if (closer != null) {
        val selected = text.substring(start, end)
        val wrapped = "$opener$selected$closer"
        val updated = text.replaceRange(start, end, wrapped)
        return TextFieldValue(updated, TextRange(start + 1, end + 1))
      }
    }

    // Auto-pair if single opener with empty selection
    if (start == end && symbol.length == 1) {
      val opener = symbol[0]
      val closer = openToClose[opener]
      if (closer != null && opener in setOf('(', '[', '{', '"', '\'')) {
        val updated = text.replaceRange(start, end, "$opener$closer")
        return TextFieldValue(updated, TextRange(start + 1))
      }
    }

    val updated = text.replaceRange(start, end, symbol)
    return TextFieldValue(updated, TextRange(start + symbol.length))
  }

  fun selectCurrentLine(value: TextFieldValue): TextFieldValue {
    val text = value.text
    val pos = value.selection.start.coerceIn(0, text.length)
    val lineStart = text.lastIndexOf('\n', (pos - 1).coerceAtLeast(0)).let { if (pos == 0 || it < 0) 0 else it + 1 }
    val lineEnd = text.indexOf('\n', pos).let { if (it < 0) text.length else it }
    return value.copy(selection = TextRange(lineStart, lineEnd))
  }

  fun selectWordAtCursor(value: TextFieldValue): TextFieldValue {
    val text = value.text
    if (text.isEmpty()) return value
    val pos = value.selection.start.coerceIn(0, text.length)
    fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '_'
    var start = pos
    var end = pos
    while (start > 0 && isWordChar(text[start - 1])) start--
    while (end < text.length && isWordChar(text[end])) end++
    return if (start < end) value.copy(selection = TextRange(start, end)) else value
  }

  fun duplicateCurrentLine(value: TextFieldValue): TextFieldValue {
    val text = value.text
    val pos = value.selection.start.coerceIn(0, text.length)
    val lineStart = text.lastIndexOf('\n', (pos - 1).coerceAtLeast(0)).let { if (pos == 0 || it < 0) 0 else it + 1 }
    val lineEnd = text.indexOf('\n', pos).let { if (it < 0) text.length else it }
    val line = text.substring(lineStart, lineEnd)
    val updated =
      StringBuilder(text.length + line.length + 1)
        .append(text, 0, lineEnd)
        .append('\n')
        .append(line)
        .append(text, lineEnd, text.length)
        .toString()
    val newCursor = (pos + line.length + 1).coerceAtMost(updated.length)
    return TextFieldValue(updated, TextRange(newCursor))
  }

  fun toggleLineComment(value: TextFieldValue, language: LanguageDefinition): TextFieldValue {
    val prefix =
      language.lineCommentPrefix
        ?: when (language.commentStyle) {
          CommentStyle.XML_STYLE -> "<!--"
          else -> "//"
        }
    val isXml = language.commentStyle == CommentStyle.XML_STYLE && language.lineCommentPrefix == null

    val text = value.text
    val selMin = value.selection.min.coerceIn(0, text.length)
    val selMax = value.selection.max.coerceIn(0, text.length)
    val blockStart = text.lastIndexOf('\n', (selMin - 1).coerceAtLeast(0)).let { if (selMin == 0 || it < 0) 0 else it + 1 }
    val blockEnd = text.indexOf('\n', selMax).let { if (it < 0) text.length else it }

    val selectedBlock = text.substring(blockStart, blockEnd)
    val lines = selectedBlock.split('\n')
    val allCommented =
      lines.filter { it.isNotBlank() }.all { line ->
        val t = line.trimStart()
        if (isXml) t.startsWith("<!--") && line.trimEnd().endsWith("-->")
        else t.startsWith(prefix)
      }

    val transformedLines =
      lines.map { line ->
        if (line.isBlank()) {
          line
        } else if (allCommented) {
          val indent = line.takeWhile { it.isWhitespace() }
          val rest = line.substring(indent.length)
          if (isXml) {
            indent + rest.removePrefix("<!--").removeSuffix("-->").trim()
          } else {
            val withoutPrefix = rest.removePrefix(prefix)
            indent + if (withoutPrefix.startsWith(" ")) withoutPrefix.substring(1) else withoutPrefix
          }
        } else {
          val indent = line.takeWhile { it.isWhitespace() }
          val rest = line.substring(indent.length)
          if (isXml) "$indent<!-- $rest -->" else "$indent$prefix $rest"
        }
      }

    val replacement = transformedLines.joinToString("\n")
    val updated = text.replaceRange(blockStart, blockEnd, replacement)
    return TextFieldValue(updated, TextRange(blockStart, blockStart + replacement.length))
  }

  fun findAllOccurrences(
    text: String,
    query: String,
    caseSensitive: Boolean = false,
    maxResults: Int = 300,
  ): List<TextSearchRange> {
    if (query.isEmpty() || text.isEmpty()) return emptyList()
    val results = mutableListOf<TextSearchRange>()
    var idx = text.indexOf(query, startIndex = 0, ignoreCase = !caseSensitive)
    while (idx >= 0) {
      results.add(TextSearchRange(idx, idx + query.length))
      idx = text.indexOf(query, startIndex = idx + query.length.coerceAtLeast(1), ignoreCase = !caseSensitive)
      if (results.size >= maxResults) break
    }
    return results
  }

  fun replaceAllOccurrences(
    text: String,
    query: String,
    replacement: String,
    caseSensitive: Boolean = false,
  ): Pair<String, Int> {
    if (query.isEmpty()) return text to 0
    val matches = findAllOccurrences(text, query, caseSensitive, maxResults = Int.MAX_VALUE)
    if (matches.isEmpty()) return text to 0
    val sb = StringBuilder(text.length)
    var lastEnd = 0
    for (m in matches) {
      sb.append(text, lastEnd, m.start)
      sb.append(replacement)
      lastEnd = m.end
    }
    sb.append(text, lastEnd, text.length)
    return sb.toString() to matches.size
  }
}
