package com.example.astra.language

object CodeFormatter {

  fun format(source: String, language: LanguageDefinition, tabSize: Int = 4): String {
    if (source.isBlank()) return source
    val indentUnit = " ".repeat(tabSize)
    return when {
      language.id == LanguageId.JSON -> formatBraceBased(source, indentUnit)
      language.id == LanguageId.XML || language.id == LanguageId.HTML ->
        formatXmlLike(source, indentUnit)
      language.usesBraces -> formatBraceBased(source, indentUnit)
      else -> formatLineCleanup(source)
    }
  }

  private fun formatBraceBased(source: String, indentUnit: String): String {
    val lines = source.split('\n')
    val out = StringBuilder()
    var indentLevel = 0
    var inBlockComment = false

    for ((idx, rawLine) in lines.withIndex()) {
      val trimmed = rawLine.trim()
      if (trimmed.isEmpty()) {
        if (idx < lines.lastIndex) out.append('\n')
        continue
      }

      if (inBlockComment) {
        val currentIndent = indentUnit.repeat(indentLevel)
        out.append(currentIndent).append(trimmed)
        if (trimmed.contains("*/")) inBlockComment = false
        if (idx < lines.lastIndex) out.append('\n')
        continue
      }

      val startsWithClosing =
        trimmed.startsWith("}") || trimmed.startsWith("]") || trimmed.startsWith(")")
      if (startsWithClosing && indentLevel > 0) {
        indentLevel--
      }

      out.append(indentUnit.repeat(indentLevel)).append(trimmed)

      val delta = countNetBraceDelta(trimmed)
      if (startsWithClosing) {
        // Already decremented one leading closing brace
        indentLevel = (indentLevel + delta + 1).coerceAtLeast(0)
      } else {
        indentLevel = (indentLevel + delta).coerceAtLeast(0)
      }

      if (trimmed.contains("/*") && !trimmed.contains("*/")) {
        inBlockComment = true
      }

      if (idx < lines.lastIndex) out.append('\n')
    }
    return out.toString()
  }

  private fun formatXmlLike(source: String, indentUnit: String): String {
    val lines = source.split('\n')
    val out = StringBuilder()
    var indentLevel = 0

    for ((idx, rawLine) in lines.withIndex()) {
      val trimmed = rawLine.trim()
      if (trimmed.isEmpty()) {
        if (idx < lines.lastIndex) out.append('\n')
        continue
      }

      val isClosingTag = trimmed.startsWith("</")
      if (isClosingTag && indentLevel > 0) indentLevel--

      out.append(indentUnit.repeat(indentLevel)).append(trimmed)

      val opensTag =
        trimmed.startsWith("<") &&
          !trimmed.startsWith("</") &&
          !trimmed.startsWith("<!") &&
          !trimmed.startsWith("<?") &&
          !trimmed.endsWith("/>") &&
          !trimmed.contains("</")
      if (opensTag) indentLevel++

      if (idx < lines.lastIndex) out.append('\n')
    }
    return out.toString()
  }

  private fun formatLineCleanup(source: String): String =
    source.split('\n').joinToString("\n") { it.trimEnd() }

  private fun countNetBraceDelta(line: String): Int {
    var delta = 0
    var inSingle = false
    var inDouble = false
    var i = 0
    while (i < line.length) {
      val c = line[i]
      if (c == '\\' && (inSingle || inDouble)) {
        i += 2
        continue
      }
      if (c == '"' && !inSingle) {
        inDouble = !inDouble
      } else if (c == '\'' && !inDouble) {
        inSingle = !inSingle
      } else if (!inSingle && !inDouble) {
        if (c == '/' && i + 1 < line.length && line[i + 1] == '/') break
        when (c) {
          '{', '[', '(' -> delta++
          '}', ']', ')' -> delta--
        }
      }
      i++
    }
    return delta
  }
}
