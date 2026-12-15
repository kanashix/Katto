package dev.katto.app

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

private const val MAX_MONEY_DIGITS = 11
private const val MONEY_HELPER = "Digite só números. Ex.: 1234 vira 12,34."
private val groupedReais = Regex("[0-9]{1,3}(\\.[0-9]{3})+(,[0-9]{1,2})?")
private val decimalReais = Regex("([0-9]+)(?:[,.]([0-9]{1,2}))?")

internal fun readMoneyInput(digits: String, allowZero: Boolean = false): Long {
    require(digits.isNotEmpty()) { "Informe um valor." }
    val value = digits.toLongOrNull()
    require(value != null && value >= 0 && digits.length <= MAX_MONEY_DIGITS) {
        "Informe um valor menor que R$ 1 bilhão."
    }
    require(allowZero || value > 0) { "Informe um valor maior que zero." }
    return value
}

internal fun editMoneyInput(previous: TextFieldValue, proposed: TextFieldValue): TextFieldValue {
    if (proposed.text.all { it in '0'..'9' }) {
        return if (proposed.text.length <= MAX_MONEY_DIGITS) proposed else previous
    }
    if (previous.selection.length != previous.text.length) return previous

    val trimmed = proposed.text.trim()
    val hasSymbol = trimmed.startsWith("R$")
    val pasted = trimmed.removePrefix("R$").trim()
    val useGrouping = groupedReais.matches(pasted)
    val normalized = if (useGrouping) pasted.replace(".", "") else pasted
    val match = decimalReais.matchEntire(normalized) ?: return previous
    if (!hasSymbol && !useGrouping && match.groupValues[2].isEmpty()) return previous

    val digits = (match.groupValues[1] + match.groupValues[2].padEnd(2, '0'))
        .trimStart('0').ifEmpty { "0" }
    return if (digits.length <= MAX_MONEY_DIGITS) {
        TextFieldValue(digits, selection = TextRange(digits.length))
    } else previous
}

internal val MoneyVisualTransformation = VisualTransformation { text ->
    if (text.isEmpty()) {
        TransformedText(text, OffsetMapping.Identity)
    } else {
        val padded = text.text.padStart(3, '0')
        val padding = padded.length - text.length
        val separator = padded.length - 2
        val formatted = padded.substring(0, separator) + "," + padded.substring(separator)
        TransformedText(AnnotatedString(formatted), object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val digitOffset = offset + padding
                return if (digitOffset >= separator) digitOffset + 1 else digitOffset
            }

            override fun transformedToOriginal(offset: Int): Int {
                val digitOffset = if (offset > separator) offset - 1 else offset
                return (digitOffset - padding).coerceIn(0, text.length)
            }
        })
    }
}

@Composable
internal fun MoneyField(label: String, digits: String, onChange: (String) -> Unit) {
    val issues = LocalFormIssues.current
    val message = issues?.message(label)
    var editor by remember { mutableStateOf(TextFieldValue(digits, selection = TextRange(digits.length))) }
    val value = editor.copy(text = digits)
    OutlinedTextField(
        value = value,
        onValueChange = { proposed ->
            val next = editMoneyInput(value, proposed)
            editor = next
            if (next.text != digits) {
                issues?.clear(label)
                onChange(next.text)
            }
        },
        label = { Text(label) },
        colors = kattoOutlinedFieldColors(),
        modifier = Modifier.fillMaxWidth().fieldIssue(message),
        isError = message != null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        visualTransformation = MoneyVisualTransformation,
        supportingText = { if (message != null) FieldIssueText(message) else Text(MONEY_HELPER) },
    )
}
