package dev.katto.app

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MoneyFieldTest {
    @Test fun shiftsDigitsIntoCentsAndMapsCursorAroundComma() {
        val examples = mapOf("" to "", "1" to "0,01", "12" to "0,12", "123" to "1,23", "1234" to "12,34")
        examples.forEach { (digits, expected) ->
            val display = MoneyVisualTransformation.filter(AnnotatedString(digits))
            assertEquals(expected, display.text.text)
            assertEquals(expected.length, display.offsetMapping.originalToTransformed(digits.length))
            for (offset in 0..digits.length) {
                assertEquals(offset, display.offsetMapping.transformedToOriginal(display.offsetMapping.originalToTransformed(offset)))
            }
        }
    }

    @Test fun pastesExactMoneyWhenReplacingTheField() {
        val selected = TextFieldValue("456", TextRange(0, 3))
        val examples = mapOf("R$ 1.234,56" to "123456", "12.34" to "1234", "12,3" to "1230", "0,00" to "0")
        examples.forEach { (formatted, digits) ->
            val result = editMoneyInput(selected, TextFieldValue(formatted))
            assertEquals(digits, result.text)
            assertEquals(TextRange(digits.length), result.selection)
        }
        assertEquals("1234", editMoneyInput(selected, TextFieldValue("1234")).text)
        val cursor = selected.copy(selection = TextRange(1))
        assertEquals(cursor, editMoneyInput(cursor, TextFieldValue("412,3456")))
        assertEquals(selected, editMoneyInput(selected, TextFieldValue("-12,34")))
        assertEquals(selected, editMoneyInput(selected, TextFieldValue("100000000000")))
    }

    @Test fun returnsExactCentsAndPreservesTheZeroPolicy() {
        assertEquals(1L, readMoneyInput("1"))
        assertEquals(1234L, readMoneyInput("1234"))
        assertEquals(99999999999L, readMoneyInput("99999999999"))
        assertEquals(0L, readMoneyInput("00", allowZero = true))
        assertThrows(IllegalArgumentException::class.java) { readMoneyInput("0") }
        assertThrows(IllegalArgumentException::class.java) { readMoneyInput("", allowZero = true) }
    }
}
