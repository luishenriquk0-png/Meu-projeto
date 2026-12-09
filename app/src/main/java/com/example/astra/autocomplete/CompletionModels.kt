package com.example.astra.autocomplete

import com.example.astra.language.LanguageId

enum class CompletionItemKind(val badge: String) {
  KEYWORD("KW"),
  TYPE("TP"),
  FUNCTION("FN"),
  VARIABLE("VR"),
  SNIPPET("SN"),
  BUILTIN("BI"),
}

data class CompletionItem(
  val label: String,
  val kind: CompletionItemKind,
  val detail: String,
  val insertText: String = label,
  val priority: Int = 50,
)

/**
 * Modelos compatíveis com protocolo LSP (Language Server Protocol)
 * para permitir integração futura com servidores externos (stdio/socket).
 */
data class LspCompletionRequest(
  val documentUri: String,
  val languageId: LanguageId,
  val line: Int,
  val character: Int,
  val prefix: String,
  val text: String,
)

data class LspCompletionResponse(
  val items: List<CompletionItem>,
  val isIncomplete: Boolean = false,
)

interface CompletionProvider {
  fun provideCompletions(request: LspCompletionRequest): LspCompletionResponse
}
