package dev.katto.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.abs

internal data class OfxReview(
    val rows: List<OfxRow>,
    val importedIds: Set<String>,
    val possibleDuplicates: Set<String>,
    val fileName: String,
)

internal fun possibleOfxDuplicates(rows: List<OfxRow>, entries: List<Entry>, known: Set<String>): Set<String> {
    val byAmountAndDate = entries.filter { (it.cardId.isEmpty() || it.kind == "transfer") && it.bankCurrency == "BRL" && it.kind in setOf("income", "expense", "transfer") }
        .groupBy {
            val kind = if (it.kind == "transfer") if (it.transferIn) "income" else "expense" else it.kind
            Triple(it.settledOn.ifEmpty { it.date }, it.amount, kind)
        }
    return rows.asSequence().filter { row ->
        row.id !in known && byAmountAndDate[Triple(row.date.toString(), abs(row.amount),
            if (row.amount > 0) "income" else "expense")].orEmpty().any { existing ->
            !row.hasFitId || !existing.id.startsWith("ofx:")
        }
    }.map(OfxRow::id).toSet()
}

@Composable
internal fun OfxReviewScreen(
    review: OfxReview,
    categories: List<Category>,
    busy: Boolean,
    error: String?,
    onSave: (List<Entry>) -> Unit,
) {
    val pending = remember(review) { review.rows.filterNot { it.id in review.importedIds } }
    val excluded = remember(review) { mutableStateMapOf<String, Boolean>().apply { review.possibleDuplicates.forEach { put(it, true) } } }
    val overrides = remember(review) { mutableStateMapOf<String, String>() }
    val selected = pending.size - excluded.size
    fun kind(row: OfxRow) = if (row.amount > 0) "income" else "expense"
    fun category(row: OfxRow): Category {
        val id = overrides[row.id] ?: if (row.amount > 0) "income" else "other"
        return categories.firstOrNull { it.id == id } ?: categories.first()
    }
    Column(Modifier.fillMaxSize().padding(horizontal = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text("Revisar lançamentos", style = MaterialTheme.typography.titleLarge)
        Text("${review.rows.size - pending.size} já importados · ${pending.size} disponíveis")
        Text("${review.fileName} · Extrato local", style = MaterialTheme.typography.bodyMedium,
            maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        Text("Sem login. Selecione as linhas e confira a categoria antes de salvar.", style = MaterialTheme.typography.bodySmall)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            items(review.rows, key = OfxRow::id) { row ->
                val imported = row.id in review.importedIds
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = !imported && row.id !in excluded, enabled = !busy && !imported, onCheckedChange = { checked ->
                        if (checked) excluded.remove(row.id) else excluded[row.id] = true
                    }, modifier = Modifier.weight(0.15f).semantics { contentDescription = "Selecionar ${row.title}, ${row.date.displayDate()}, ${money(row.amount)}" }.kattoFocusRing())
                    Column(Modifier.weight(0.85f)) {
                        Text(row.title, style = MaterialTheme.typography.bodyLarge)
                        Text("${row.date.displayDate()} · ${money(row.amount)}", style = MaterialTheme.typography.bodySmall.withTabularDigits())
                        if (imported) Text("Já importado", style = MaterialTheme.typography.bodySmall)
                        else {
                            if (row.id in review.possibleDuplicates) {
                                Text("Possível duplicata no Extrato. Marque se for um lançamento diferente.", style = MaterialTheme.typography.bodySmall)
                            }
                            var open by remember { mutableStateOf(false) }
                            Box {
                                TextButton(enabled = !busy && row.id !in excluded, onClick = { open = true }, modifier = Modifier.kattoFocusRing(CircleShape)) { Text(category(row).name) }
                                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                                    categories.forEach { option ->
                                        DropdownMenuItem(text = { Text(option.name) }, onClick = { overrides[row.id] = option.id; open = false }, modifier = Modifier.kattoFocusRing())
                                    }
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (pending.isNotEmpty()) KattoPrimaryButton(
            enabled = selected > 0 && !busy, modifier = Modifier.fillMaxWidth(),
            onClick = {
                onSave(pending.filterNot { it.id in excluded }.map { row ->
                    Entry(id = row.id, title = row.title, amount = abs(row.amount), kind = kind(row),
                        date = row.date.toString(), category = category(row).id, paid = true)
                })
            },
        ) { Text(if (selected == 1) "Salvar 1 lançamento" else "Salvar $selected lançamentos") }
        Spacer(Modifier.height(Space.sm))
    }
}
