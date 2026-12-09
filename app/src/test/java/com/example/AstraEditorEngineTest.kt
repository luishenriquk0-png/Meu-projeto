package com.example

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.astra.autocomplete.AstraCompletionEngine
import com.example.astra.autocomplete.LspCompletionRequest
import com.example.astra.editor.EditorTextEngine
import com.example.astra.language.CodeFormatter
import com.example.astra.language.IncrementalLexer
import com.example.astra.language.LanguageId
import com.example.astra.language.LanguageRegistry
import com.example.astra.language.LineLexState
import com.example.astra.language.TokenType
import com.example.astra.settings.EditorSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AstraEditorEngineTest {

  @Test
  fun incrementalLexer_tokenizesKotlinAndReusesUnchangedLines() {
    val lexer = IncrementalLexer()
    val kotlinLang = LanguageRegistry.definitions.getValue(LanguageId.KOTLIN)
    val source1 = "/* bloco */\nfun soma(a: Int): Int {\n    return a + 42\n}"
    val first = lexer.updateLexedLines(source1, kotlinLang, emptyList())

    assertEquals(4, first.size)
    assertEquals(TokenType.COMMENT, first[0].tokens.first().type)
    assertTrue(first[1].tokens.any { it.type == TokenType.KEYWORD })
    assertTrue(first[1].tokens.any { it.type == TokenType.FUNCTION })
    assertTrue(first[2].tokens.any { it.type == TokenType.NUMBER })

    // Edit only line 2; line 0 and 1 should keep exact cached instances
    val source2 = "/* bloco */\nfun soma(a: Int): Int {\n    return a + 99\n}"
    val second = lexer.updateLexedLines(source2, kotlinLang, first)
    assertTrue(first[0] === second[0])
    assertTrue(first[1] === second[1])
    assertEquals(LineLexState.NORMAL, second[3].exitState)
  }

  @Test
  fun smartEnter_splitsBraceBlockWithProperIndentation() {
    val kotlinLang = LanguageRegistry.definitions.getValue(LanguageId.KOTLIN)
    val settings = EditorSettings(tabSize = 4, autoIndent = true, autoCloseBrackets = true)
    val before = TextFieldValue("fun test() {}", TextRange(12))
    val typedEnter = TextFieldValue("fun test() {\n}", TextRange(13))

    val processed = EditorTextEngine.processTextEdit(before, typedEnter, kotlinLang, settings)
    assertEquals("fun test() {\n    \n}", processed.text)
    assertEquals(17, processed.selection.start)
  }

  @Test
  fun autocomplete_suggestsDeclaredFunctionsAndKeywords() {
    val engine = AstraCompletionEngine()
    val code = "fun calcularMedia(x: Int): Int {\n    return x\n}\nval r = calc"
    val resp =
      engine.provideCompletions(
        LspCompletionRequest(
          documentUri = "Main.kt",
          languageId = LanguageId.KOTLIN,
          line = 3,
          character = 12,
          prefix = "calc",
          text = code,
        )
      )
    assertTrue(resp.items.any { it.label == "calcularMedia" })
  }

  @Test
  fun codeFormatter_normalizesBraceIndentation() {
    val kotlinLang = LanguageRegistry.definitions.getValue(LanguageId.KOTLIN)
    val messy = "fun a() {\nval x = 1\nif (x > 0) {\nprintln(x)\n}\n}"
    val formatted = CodeFormatter.format(messy, kotlinLang, tabSize = 4)
    assertEquals(
      "fun a() {\n    val x = 1\n    if (x > 0) {\n        println(x)\n    }\n}",
      formatted,
    )
  }

  @Test
  fun matchingBrackets_findsClosingBrace() {
    val text = "fun a() { return (1 + 2) }"
    val match = EditorTextEngine.findMatchingBrackets(text, 9) // right after '{'
    assertNotNull(match)
    assertEquals(8, match!!.first)
    assertEquals(text.lastIndex, match.second)
  }

  @Test
  fun editorSettings_zoomPercentScalesAndClampsFontSize() {
    val defaultSettings = EditorSettings()
    assertEquals(13f, defaultSettings.effectiveFontSizeSp, 0.01f)
    assertEquals(100, defaultSettings.zoomPercent)

    val zoomedIn = defaultSettings.copy(zoomPercent = 200)
    assertEquals(26f, zoomedIn.effectiveFontSizeSp, 0.01f)

    val clampedHigh = defaultSettings.copy(fontSizeSp = 24, zoomPercent = 220)
    assertEquals(36f, clampedHigh.effectiveFontSizeSp, 0.01f)

    val clampedLow = defaultSettings.copy(fontSizeSp = 10, zoomPercent = 60)
    assertEquals(8f, clampedLow.effectiveFontSizeSp, 0.01f)
  }
}
