package com.example.astra.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorTextEngineTest {

  @Test
  fun computesLineStartsIncludingTrailingEmptyLine() {
    assertArrayEquals(
      intArrayOf(0, 4, 8, 9),
      EditorTextEngine.computeLineStartOffsets("one\ntwo\n\n"),
    )
  }

  @Test
  fun findsNestedMatchingBrackets() {
    val text = "fun main() { val values = listOf(1, (2 + 3)) }"
    val open = text.indexOf('{')
    val close = text.lastIndexOf('}')

    assertEquals(open to close, EditorTextEngine.findMatchingBrackets(text, open))
  }

  @Test
  fun returnsNullWhenCursorIsNotNextToBracket() {
    assertNull(EditorTextEngine.findMatchingBrackets("plain text", 5))
  }

  @Test
  fun wrapsSelectedTextWithMatchingPair() {
    val result =
      EditorTextEngine.insertSymbolOrWrap(
        value = TextFieldValue("alpha", TextRange(1, 4)),
        symbol = "(",
        tabSize = 4,
      )

    assertEquals("a(lph)a", result.text)
    assertEquals(TextRange(2, 5), result.selection)
  }

  @Test
  fun insertsTabAsConfiguredSpaces() {
    val result =
      EditorTextEngine.insertSymbolOrWrap(
        value = TextFieldValue("ab", TextRange(1)),
        symbol = "Tab",
        tabSize = 2,
      )

    assertEquals("a  b", result.text)
    assertEquals(TextRange(3), result.selection)
  }
}
