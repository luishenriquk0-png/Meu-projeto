package com.example.astra.autocomplete

import com.example.astra.language.LanguageRegistry

class AstraCompletionEngine : CompletionProvider {

  override fun provideCompletions(request: LspCompletionRequest): LspCompletionResponse {
    val prefix = request.prefix
    if (prefix.isEmpty()) return LspCompletionResponse(emptyList())

    val language =
      LanguageRegistry.definitions[request.languageId]
        ?: return LspCompletionResponse(emptyList())

    val candidates = LinkedHashMap<String, CompletionItem>()
    val lowerPrefix = prefix.lowercase()

    // 1. Símbolos reais declarados no arquivo atual (maior prioridade)
    val symbols = SymbolExtractor.extractSymbols(request.text, language)
    for (sym in symbols) {
      if (sym.name != prefix && sym.name.lowercase().startsWith(lowerPrefix)) {
        val insert =
          if (sym.kind == CompletionItemKind.FUNCTION && !sym.name.endsWith(")")) "${sym.name}()"
          else sym.name
        candidates[sym.name] =
          CompletionItem(
            label = sym.name,
            kind = sym.kind,
            detail = sym.detail,
            insertText = insert,
            priority = 10,
          )
      }
    }

    // 2. Snippets estruturais da linguagem
    for ((trigger, body) in language.snippets) {
      if (trigger.lowercase().startsWith(lowerPrefix)) {
        candidates.putIfAbsent(
          "snippet:$trigger",
          CompletionItem(
            label = trigger,
            kind = CompletionItemKind.SNIPPET,
            detail = "estrutura $trigger",
            insertText = body,
            priority = 20,
          ),
        )
      }
    }

    // 3. Funções nativas / builtins
    for (builtin in language.builtins) {
      if (builtin.lowercase().startsWith(lowerPrefix)) {
        candidates.putIfAbsent(
          builtin,
          CompletionItem(
            label = builtin,
            kind = CompletionItemKind.BUILTIN,
            detail = "nativo",
            insertText = builtin,
            priority = 30,
          ),
        )
      }
    }

    // 4. Tipos
    for (typeName in language.types) {
      if (typeName.lowercase().startsWith(lowerPrefix)) {
        candidates.putIfAbsent(
          typeName,
          CompletionItem(
            label = typeName,
            kind = CompletionItemKind.TYPE,
            detail = "tipo",
            insertText = typeName,
            priority = 35,
          ),
        )
      }
    }

    // 5. Palavras reservadas
    for (kw in language.keywords) {
      if (kw.lowercase().startsWith(lowerPrefix)) {
        candidates.putIfAbsent(
          kw,
          CompletionItem(
            label = kw,
            kind = CompletionItemKind.KEYWORD,
            detail = "palavra-chave",
            insertText = kw,
            priority = 40,
          ),
        )
      }
    }

    // 6. Diretivas
    for (dir in language.directives) {
      if (dir.lowercase().startsWith(lowerPrefix)) {
        candidates.putIfAbsent(
          dir,
          CompletionItem(
            label = dir,
            kind = CompletionItemKind.KEYWORD,
            detail = "diretiva",
            insertText = dir,
            priority = 45,
          ),
        )
      }
    }

    val sorted =
      candidates.values
        .sortedWith(compareBy<CompletionItem> { it.priority }.thenBy { it.label.lowercase() })
        .take(20)

    return LspCompletionResponse(items = sorted, isIncomplete = false)
  }

  fun extractIdentifierPrefix(text: String, cursorOffset: Int): Pair<String, Int> {
    if (cursorOffset <= 0 || cursorOffset > text.length) return "" to cursorOffset
    var start = cursorOffset
    while (start > 0) {
      val c = text[start - 1]
      if (c.isLetterOrDigit() || c == '_' || c == '#' || c == '.') {
        start--
      } else {
        break
      }
    }
    val raw = text.substring(start, cursorOffset)
    val dotIdx = raw.lastIndexOf('.')
    return if (dotIdx >= 0 && dotIdx < raw.length - 1) {
      raw.substring(dotIdx + 1) to (start + dotIdx + 1)
    } else if (dotIdx == raw.length - 1) {
      "" to cursorOffset
    } else {
      raw to start
    }
  }
}
