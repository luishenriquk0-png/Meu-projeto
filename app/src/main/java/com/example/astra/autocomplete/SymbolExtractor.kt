package com.example.astra.autocomplete

import com.example.astra.language.LanguageDefinition
import com.example.astra.language.LanguageId

data class ExtractedSymbol(
  val name: String,
  val kind: CompletionItemKind,
  val detail: String,
)

object SymbolExtractor {

  private val ktFuncRegex = Regex("""\bfun\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)""")
  private val ktVarRegex = Regex("""\b(?:val|var|const\s+val)\s+([A-Za-z_][A-Za-z0-9_]*)""")
  private val ktTypeRegex = Regex("""\b(?:class|interface|object|enum\s+class|typealias)\s+([A-Za-z_][A-Za-z0-9_]*)""")

  private val pyFuncRegex = Regex("""\bdef\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)""")
  private val pyClassRegex = Regex("""\bclass\s+([A-Za-z_][A-Za-z0-9_]*)""")
  private val pyAssignRegex = Regex("""^([A-Za-z_][A-Za-z0-9_]*)\s*=(?!=)""")

  private val jsFuncRegex = Regex("""\bfunction\s+([A-Za-z_$][A-Za-z0-9_$]*)\s*\(([^)]*)\)""")
  private val jsVarRegex = Regex("""\b(?:const|let|var)\s+([A-Za-z_$][A-Za-z0-9_$]*)""")
  private val jsTypeRegex = Regex("""\b(?:class|interface|type|enum)\s+([A-Za-z_$][A-Za-z0-9_$]*)""")

  private val cFuncRegex = Regex("""\b[A-Za-z_][A-Za-z0-9_:*&<> ]+\s+([A-Za-z_][A-Za-z0-9_]*)\s*\(([^)]*)\)\s*\{""")
  private val cDefineRegex = Regex("""^#define\s+([A-Za-z_][A-Za-z0-9_]*)""")

  private val shFuncRegex = Regex("""^(?:function\s+)?([A-Za-z_][A-Za-z0-9_]*)\s*\(\s*\)\s*\{""")
  private val shVarRegex = Regex("""^(?:export\s+|local\s+)?([A-Za-z_][A-Za-z0-9_]*)=""")

  fun extractSymbols(text: String, language: LanguageDefinition): List<ExtractedSymbol> {
    val symbols = LinkedHashMap<String, ExtractedSymbol>()

    when (language.id) {
      LanguageId.KOTLIN, LanguageId.JAVA -> {
        ktFuncRegex.findAll(text).forEach { m ->
          val name = m.groupValues[1]
          val params = m.groupValues[2].trim().take(36)
          symbols[name] = ExtractedSymbol(name, CompletionItemKind.FUNCTION, "$name($params)")
        }
        ktTypeRegex.findAll(text).forEach { m ->
          val name = m.groupValues[1]
          symbols[name] = ExtractedSymbol(name, CompletionItemKind.TYPE, "tipo $name")
        }
        ktVarRegex.findAll(text).forEach { m ->
          val name = m.groupValues[1]
          symbols.putIfAbsent(name, ExtractedSymbol(name, CompletionItemKind.VARIABLE, "variavel"))
        }
      }
      LanguageId.PYTHON -> {
        pyFuncRegex.findAll(text).forEach { m ->
          val name = m.groupValues[1]
          val params = m.groupValues[2].trim().take(36)
          symbols[name] = ExtractedSymbol(name, CompletionItemKind.FUNCTION, "def $name($params)")
        }
        pyClassRegex.findAll(text).forEach { m ->
          val name = m.groupValues[1]
          symbols[name] = ExtractedSymbol(name, CompletionItemKind.TYPE, "class $name")
        }
        text.lineSequence().forEach { raw ->
          pyAssignRegex.find(raw.trim())?.let { m ->
            val name = m.groupValues[1]
            symbols.putIfAbsent(name, ExtractedSymbol(name, CompletionItemKind.VARIABLE, "variavel"))
          }
        }
      }
      LanguageId.JAVASCRIPT, LanguageId.TYPESCRIPT -> {
        jsFuncRegex.findAll(text).forEach { m ->
          val name = m.groupValues[1]
          val params = m.groupValues[2].trim().take(36)
          symbols[name] = ExtractedSymbol(name, CompletionItemKind.FUNCTION, "fn $name($params)")
        }
        jsTypeRegex.findAll(text).forEach { m ->
          val name = m.groupValues[1]
          symbols[name] = ExtractedSymbol(name, CompletionItemKind.TYPE, "tipo $name")
        }
        jsVarRegex.findAll(text).forEach { m ->
          val name = m.groupValues[1]
          symbols.putIfAbsent(name, ExtractedSymbol(name, CompletionItemKind.VARIABLE, "variavel"))
        }
      }
      LanguageId.C_CPP -> {
        cFuncRegex.findAll(text).forEach { m ->
          val name = m.groupValues[1]
          if (name !in language.keywords) {
            symbols[name] = ExtractedSymbol(name, CompletionItemKind.FUNCTION, "$name(${m.groupValues[2].take(30)})")
          }
        }
        text.lineSequence().forEach { raw ->
          cDefineRegex.find(raw.trim())?.let { m ->
            val name = m.groupValues[1]
            symbols[name] = ExtractedSymbol(name, CompletionItemKind.TYPE, "#define")
          }
        }
      }
      LanguageId.SHELL -> {
        text.lineSequence().forEach { raw ->
          val trimmed = raw.trim()
          shFuncRegex.find(trimmed)?.let { m ->
            val name = m.groupValues[1]
            symbols[name] = ExtractedSymbol(name, CompletionItemKind.FUNCTION, "$name()")
          }
          shVarRegex.find(trimmed)?.let { m ->
            val name = m.groupValues[1]
            symbols.putIfAbsent(name, ExtractedSymbol(name, CompletionItemKind.VARIABLE, "shell var"))
          }
        }
      }
      else -> Unit
    }

    return symbols.values.toList()
  }
}
