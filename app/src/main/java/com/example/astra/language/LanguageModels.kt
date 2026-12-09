package com.example.astra.language

enum class LanguageId(val id: String, val displayName: String) {
  KOTLIN("kotlin", "Kotlin"),
  JAVA("java", "Java"),
  PYTHON("python", "Python"),
  JAVASCRIPT("javascript", "JavaScript"),
  TYPESCRIPT("typescript", "TypeScript"),
  C_CPP("cpp", "C / C++"),
  SHELL("shell", "Shell"),
  HTML("html", "HTML"),
  XML("xml", "XML"),
  CSS("css", "CSS"),
  JSON("json", "JSON"),
  SQL("sql", "SQL"),
  MARKDOWN("markdown", "Markdown"),
  YAML("yaml", "YAML"),
  PLAIN_TEXT("text", "Texto"),
}

enum class TokenType {
  KEYWORD,
  TYPE,
  FUNCTION,
  VARIABLE,
  STRING,
  COMMENT,
  NUMBER,
  OPERATOR,
  DIRECTIVE,
  PUNCTUATION,
  PLAIN,
}

data class SyntaxToken(
  val startInLine: Int,
  val endInLine: Int,
  val type: TokenType,
)

enum class LineLexState {
  NORMAL,
  IN_BLOCK_COMMENT,
  IN_HTML_COMMENT,
  IN_TRIPLE_DOUBLE_STRING,
  IN_TRIPLE_SINGLE_STRING,
}

data class LexedLine(
  val text: String,
  val textHash: Int,
  val entryState: LineLexState,
  val exitState: LineLexState,
  val tokens: List<SyntaxToken>,
)

enum class CommentStyle {
  C_STYLE, // // and /* */
  HASH, // #
  SQL_STYLE, // -- and /* */
  XML_STYLE, // <!-- -->
  NONE,
}

data class LanguageDefinition(
  val id: LanguageId,
  val extensions: Set<String>,
  val commentStyle: CommentStyle,
  val lineCommentPrefix: String?,
  val keywords: Set<String>,
  val types: Set<String>,
  val builtins: Set<String>,
  val directives: Set<String> = emptySet(),
  val supportsTripleQuotes: Boolean = false,
  val supportsBacktickString: Boolean = false,
  val usesBraces: Boolean = true,
  val indentAfterColon: Boolean = false,
  val snippets: Map<String, String> = emptyMap(),
)
