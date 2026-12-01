package dev.katto.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import java.time.LocalDate

@Composable
internal fun DuplicateNotifications(
    reviews: List<DuplicateReview>,
    ready: Boolean,
    error: String?,
    busy: Boolean,
    onReview: (DuplicatePair, Boolean) -> Unit,
) {
    val pending = reviews.filterNot { it.automatic }
    val automatic = reviews.filter { it.automatic }

    LazyColumn(
        contentPadding = PaddingValues(
            start = ScreenHorizontalPadding, end = ScreenHorizontalPadding,
            top = Space.md, bottom = Space.xxl,
        ),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        item { Heading("Possíveis duplicatas") }
        if (error != null) {
            item { Text(error, color = MaterialTheme.colorScheme.error) }
        } else if (!ready) {
            item { Text("Carregando lançamentos…", style = MaterialTheme.typography.bodyMedium) }
        } else if (pending.isEmpty()) {
            item { Text("Nenhuma duplicata para revisar.") }
        } else {
            item { Text("Compare os lançamentos. Até você decidir, os dois aparecem no Extrato.") }
            items(pending, key = { "${it.bank.id}:${it.manual.id}" }) { review ->
                DuplicateReviewCard(review, busy, onReview)
            }
        }
        if (automatic.isNotEmpty()) {
            item {
                Heading("Conciliados automaticamente")
                Text("Estes pares aparecem como uma linha no Extrato. Você pode confirmar ou separar.")
            }
            items(automatic, key = { "${it.bank.id}:${it.manual.id}" }) { review ->
                DuplicateReviewCard(review, busy, onReview)
            }
        }
    }
}

@Composable
private fun DuplicateReviewCard(review: DuplicateReview, busy: Boolean, onReview: (DuplicatePair, Boolean) -> Unit) {
    KattoPanel {
        DuplicateMovement("Open Finance", review.bank)
        HorizontalDivider()
        DuplicateMovement("Registro manual", review.manual)
        Button(onClick = { onReview(review.pair, true) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (review.automatic) "Confirmar vínculo" else "É o mesmo lançamento")
        }
        OutlinedButton(onClick = { onReview(review.pair, false) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text("Manter os dois")
        }
    }
}

@Composable
private fun DuplicateMovement(source: String, entry: Entry) {
    Text(source, style = MaterialTheme.typography.labelLarge)
    Text(entry.title, style = MaterialTheme.typography.titleMedium)
    val date = LocalDate.parse(entry.settledOn.ifEmpty { entry.date }).displayDate()
    val direction = if (entry.kind == "income") "Receita" else "Despesa"
    Text(
        "$direction · ${money(entry.amount)} · $date",
        style = MaterialTheme.typography.bodyMedium.withTabularDigits(),
    )
    entry.bankInstallment?.let { Text(it.summary(entry.date), style = MaterialTheme.typography.bodySmall.withTabularDigits()) }
}
