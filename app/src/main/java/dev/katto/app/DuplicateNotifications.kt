package dev.katto.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
internal fun DuplicateNotifications(
    reviews: List<DuplicateReview>,
    ready: Boolean,
    error: String?,
    busy: Boolean,
    feedback: OpenFinanceStore.DuplicateUndo?,
    onUndo: (OpenFinanceStore.DuplicateUndo) -> Unit,
    onReview: (DuplicatePair, Boolean) -> Unit,
) {
    val offset = with(LocalDensity.current) { Space.sm.roundToPx() }
    val pending = reviews.filterNot { it.automatic }
    val automatic = reviews.filter { it.automatic }

    LazyColumn(
        contentPadding = PaddingValues(
            start = ScreenHorizontalPadding, end = ScreenHorizontalPadding,
            top = Space.md, bottom = Space.xxl,
        ),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        item(key = "heading") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                Box(Modifier.weight(1f)) { Heading("Possíveis duplicatas") }
                if (ready || pending.isNotEmpty()) Text(
                    if (pending.size == 1) "1 pendente" else "${pending.size} pendentes",
                    style = MaterialTheme.typography.labelMedium.withTabularDigits(),
                )
            }
        }
        if (feedback != null) item(key = "feedback") {
            AnimatedVisibility(
                visibleState = remember { MutableTransitionState(false).apply { targetState = true } },
                enter = fadeIn(tween(MotionTokens.enter)) + slideInVertically(
                    tween(MotionTokens.enter, easing = CubicBezierEasing(.2f, 0f, 0f, 1f))
                ) { offset },
            ) { DuplicateFeedback(feedback, busy, onUndo) }
        }
        if (error != null) {
            item { Text(error, color = MaterialTheme.colorScheme.error) }
        } else if (!ready && reviews.isEmpty() && feedback == null) {
            item { Text("Carregando lançamentos…", style = MaterialTheme.typography.bodyMedium) }
        } else if (pending.isEmpty()) {
            item { Text("Nenhuma duplicata para revisar.") }
        } else {
            item { Text("Compare os lançamentos. Até você decidir, os dois aparecem no Extrato.") }
            items(pending, key = { "${it.bank.id}:${it.manual.id}" }) { review ->
                DuplicateReviewCard(review, busy || !ready, onReview)
            }
        }
        if (automatic.isNotEmpty()) {
            item {
                Heading("Conciliados automaticamente")
                Text("Estes pares aparecem como uma linha no Extrato. Você pode confirmar ou separar.")
            }
            items(automatic, key = { "${it.bank.id}:${it.manual.id}" }) { review ->
                DuplicateReviewCard(review, busy || !ready, onReview)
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
        Button(onClick = { onReview(review.pair, true) }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = Space.xxl)) {
            Text(if (review.automatic) "Confirmar vínculo" else "É o mesmo lançamento")
        }
        OutlinedButton(
            onClick = { onReview(review.pair, false) },
            enabled = !busy,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.fillMaxWidth().heightIn(min = Space.xxl),
        ) {
            Text("Manter os dois")
        }
    }
}

@Composable
private fun DuplicateFeedback(
    decision: OpenFinanceStore.DuplicateUndo,
    busy: Boolean,
    onUndo: (OpenFinanceStore.DuplicateUndo) -> Unit,
) {
    Surface(
        shape = ShapeTokens.surface,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(
                    if (decision.duplicate) "Lançamentos conciliados" else "Lançamentos mantidos separados",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    if (decision.duplicate) "O par aparece como um lançamento no Extrato." else "Os dois lançamentos continuam no Extrato.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            OutlinedButton(
                onClick = { onUndo(decision) },
                enabled = !busy,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                modifier = Modifier.heightIn(min = Space.xxl),
            ) { Text("Desfazer") }
        }
    }
}

@Composable
private fun DuplicateMovement(source: String, entry: Entry) {
    val date = LocalDate.parse(entry.settledOn.ifEmpty { entry.date }).displayDate()
    val direction = if (entry.kind == "income") "Receita" else "Despesa"
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val amountWidth = maxWidth * .4f
        val compact = maxWidth >= 224.dp && LocalDensity.current.fontScale <= 1.3f
        val description: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(source, style = MaterialTheme.typography.labelLarge)
                Text(entry.title, style = MaterialTheme.typography.titleMedium)
                Text("$direction · $date", style = MaterialTheme.typography.bodyMedium.withTabularDigits())
                entry.bankInstallment?.let {
                    Text(it.summary(entry.date), style = MaterialTheme.typography.bodySmall.withTabularDigits())
                }
            }
        }
        val amount: @Composable (TextAlign) -> Unit = { alignment ->
            Text(money(entry.amount), style = MaterialTheme.typography.titleMedium.withTabularDigits(), textAlign = alignment)
        }
        if (compact) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                description(Modifier.weight(1f))
                Box(Modifier.widthIn(max = amountWidth)) { amount(TextAlign.End) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                description(Modifier)
                amount(TextAlign.Start)
            }
        }
    }
}
