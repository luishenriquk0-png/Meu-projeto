package com.example.astra.language

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.example.ui.theme.SyntaxPalette

/**
 * Analisador léxico incremental baseado em máquina de estados por linha.
 * Permite editar arquivos grandes reprocessando apenas as linhas modificadas
 * e as linhas subsequentes cujo estado de entrada foi alterado.
 */
class IncrementalLexer {

  fun updateLexedLines(
    text: String,
    language: LanguageDefinition,
    previousLines: List<LexedLine>,
  ): List<LexedLine> {
    val rawLines = text.split('\n')
    val result = ArrayList<LexedLine>(rawLines.size)
    var currentState = LineLexState.NORMAL

    for (index in rawLines.indices) {
      val lineText = rawLines[index]
      val hash = lineText.hashCode()
      val cached = previousLines.getOrNull(index)
      if (cached != null && cached.textHash == hash && cached.entryState == currentState) {
        result.add(cached)
        currentState = cached.exitState
      } else {
        val (tokens, nextState) = lexLine(lineText, currentState, language)
        result.add(
          LexedLine(
            text = lineText,
            textHash = hash,
            entryState = currentState,
            exitState = nextState,
            tokens = tokens,
          )
        )
        currentState = nextState
      }
    }
    return result
  }

  fun buildAnnotatedString(
    text: String,
    lexedLines: List<LexedLine>,
    palette: SyntaxPalette,
  ): AnnotatedString = buildAnnotatedString {
    append(text)
    var lineOffset = 0
    for (i in lexedLines.indices) {
      val lexed = lexedLines[i]
      val lineLen = lexed.text.length
      for (token in lexed.tokens) {
        if (token.type == TokenType.PLAIN) continue
        val start = (lineOffset + token.startInLine).coerceIn(0, text.length)
        val end = (lineOffset + token.endInLine).coerceIn(start, text.length)
        if (start < end) {
          addStyle(SpanStyle(color = colorForToken(token.type, palette)), start, end)
        }
      }
      lineOffset += lineLen + 1 // +1 for '\n'
    }
  }

  private fun colorForToken(type: TokenType, palette: SyntaxPalette) =
    when (type) {
      TokenType.KEYWORD -> palette.keyword
      TokenType.TYPE -> palette.type
      TokenType.FUNCTION -> palette.function
      TokenType.VARIABLE -> palette.variable
      TokenType.STRING -> palette.string
      TokenType.COMMENT -> palette.comment
      TokenType.NUMBER -> palette.number
      TokenType.OPERATOR -> palette.operator
      TokenType.DIRECTIVE -> palette.directive
      TokenType.PUNCTUATION -> palette.punctuation
      TokenType.PLAIN -> palette.variable
    }

  private fun lexLine(
    line: String,
    entryState: LineLexState,
    language: LanguageDefinition,
  ): Pair<List<SyntaxToken>, LineLexState> {
    if (line.isEmpty()) return emptyList<SyntaxToken>() to entryState

    if (language.id == LanguageId.MARKDOWN) {
      return lexMarkdownLine(line, entryState)
    }

    val tokens = mutableListOf<SyntaxToken>()
    val len = line.length
    var i = 0
    var state = entryState
    var previousIdentifier: String? = null

    while (i < len) {
      when (state) {
        LineLexState.IN_BLOCK_COMMENT -> {
          val endIdx = line.indexOf("*/", i)
          if (endIdx >= 0) {
            tokens.add(SyntaxToken(i, endIdx + 2, TokenType.COMMENT))
            i = endIdx + 2
            state = LineLexState.NORMAL
          } else {
            tokens.add(SyntaxToken(i, len, TokenType.COMMENT))
            i = len
          }
        }
        LineLexState.IN_HTML_COMMENT -> {
          val endIdx = line.indexOf("-->", i)
          if (endIdx >= 0) {
            tokens.add(SyntaxToken(i, endIdx + 3, TokenType.COMMENT))
            i = endIdx + 3
            state = LineLexState.NORMAL
          } else {
            tokens.add(SyntaxToken(i, len, TokenType.COMMENT))
            i = len
          }
        }
        LineLexState.IN_TRIPLE_DOUBLE_STRING -> {
          val endIdx = line.indexOf("\"\"\"", i)
          if (endIdx >= 0) {
            tokens.add(SyntaxToken(i, endIdx + 3, TokenType.STRING))
            i = endIdx + 3
            state = LineLexState.NORMAL
          } else {
            tokens.add(SyntaxToken(i, len, TokenType.STRING))
            i = len
          }
        }
        LineLexState.IN_TRIPLE_SINGLE_STRING -> {
          val endIdx = line.indexOf("'''", i)
          if (endIdx >= 0) {
            tokens.add(SyntaxToken(i, endIdx + 3, TokenType.STRING))
            i = endIdx + 3
            state = LineLexState.NORMAL
          } else {
            tokens.add(SyntaxToken(i, len, TokenType.STRING))
            i = len
          }
        }
        LineLexState.NORMAL -> {
          val ch = line[i]
          if (ch.isWhitespace()) {
            i++
            continue
          }

          // Comments
          if (
            language.commentStyle == CommentStyle.C_STYLE &&
              i + 1 < len &&
              ch == '/' &&
              line[i + 1] == '/'
          ) {
            tokens.add(SyntaxToken(i, len, TokenType.COMMENT))
            break
          }
          if (
            (language.commentStyle == CommentStyle.C_STYLE ||
              language.commentStyle == CommentStyle.SQL_STYLE) &&
              i + 1 < len &&
              ch == '/' &&
              line[i + 1] == '*'
          ) {
            val endIdx = line.indexOf("*/", i + 2)
            if (endIdx >= 0) {
              tokens.add(SyntaxToken(i, endIdx + 2, TokenType.COMMENT))
              i = endIdx + 2
            } else {
              tokens.add(SyntaxToken(i, len, TokenType.COMMENT))
              state = LineLexState.IN_BLOCK_COMMENT
              break
            }
            continue
          }
          if (language.commentStyle == CommentStyle.HASH && ch == '#') {
            if (i == 0 && line.startsWith("#!")) {
              tokens.add(SyntaxToken(0, len, TokenType.DIRECTIVE))
            } else {
              tokens.add(SyntaxToken(i, len, TokenType.COMMENT))
            }
            break
          }
          if (
            language.commentStyle == CommentStyle.SQL_STYLE &&
              i + 1 < len &&
              ch == '-' &&
              line[i + 1] == '-'
          ) {
            tokens.add(SyntaxToken(i, len, TokenType.COMMENT))
            break
          }
          if (
            language.commentStyle == CommentStyle.XML_STYLE &&
              line.startsWith("<!--", i)
          ) {
            val endIdx = line.indexOf("-->", i + 4)
            if (endIdx >= 0) {
              tokens.add(SyntaxToken(i, endIdx + 3, TokenType.COMMENT))
              i = endIdx + 3
            } else {
              tokens.add(SyntaxToken(i, len, TokenType.COMMENT))
              state = LineLexState.IN_HTML_COMMENT
              break
            }
            continue
          }

          // C/C++ preprocessor directive or annotations
          if (ch == '#' && language.id == LanguageId.C_CPP) {
            var end = i + 1
            while (end < len && (line[end].isLetterOrDigit() || line[end] == '_')) end++
            tokens.add(SyntaxToken(i, end, TokenType.DIRECTIVE))
            i = end
            continue
          }
          if (ch == '@') {
            var end = i + 1
            while (end < len && (line[end].isLetterOrDigit() || line[end] == '_')) end++
            tokens.add(SyntaxToken(i, end, TokenType.DIRECTIVE))
            i = end
            continue
          }

          // Triple-quoted strings
          if (language.supportsTripleQuotes && line.startsWith("\"\"\"", i)) {
            val endIdx = line.indexOf("\"\"\"", i + 3)
            if (endIdx >= 0) {
              tokens.add(SyntaxToken(i, endIdx + 3, TokenType.STRING))
              i = endIdx + 3
            } else {
              tokens.add(SyntaxToken(i, len, TokenType.STRING))
              state = LineLexState.IN_TRIPLE_DOUBLE_STRING
              break
            }
            continue
          }
          if (language.supportsTripleQuotes && line.startsWith("'''", i)) {
            val endIdx = line.indexOf("'''", i + 3)
            if (endIdx >= 0) {
              tokens.add(SyntaxToken(i, endIdx + 3, TokenType.STRING))
              i = endIdx + 3
            } else {
              tokens.add(SyntaxToken(i, len, TokenType.STRING))
              state = LineLexState.IN_TRIPLE_SINGLE_STRING
              break
            }
            continue
          }

          // Strings
          if (ch == '"' || ch == '\'' || (ch == '`' && language.supportsBacktickString)) {
            val quote = ch
            var end = i + 1
            while (end < len) {
              val c = line[end]
              if (c == '\\' && end + 1 < len) {
                end += 2
              } else if (c == quote) {
                end++
                break
              } else {
                end++
              }
            }
            // Distinguish JSON keys from string values
            val isJsonKey =
              language.id == LanguageId.JSON &&
                quote == '"' &&
                nextNonWhitespaceChar(line, end) == ':'
            tokens.add(
              SyntaxToken(i, end, if (isJsonKey) TokenType.DIRECTIVE else TokenType.STRING)
            )
            i = end
            continue
          }

          // HTML / XML tags
          if ((language.id == LanguageId.HTML || language.id == LanguageId.XML) && ch == '<') {
            var end = i + 1
            if (end < len && (line[end] == '/' || line[end] == '!')) end++
            while (
              end < len &&
                (line[end].isLetterOrDigit() || line[end] == '-' || line[end] == '_' || line[end] == ':')
            ) {
              end++
            }
            tokens.add(SyntaxToken(i, end, TokenType.KEYWORD))
            i = end
            continue
          }

          // Numbers
          if (ch.isDigit() || (ch == '.' && i + 1 < len && line[i + 1].isDigit())) {
            var end = i
            if (ch == '0' && i + 1 < len && (line[i + 1] == 'x' || line[i + 1] == 'X')) {
              end += 2
              while (end < len && (line[end].isHexDigit() || line[end] == '_')) end++
            } else if (ch == '0' && i + 1 < len && (line[i + 1] == 'b' || line[i + 1] == 'B')) {
              end += 2
              while (end < len && (line[end] == '0' || line[end] == '1' || line[end] == '_')) end++
            } else {
              while (
                end < len &&
                  (line[end].isDigit() ||
                    line[end] == '.' ||
                    line[end] == '_' ||
                    line[end] == 'e' ||
                    line[end] == 'E')
              ) {
                if (
                  (line[end] == 'e' || line[end] == 'E') &&
                    end + 1 < len &&
                    (line[end + 1] == '+' || line[end + 1] == '-')
                ) {
                  end += 2
                } else {
                  end++
                }
              }
              if (end < len && line[end] in charArrayOf('f', 'F', 'L', 'l', 'u', 'U')) end++
            }
            tokens.add(SyntaxToken(i, end, TokenType.NUMBER))
            i = end
            previousIdentifier = null
            continue
          }

          // Identifiers & Keywords
          if (ch.isLetter() || ch == '_' || (ch == '$' && language.id == LanguageId.SHELL)) {
            var end = i + 1
            while (
              end < len &&
                (line[end].isLetterOrDigit() ||
                  line[end] == '_' ||
                  (language.id == LanguageId.CSS && line[end] == '-'))
            ) {
              end++
            }
            val word = line.substring(i, end)
            val nextChar = nextNonWhitespaceChar(line, end)
            val tokenType =
              when {
                word in language.keywords -> TokenType.KEYWORD
                word in language.types -> TokenType.TYPE
                word in language.builtins -> TokenType.FUNCTION
                word in language.directives -> TokenType.DIRECTIVE
                previousIdentifier in DECLARATION_FUNC_KEYWORDS -> TokenType.FUNCTION
                previousIdentifier in DECLARATION_TYPE_KEYWORDS -> TokenType.TYPE
                previousIdentifier in DECLARATION_VAR_KEYWORDS -> TokenType.VARIABLE
                nextChar == '(' -> TokenType.FUNCTION
                word.firstOrNull()?.isUpperCase() == true && word.any { it.isLowerCase() } ->
                  TokenType.TYPE
                else -> TokenType.VARIABLE
              }
            tokens.add(SyntaxToken(i, end, tokenType))
            previousIdentifier = word
            i = end
            continue
          }

          // Operators
          if (ch in OPERATOR_CHARS) {
            var end = i + 1
            while (end < len && line[end] in OPERATOR_CHARS && end - i < 3) end++
            tokens.add(SyntaxToken(i, end, TokenType.OPERATOR))
            i = end
            previousIdentifier = null
            continue
          }

          // Punctuation
          if (ch in PUNCTUATION_CHARS) {
            tokens.add(SyntaxToken(i, i + 1, TokenType.PUNCTUATION))
            i++
            if (ch != '.') previousIdentifier = null
            continue
          }

          i++
        }
      }
    }

    return tokens to state
  }

  private fun lexMarkdownLine(
    line: String,
    entryState: LineLexState,
  ): Pair<List<SyntaxToken>, LineLexState> {
    val trimmed = line.trimStart()
    if (trimmed.startsWith("```")) {
      val next =
        if (entryState == LineLexState.IN_BLOCK_COMMENT) LineLexState.NORMAL
        else LineLexState.IN_BLOCK_COMMENT
      return listOf(SyntaxToken(0, line.length, TokenType.DIRECTIVE)) to next
    }
    if (entryState == LineLexState.IN_BLOCK_COMMENT) {
      return listOf(SyntaxToken(0, line.length, TokenType.STRING)) to entryState
    }
    val tokens = mutableListOf<SyntaxToken>()
    if (trimmed.startsWith("#")) {
      tokens.add(SyntaxToken(0, line.length, TokenType.KEYWORD))
    } else if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
      val idx = line.indexOfFirst { it == '-' || it == '*' }
      tokens.add(SyntaxToken(idx, idx + 1, TokenType.OPERATOR))
    }
    var i = 0
    while (i < line.length) {
      if (line[i] == '`') {
        val end = line.indexOf('`', i + 1)
        if (end > i) {
          tokens.add(SyntaxToken(i, end + 1, TokenType.STRING))
          i = end + 1
          continue
        }
      }
      i++
    }
    return tokens to LineLexState.NORMAL
  }

  private fun nextNonWhitespaceChar(line: String, startIndex: Int): Char? {
    var idx = startIndex
    while (idx < line.length) {
      if (!line[idx].isWhitespace()) return line[idx]
      idx++
    }
    return null
  }

  private fun Char.isHexDigit(): Boolean =
    this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

  companion object {
    private val OPERATOR_CHARS = charArrayOf('+', '-', '*', '/', '=', '!', '<', '>', '&', '|', '%', '^', '~', '?')
    private val PUNCTUATION_CHARS = charArrayOf('(', ')', '{', '}', '[', ']', ';', ',', '.', ':')
    private val DECLARATION_FUNC_KEYWORDS = setOf("fun", "def", "function")
    private val DECLARATION_TYPE_KEYWORDS = setOf("class", "interface", "object", "enum", "struct", "typealias")
    private val DECLARATION_VAR_KEYWORDS = setOf("val", "var", "const", "let")
  }
}
