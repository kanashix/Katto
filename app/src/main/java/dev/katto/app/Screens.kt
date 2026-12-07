package dev.katto.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.roundToInt

internal val ScreenHorizontalPadding = Space.lg
internal const val ALL_SPENDING_CATEGORIES = ""
private val contentPadding = PaddingValues(start=ScreenHorizontalPadding,end=ScreenHorizontalPadding,top=Space.md,bottom=Space.huge+Space.xl+Space.sm)
fun categoryName(s:Snapshot,id:String) = s.categories.firstOrNull{it.id==id}?.name ?: if(id=="card-payment") "Pagamento de fatura" else "Movimentação de patrimônio"
fun inMonth(e:Entry,m:YearMonth) = YearMonth.from(LocalDate.parse(e.date))==m
fun pending(e:Entry,s:Snapshot):Boolean = when { e.bankAccountId.isNotEmpty()->e.bankStatus=="PENDING";e.kind=="transfer"->false; e.cardId.isNotEmpty()->Finance.billDue(s.entries,e.cardId,YearMonth.from(LocalDate.parse(e.date)))>0; else->!e.paid }
private fun pending(entry: Entry, bills: Map<Pair<String, YearMonth>, Long>): Boolean = when {
    entry.bankAccountId.isNotEmpty() -> entry.bankStatus == "PENDING"
    entry.kind == "transfer" -> false
    entry.cardId.isNotEmpty() -> (entry.cardId to YearMonth.from(LocalDate.parse(entry.date))) in bills
    else -> !entry.paid
}


@Composable fun Heading(text:String,action:String?=null,onAction:()->Unit={}) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
        Text(text,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
        if(action!=null) TextButton(onClick=onAction){Text(action)}
    }
}
@Composable fun EmptyState(title:String,body:String?=null,action:String?=null,onAction:()->Unit={}) {
    Column(Modifier.fillMaxWidth().padding(vertical=Space.lg),verticalArrangement=Arrangement.spacedBy(Space.sm)) {
        Text(title,style=MaterialTheme.typography.titleMedium)
        if(body!=null) Text(body,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(action!=null) OutlinedButton(onClick=onAction){Text(action)}
    }
}
@Composable fun Stat(label:String,value:Long,modifier:Modifier=Modifier) {
    Column(modifier,verticalArrangement=Arrangement.spacedBy(Space.xs)) { Text(label,style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(money(value),style=MaterialTheme.typography.titleLarge) }
}
@Composable
fun Overview(
    s: Snapshot,
    m: YearMonth,
    navigate: (String) -> Unit,
    onAdd: () -> Unit,
    widgets: List<String> = listOf("evolution", "accounts", "upcoming", "categories"),
    onCustomize: () -> Unit = {},
    onProjectionEntries: (ProjectionFilter) -> Unit = {},
    onCategoryEntries: (String?) -> Unit = {},
) {
    val bills = remember(s.entries) { Finance.outstandingBills(s.entries) }
    val today = LocalDate.now()
    val balance = remember(s.entries, today) { Finance.balance(s.entries, today) }
    val projection = remember(s.entries, m, today) { Finance.projection(s.entries, m.atEndOfMonth(), today) }
    var showProjection by rememberSaveable { mutableStateOf(false) }
    val upcoming = s.entries.filter { inMonth(it, m) && !it.paid && it.kind != "transfer" && it.cardId.isEmpty() }.sortedBy { it.date }.take(3)
    LazyColumn(contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Seu resumo", style = MaterialTheme.typography.headlineSmall)
                TextButton(onClick = onCustomize) { Icon(kattoIconVector("tune"), null); Spacer(Modifier.width(Space.sm)); Text("Personalizar") }
            }
        }
        item {
            Surface(color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary, shape = ShapeTokens.card) {
                Column(Modifier.fillMaxWidth().padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Saldo manual realizado hoje", style = MaterialTheme.typography.bodyMedium)
                        Icon(kattoIconVector("wallet"), null)
                    }
                    Text(money(balance), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold)
                    HorizontalDivider(color = MaterialTheme.colorScheme.onPrimary)
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                                Text("Previsto até ${m.atEndOfMonth().format(DateTimeFormatter.ofPattern("dd/MM"))}", style = MaterialTheme.typography.bodySmall)
                                Text(money(projection.total), style = MaterialTheme.typography.titleLarge)
                            }
                            IconButton(
                                onClick = { showProjection = !showProjection },
                                modifier = Modifier.size(Space.xxl),
                            ) {
                                Icon(
                                    kattoIconVector("info"),
                                    contentDescription = if (showProjection) "Ocultar cálculo do saldo previsto" else "Como foi calculado o saldo previsto?",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                        }
                        AnimatedVisibility(
                            visible = showProjection,
                            enter = expandVertically(tween(MotionTokens.standard), expandFrom = Alignment.Top),
                            exit = shrinkVertically(tween(MotionTokens.fast), shrinkTowards = Alignment.Top),
                        ) {
                            Column(Modifier.padding(top = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                                val current = projection.cashDate == today
                                val invoiceIds = s.entries.filter {
                                    it.kind == "expense" && it.cardId.isNotEmpty() && it.bankAccountId.isEmpty() &&
                                        (it.cardId to YearMonth.from(LocalDate.parse(it.date))) in projection.invoices &&
                                        !LocalDate.parse(it.date).isAfter(m.atEndOfMonth())
                                }.map(Entry::id)
                                ProjectionAmount(if (current) "Saldo de hoje" else "Saldo em ${projection.cashDate.displayDate()}", money(projection.cash))
                                ProjectionAmount("Entradas previstas", "+ ${money(projection.incomingTotal)}")
                                if (projection.incoming.isNotEmpty()) TextButton(enabled = showProjection, onClick = {
                                    onProjectionEntries(ProjectionFilter("Entradas previstas", projection.incoming.map(Entry::id).toSet()))
                                }) { Text("Ver entradas previstas", color = MaterialTheme.colorScheme.onPrimary) }
                                ProjectionAmount("Saídas previstas", "− ${money(projection.outgoingTotal)}")
                                if (projection.outgoing.isNotEmpty() || invoiceIds.isNotEmpty()) TextButton(enabled = showProjection, onClick = {
                                    onProjectionEntries(ProjectionFilter("Saídas previstas", (projection.outgoing.map(Entry::id) + invoiceIds).toSet(),
                                        projection.invoices.values.sum()))
                                }) { Text("Ver saídas previstas", color = MaterialTheme.colorScheme.onPrimary) }
                                ProjectionAmount("Saldo projetado", money(projection.total))
                                Text("Inclui lançamentos locais e faturas em aberto até o fim do período.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        s.bankBalance?.let { value ->
            item(key = "bank-balance") {
                KattoPanel {
                    AccountSummaryRow("Saldo bancário", money(value), kattoIconVector("bank"),
                        supportingText = "Contas conectadas · BRL") { navigate("Open Finance") }
                }
            }
        }
        if (s.entries.isEmpty()) item {
            EmptyState("Comece pelo seu saldo", "Cadastre o saldo inicial como uma receita recebida e adicione as próximas contas.", "Adicionar lançamento", onAdd)
        }
        widgets.forEach { widget ->
            item(key = widget) {
                when (widget) {
                    "evolution" -> KattoPanel { CumulativeSpending(s, m); TextButton(onClick = { navigate("Extrato") }) { Text("Ver lançamentos"); Icon(kattoIconVector("right"), null) } }
                    "accounts" -> {
                        Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                            Heading("Seu dinheiro")
                            KattoPanel {
                                AccountSummaryRow("Faturas em aberto", money(bills.values.sum()), kattoIconVector("card")) { navigate("Cartões") }
                                HorizontalDivider()
                                AccountSummaryRow("Cofrinhos", money(s.goals.sumOf { it.saved }), kattoIconVector("pig")) { navigate("Cofrinhos") }
                                HorizontalDivider()
                                AccountSummaryRow("Investimentos", money(s.investments.filterNot { it.archived }.sumOf { it.current }), kattoIconVector("trend")) { navigate("Investimentos") }
                            }
                        }
                    }
                    "upcoming" -> Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                        Heading("Próximos compromissos", "Agenda") { navigate("Agenda") }
                        KattoPanel {
                            if (upcoming.isEmpty()) Text("Nenhuma conta de caixa pendente neste mês.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            upcoming.forEach { entry -> EntryRow(entry, s) { navigate("Extrato") } }
                            s.cards.forEach { card ->
                                bills[card.id to m]?.let { value -> AccountSummaryRow(card.name, money(value), kattoIconVector("card")) { navigate("Cartões") } }
                            }
                        }
                    }
                    "categories" -> Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                        Heading("Gastos por categoria", "Editar") { navigate("Categorias") }
                        KattoPanel { SpendingChart(s, m, onCategoryEntries) }
                    }
                }
            }
        }
    }
}

@Composable
fun AccountSummaryRow(title: String, value: String, icon: ImageVector, supportingText: String? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = Space.xxl).clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            supportingText?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Text(value, style = MaterialTheme.typography.titleSmall.withTabularDigits())
        Icon(kattoIconVector("right"), null, modifier = Modifier.size(Space.md))
    }
}

internal data class SpendingArc(val id: String, val start: Float, val sweep: Float)

internal fun spendingArcs(spending: Map<String, Long>, total: Long): List<SpendingArc> {
    if (total <= 0L) return emptyList()
    var start = 0f
    return spending.map { (id, value) ->
        val sweep = (value.toDouble() / total * 360).toFloat()
        val gap = if (spending.size == 1) 0f else minOf(5f, sweep * 0.2f)
        SpendingArc(id, start + gap / 2, sweep - gap).also { start += sweep }
    }
}

internal fun spendingArcAt(
    arcs: List<SpendingArc>, x: Float, y: Float, ringRadius: Float, hitHalfWidth: Float,
): String? {
    val distanceSquared = x * x + y * y
    val inner = (ringRadius - hitHalfWidth).coerceAtLeast(0f)
    val outer = ringRadius + hitHalfWidth
    if (distanceSquared < inner * inner || distanceSquared > outer * outer) return null
    val angle = ((Math.toDegrees(atan2(y.toDouble(), x.toDouble())) + 450) % 360).toFloat()
    return arcs.firstOrNull { angle >= it.start && angle < it.start + it.sweep }?.id
}

@Composable
fun SpendingChart(s: Snapshot, m: YearMonth, onCategoryEntries: (String?) -> Unit = {}) {
    val spending = remember(s.entries, m) { Finance.spendingByCategory(s.entries, m) }
    val total = spending.values.sum()
    val arcs = remember(spending, total) { spendingArcs(spending, total) }
    var selection by rememberSaveable(m.toString()) { mutableStateOf<String?>(null) }
    val selectedId = selection?.takeIf(spending::containsKey)
    var showPercent by rememberSaveable { mutableStateOf(false) }
    val selectedAmount = spending[selectedId] ?: total
    val selectedName = selectedId?.let { categoryName(s, it) } ?: stringResource(R.string.spending_total)
    val chartDescription = stringResource(R.string.spending_distribution)
    val chartContour = MaterialTheme.colorScheme.surfaceContainerLow
    val isDarkChart = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Column(verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        MonthlyFlowChart(s, m)
        if (total == 0L) {
            Text("As despesas cadastradas aparecerão aqui, com valores e categorias.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        HorizontalDivider()
        Box(Modifier.fillMaxWidth().heightIn(min = 232.dp), contentAlignment = Alignment.Center) {
            Canvas(
                Modifier.widthIn(max = 216.dp).fillMaxWidth().aspectRatio(1f)
                    .pointerInput(arcs) {
                        detectTapGestures { point ->
                            val center = size.width / 2f
                            spendingArcAt(arcs, point.x - center, point.y - center, center - 10.dp.toPx(), 24.dp.toPx())
                                ?.let { selection = if (selection == it) null else it }
                        }
                    }
                    .semantics { contentDescription = chartDescription },
            ) {
                val stroke = 20.dp.toPx()
                val inset = stroke / 2
                val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                arcs.forEach { arc ->
                    val width = if (arc.id == selectedId) stroke + 4.dp.toPx() else stroke
                    val start = arc.start - 90f
                    drawArc(chartContour, start, arc.sweep, false, topLeft, arcSize,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width + 2.dp.toPx()))
                    drawArc(categoryChartColor(arc.id, isDarkChart), start, arc.sweep, false, topLeft, arcSize,
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width))
                }
            }
            Column(Modifier.width(152.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(selectedName, style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(money(selectedAmount), style = MaterialTheme.typography.headlineSmall.withTabularDigits(), fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                Text(if (selectedId == null) stringResource(R.string.spending_period_description)
                    else stringResource(R.string.spending_share, (selectedAmount.toDouble() / total * 100).roundToInt()),
                    style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Box(Modifier.weight(1f)) {
                KattoTabs(listOf(stringResource(R.string.spending_reais), stringResource(R.string.spending_percent)),
                    if (showPercent) 1 else 0, { showPercent = it == 1 }, KattoTabStyle.SEGMENT)
            }
            TextButton(onClick = { onCategoryEntries(selectedId) }) { Text(stringResource(R.string.spending_view_entries)) }
        }
        val categories = remember(s.categories) { s.categories.associateBy(Category::id) }
        spending.forEach { (id, amount) ->
            val selected = id == selectedId
            Surface(color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow, contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface, shape = ShapeTokens.control) {
                Row(Modifier.fillMaxWidth().heightIn(min = Space.xxl)
                    .selectable(selected = selected, role = Role.Button, onClick = { selection = if (selected) null else id })
                    .padding(Space.sm), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Box(Modifier.size(Space.sm).background(categoryChartColor(id, isDarkChart), ShapeTokens.micro))
                    val mapping = categories[id]?.icon?.takeUnless { it == "category" }
                    Icon(mapping?.let(::categoryIcon) ?: kattoIconVector(ledgerEntryIcon(id, "expense", false)), null, Modifier.size(Space.md))
                    Text(categoryName(s, id), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Text(if (showPercent) "${(amount.toDouble() / total * 100).roundToInt()}%" else money(amount),
                        style = MaterialTheme.typography.titleSmall.withTabularDigits())
                }
            }
        }
        Text("Despesas manuais e bancárias confirmadas em BRL. Transferências e faturas não repetem o gasto; estornos ficam separados no extrato.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun ledgerEntryIcon(category: String, kind: String, transferIn: Boolean): String = when {
    category == BankLedger.CARD_PAYMENT -> "card"
    kind == "transfer" -> "repeat"
    kind == "income" || transferIn -> "down"
    category == "bank-fees" || category == "bank-taxes" -> "receipt"
    category == "bank-shopping" || category == "shopping-bag" -> "bag"
    category == "bank-services" -> "cloud"
    category == "bank-insurance" -> "shield"
    category == "bank-education" || category == "school" -> "school"
    category == "bank-travel" || category == "plane" -> "plane"
    category == "food" || category == "shopping-cart" -> "cart"
    category == "restaurant" -> "food"
    category == "home" -> "home"
    category == "transport" || category == "bus" -> "car"
    category == "health" -> "health"
    category == "leisure" || category == "gamepad" -> "gamepad"
    category == "personal-spending" || category == "personal" -> "personal"
    category == "subscriptions" || category == "repeat" -> "repeat"
    else -> "receipt"
}

internal fun keylineLedgerSymbol(entry: Entry, category: Category?): String {
    if (entry.category == BankLedger.CARD_PAYMENT) return "credit-card"
    if (entry.kind == "transfer") return "repeat"
    if (entry.category == "bank-fees" || entry.category == "bank-taxes") return "receipt"
    if (category != null && (category.icon != "category" || !category.id.startsWith("bank-"))) {
        return keylineCategorySymbol(category.icon, category.id)
    }
    return when (val legacy = ledgerEntryIcon(entry.category, entry.kind, entry.transferIn)) {
        "down" -> "wallet"
        "bag" -> "shopping-bag"
        "cart" -> keylineCategorySymbol("shopping-cart", entry.category)
        "food" -> "utensils"
        "home" -> "house"
        "health" -> "briefcase-medical"
        "school" -> "book-open"
        "shield" -> "shield-check"
        "personal" -> "user"
        else -> legacy
    }
}

@Composable fun EntryRow(e:Entry,s:Snapshot,isPending:Boolean=false,showDate:Boolean=true,tabularDigits:Boolean=false,onClick:()->Unit) {
    val isIncome=e.kind=="income" || (e.kind=="transfer" && e.transferIn)
    val card=s.cards.firstOrNull{it.id==e.cardId}
    val knownSubscription=s.recurring.any { it.subscription && it.title.equals(e.title, ignoreCase=true) }
    val service=subscriptionFor(e.title,e.category,e.kind,knownSubscription)
        ?: subscriptionVisualFor(e.title,e.category,e.kind)
    val entryIcon: @Composable () -> Unit = {
        if (service != null) SubscriptionBadge(service)
        else if (showDate) KattoIcon(ledgerEntryIcon(e.category, e.kind, e.transferIn), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        else KeylineCategoryBadge(keylineLedgerSymbol(e, s.categories.firstOrNull { it.id == e.category }))
    }
    Box {
        ListItem(
            modifier = Modifier.clickable(onClick = onClick),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = { Text(e.title) },
            supportingContent = {
                val date=if(showDate) LocalDate.parse(e.date).format(DateTimeFormatter.ofPattern("dd/MM"))+" · " else ""
                val style = LocalTextStyle.current
                val label = listOfNotNull(e.recurringTag?.label, e.bankInstallment?.summary(e.date)).joinToString(" · ")
                Text("$date${categoryName(s,e.category)}${if(e.installmentCount>0) " · ${e.installment}/${e.installmentCount}" else ""}\n${if(card!=null && e.kind=="expense") "Cartão ${card.name} · ${if(isPending) "Fatura pendente" else "Fatura paga"}" else if(e.bankAccountId.isNotEmpty()) "Open Finance · ${if(e.paid) "Confirmado" else "Pendente no banco"}${if(e.bankManualEntryId.isNotEmpty()) " · Conciliado" else if(e.bankNeedsReview) " · Revisar categoria" else ""}" else if(e.paid) "Realizado${if(e.settledOn.isNotEmpty() && e.settledOn!=e.date) " em ${LocalDate.parse(e.settledOn).format(DateTimeFormatter.ofPattern("dd/MM"))}" else ""}" else "Pendente"}${if(label.isNotEmpty()) "\n$label" else ""}", style = if (tabularDigits) style.withTabularDigits() else style)
            },
            leadingContent = {
                if (showDate) entryIcon() else Spacer(Modifier.size(Space.xxl))
            },
            trailingContent = {
                val style = MaterialTheme.typography.labelLarge
                Text(
                    (if (isIncome) "+" else "−") + (if (e.bankAccountId.isNotEmpty()) bankMoney(e.amount, e.bankCurrency) else money(e.amount)),
                    style = if (tabularDigits) style.withTabularDigits() else style,
                )
            },
        )
        if (!showDate) {
            // Material places multiline leading content at the top. Keep its slot and center the icon over it.
            Box(
                Modifier.align(Alignment.CenterStart).padding(start = Space.md).size(Space.xxl),
                contentAlignment = Alignment.Center,
            ) { entryIcon() }
        }
    }
}
private val ledgerDirections = listOf("Todos", "Receitas", "Despesas")
private val ledgerFilters = listOf("Pendentes", "Parceladas", "Revisar categoria", "Bancários", "Manuais")

internal fun ledgerDayGroups(entries: List<Entry>): Map<String, List<Entry>> =
    entries.sortedByDescending { it.date }.groupBy { it.date }

internal fun LazyListScope.ledgerDays(
    groups: Map<String, List<Entry>>,
    snapshot: Snapshot,
    isPending: (Entry) -> Boolean,
    onEntry: (Entry) -> Unit,
) {
    val headingShape = RoundedCornerShape(topStart = Space.md, topEnd = Space.md)
    val lastShape = RoundedCornerShape(bottomStart = Space.md, bottomEnd = Space.md)
    groups.forEach { (date, entries) ->
        item(key = "day-$date") {
            val day = LocalDate.parse(date)
            val today = LocalDate.now()
            val label = when (day) {
                today -> "Hoje · ${day.format(DateTimeFormatter.ofPattern("dd/MM"))}"
                today.minusDays(1) -> "Ontem · ${day.format(DateTimeFormatter.ofPattern("dd/MM"))}"
                else -> day.format(DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", br))
            }
            Text(
                label.replaceFirstChar { it.titlecase(br) },
                modifier = Modifier.fillMaxWidth().clip(headingShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .padding(horizontal = Space.md, vertical = Space.sm),
                style = MaterialTheme.typography.titleSmall.withTabularDigits(),
            )
        }
        items(entries.size, key = { entries[it].id }) { index ->
            val last = index == entries.lastIndex
            val entry = entries[index]
            Column {
                Column(Modifier.fillMaxWidth().then(if (last) Modifier.clip(lastShape) else Modifier)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)) {
                    EntryRow(entry, snapshot, isPending(entry), showDate = false, tabularDigits = true) { onEntry(entry) }
                    if (!last) HorizontalDivider(
                        modifier = Modifier.padding(start = Space.xxl + Space.md + Space.md, end = Space.md),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                }
                if (last) Spacer(Modifier.height(Space.md))
            }
        }
    }
}

data class ProjectionFilter(val label: String, val ids: Set<String>, val invoices: Long = 0)

@Composable
private fun ProjectionAmount(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium.withTabularDigits())
    }
}

@Composable
fun Ledger(
    s: Snapshot,
    m: YearMonth,
    bankPhase: BankSyncPhase?,
    bankIssue: String?,
    bankPartial: Boolean,
    bankDates: Map<String, String>,
    onRefreshBanks: () -> Unit,
    projection: ProjectionFilter?,
    onClearProjection: () -> Unit,
    onCards: () -> Unit,
    spendingCategory: String? = null,
    onClearSpendingCategory: () -> Unit = {},
    onEntry: (Entry) -> Unit,
) {
    var search by rememberSaveable(projection?.label, spendingCategory) { mutableStateOf("") }
    var direction by rememberSaveable(projection?.label, spendingCategory) { mutableIntStateOf(0) }
    var filter by rememberSaveable(projection?.label, spendingCategory) { mutableStateOf<String?>(null) }
    var category by rememberSaveable(projection?.label, spendingCategory) { mutableStateOf<String?>(null) }
    var filtersOpen by remember { mutableStateOf(false) }
    var choosingDay by remember { mutableStateOf(false) }
    var categoriesOpen by remember { mutableStateOf(false) }
    val bills = remember(s.entries) { Finance.outstandingBills(s.entries) }
    val groups = remember(s.entries, m, search, direction, filter, category, projection, spendingCategory, bills) {
        val visible = when {
            spendingCategory != null -> Finance.spendingEntries(s.entries, m, spendingCategory.ifEmpty { null })
            filter == "Manuais" || filter == "OFX" || projection != null -> s.entries
            else -> BankLedgerIntegration.visibleEntries(s.entries)
        }
        ledgerDayGroups(visible.filter { entry ->
            (projection?.let { entry.id in it.ids } ?: inMonth(entry, m)) &&
                entry.title.contains(search.trim(), true) &&
                (category == null || entry.category == category) &&
                (direction == 0 || entry.kind == if (direction == 1) "income" else "expense") &&
                when (filter) {
                    "Pendentes" -> pending(entry, bills)
                    "Parceladas" -> entry.installmentCount > 1 || entry.bankInstallment != null
                    "Revisar categoria" -> entry.bankNeedsReview
                    "Bancários" -> entry.bankAccountId.isNotEmpty()
                    "Manuais" -> entry.bankAccountId.isEmpty() && !entry.id.startsWith("ofx:")
                    "OFX" -> entry.id.startsWith("ofx:")
                    else -> true
                }
        })
    }
    var selectedDay by remember(m, search, direction, filter, category, projection, spendingCategory) { mutableStateOf<String?>(null) }
    val visibleGroups = selectedDay?.let { day -> groups.filterKeys { it == day } } ?: groups
    val count = visibleGroups.values.sumOf { it.size }
    val hasFilters = search.isNotBlank() || direction != 0 || filter != null || category != null ||
        selectedDay != null || projection != null || spendingCategory != null
    val clear = {
        search = ""; direction = 0; filter = null; category = null; selectedDay = null
        onClearProjection()
        onClearSpendingCategory()
    }
    fun closeFilters() { filtersOpen = false; choosingDay = false }
    val filterColors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)
    LazyColumn(contentPadding = contentPadding) {
        item(key = "ledger-controls") {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                OutlinedTextField(search, { search = it }, label = { Text("Buscar lançamento") },
                    leadingIcon = { Icon(keylineIconVector("search"), null) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                KattoTabs(ledgerDirections, direction, { direction = it }, KattoTabStyle.LINE)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        TextButton(onClick = { filtersOpen = true }, colors = filterColors) { Text("Filtros") }
                        DropdownMenu(expanded = filtersOpen, onDismissRequest = ::closeFilters) {
                            if (choosingDay) {
                                DropdownMenuItem(text = { Text("Voltar aos filtros") }, onClick = { choosingDay = false })
                                groups.keys.forEach { day ->
                                    DropdownMenuItem(text = { Text(LocalDate.parse(day).displayDate()) },
                                        onClick = { selectedDay = day; closeFilters() })
                                }
                            } else {
                                (ledgerFilters + "OFX").forEach { label ->
                                    DropdownMenuItem(text = { Text(label) }, onClick = { filter = label; closeFilters() })
                                }
                                if (projection == null && groups.isNotEmpty()) {
                                    DropdownMenuItem(text = { Text("Filtrar por dia") }, onClick = { choosingDay = true })
                                }
                            }
                        }
                    }
                    Box {
                        TextButton(onClick = { categoriesOpen = true }, colors = filterColors) { Text("Categoria") }
                        DropdownMenu(expanded = categoriesOpen, onDismissRequest = { categoriesOpen = false }) {
                            s.categories.forEach { option ->
                                DropdownMenuItem(text = { Text(option.name) }, onClick = { category = option.id; categoriesOpen = false })
                            }
                        }
                    }
                }
                LedgerBankStatus(bankPhase, bankPartial, bankIssue, bankDates, onRefreshBanks)
                Spacer(Modifier.height(Space.xs))
            }
        }
        item(key = "ledger-active-filters") {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                if (hasFilters) Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    if (search.isNotBlank()) LedgerFilterChip("Busca: ${search.trim().take(40)}") { search = "" }
                    if (direction != 0) LedgerFilterChip(ledgerDirections[direction]) { direction = 0 }
                    filter?.let { LedgerFilterChip(it) { filter = null } }
                    category?.let { LedgerFilterChip(categoryName(s, it)) { category = null } }
                    selectedDay?.let { LedgerFilterChip(LocalDate.parse(it).displayDate()) { selectedDay = null } }
                    projection?.let { LedgerFilterChip(it.label, onClearProjection) }
                    spendingCategory?.let {
                        val label = it.takeUnless(String::isEmpty)?.let { id -> categoryName(s, id) }
                            ?: stringResource(R.string.spending_scope)
                        LedgerFilterChip(label, onClearSpendingCategory)
                    }
                }
                projection?.takeIf { it.invoices > 0 }?.let {
                    Text("Faturas em aberto: ${money(it.invoices)}. A lista mostra as compras. Pagamentos parciais reduzem o total devido.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = onCards) { Text("Ver faturas em Cartões") }
                }
                Text(if (count == 1) "1 lançamento" else "$count lançamentos", style = MaterialTheme.typography.bodySmall.withTabularDigits())
                Spacer(Modifier.height(Space.sm))
            }
        }
        if (visibleGroups.isEmpty()) item {
            if (hasFilters) EmptyState("Nenhum lançamento encontrado", action = "Limpar filtros", onAction = clear)
            else EmptyState("Nenhum lançamento neste mês", "Use o botão + para registrar uma receita ou despesa.")
        }
        ledgerDays(visibleGroups, s, { pending(it, bills) }, onEntry)
    }
}

@Composable
private fun LedgerFilterChip(label: String, clear: () -> Unit) {
    InputChip(selected = true, onClick = clear, label = { Text(label) }, modifier = Modifier.semantics {
        contentDescription = "Remover filtro $label"
    })
}

@Composable
private fun LedgerBankStatus(phase: BankSyncPhase?, partial: Boolean, issue: String?, dates: Map<String, String>, refresh: () -> Unit) {
    var details by rememberSaveable { mutableStateOf(false) }
    val oldest = remember(dates) { dates.values.mapNotNull { runCatching { Instant.parse(it) }.getOrNull() }.minOrNull() }
    val clock = DateTimeFormatter.ofPattern("dd/MM 'às' HH:mm").withZone(ZoneId.systemDefault())
    val (status, icon) = when {
        phase != null -> "Atualizando…" to "repeat"
        partial -> "Sincronização parcial" to "info"
        issue != null -> "Falha ao atualizar" to "info"
        oldest != null -> "Atualizado" to "check"
        else -> "Sem dados sincronizados" to "info"
    }
    Surface(Modifier.fillMaxWidth(), shape = ShapeTokens.small, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = Space.md, vertical = Space.xs)) {
            Row(Modifier.fillMaxWidth().heightIn(min = Space.xxl),
                horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) {
                        Icon(keylineIconVector(icon), contentDescription = null, modifier = Modifier.size(Space.md))
                        Text(
                            "Extrato bancário · $status",
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                    if (oldest != null) Text(
                        if (dates.size > 1) "Dados do banco mais antigo · ${clock.format(oldest)}" else "Última cópia · ${clock.format(oldest)}",
                        style = MaterialTheme.typography.bodySmall.withTabularDigits(), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = refresh, enabled = phase == null,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.align(Alignment.Top).semantics { contentDescription = "Sincronizar extrato bancário" }) { Text("Sincronizar") }
            }
            issue?.takeIf { phase == null }?.let {
                Text(it, Modifier.padding(bottom = Space.sm), style = MaterialTheme.typography.bodySmall)
            }
            if (dates.size > 1) {
                TextButton(onClick = { details = !details },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)) {
                    Text(if (details) "Ocultar horários" else "Ver horários por conexão")
                }
                if (details) dates.forEach { (name, time) ->
                    runCatching { Instant.parse(time) }.getOrNull()?.let {
                        Text("$name · ${clock.format(it)}", Modifier.padding(bottom = Space.xs),
                            style = MaterialTheme.typography.bodySmall.withTabularDigits())
                    }
                }
            }
        }
    }
}

@Composable fun CalendarScreen(s:Snapshot,m:YearMonth,onEntry:(Entry)->Unit) {
    var selected by remember(m){mutableIntStateOf(if(m==YearMonth.now()) LocalDate.now().dayOfMonth else 1)}
    val bills = remember(s.entries) { Finance.outstandingBills(s.entries) }
    val byDay = remember(s.entries, m) {
        BankLedgerIntegration.agendaEntries(s.entries).filter { inMonth(it, m) }.groupBy { LocalDate.parse(it.date).dayOfMonth }
    }
    val pendingDays = remember(byDay, bills) { byDay.filterValues { rows -> rows.any { it.bankAccountId.isEmpty() && it.kind == "expense" && pending(it, bills) } }.keys }
    val rows = byDay[selected].orEmpty()
    val offset=m.atDay(1).dayOfWeek.value-1
    LazyColumn(contentPadding=contentPadding,verticalArrangement=Arrangement.spacedBy(Space.md)) {
        item {
            Column(verticalArrangement=Arrangement.spacedBy(Space.sm)) {
                Row(Modifier.fillMaxWidth()){listOf("S","T","Q","Q","S","S","D").forEach{Text(it,modifier=Modifier.weight(1f),textAlign=androidx.compose.ui.text.style.TextAlign.Center,style=MaterialTheme.typography.labelMedium)}}
                (0 until ((offset+m.lengthOfMonth()+6)/7)).forEach{week->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(Space.xs)) {
                        (0..6).forEach{day->
                            val value=week*7+day-offset+1
                            val valid=value in 1..m.lengthOfMonth()
                            val has=value in pendingDays
                            Surface(modifier=Modifier.weight(1f).heightIn(min=Space.xxl).then(if(valid) Modifier.clickable{selected=value} else Modifier),color=if(valid&&value==selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,shape=ShapeTokens.small) {
                                Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center,modifier=Modifier.padding(vertical=Space.xs).semantics{if(valid)contentDescription="Dia $value${if(has) ", com compromisso pendente" else ""}"}) {
                                    Text(if(valid) "$value" else "",style=MaterialTheme.typography.bodyMedium)
                                    Box(Modifier.size(Space.xs).background(if(has) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent, ShapeTokens.micro))
                                }
                            }
                        }
                    }
                }
            }
        }
        item {Heading("Dia $selected")}
        if(rows.isEmpty())item{EmptyState("Dia livre de registros","Adicione uma conta pelo botão +. Os avisos podem ser ativados em Dados e privacidade.")}
        items(rows,key={it.id}){EntryRow(it,s,pending(it,bills)){onEntry(it)}}
        item {Text("Os avisos são verificados diariamente em segundo plano e dependem da permissão de notificações e das restrições de bateria do Android.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
    }
}

@Composable
private fun MenuRow(title: String, icon: ImageVector, detail: String? = null, onClick: () -> Unit) {
    if (detail == null) {
        val colors = MaterialTheme.colorScheme
        Row(
            modifier = Modifier.fillMaxWidth()
                .heightIn(min = Space.xxl)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = Space.md, vertical = Space.xs),
            horizontalArrangement = Arrangement.spacedBy(Space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, tint = colors.onSurfaceVariant)
            Text(title, Modifier.weight(1f), color = colors.onSurface, style = MaterialTheme.typography.bodyLarge)
            Icon(kattoIconVector("right"), null, tint = colors.onSurfaceVariant)
        }
        return
    }
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        headlineContent = { Text(title) },
        supportingContent = { Text(detail) },
        leadingContent = { Icon(icon, null) },
        trailingContent = { Icon(kattoIconVector("right"), null) },
    )
}

@Composable
fun Planner(navigate: (String) -> Unit) {
    val rowSpacing = Arrangement.spacedBy(Space.md)
    LazyColumn(contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        item { Text("Dê um destino ao seu dinheiro.", style = MaterialTheme.typography.headlineSmall) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Column(verticalArrangement = rowSpacing) {
                    MenuRow("Cartões", kattoIconVector("card")) { navigate("Cartões") }
                    MenuRow("Recorrências", kattoIconVector("repeat")) { navigate("Recorrências") }
                    MenuRow("Assinaturas", kattoIconVector("repeat")) { navigate("Assinaturas") }
                }
                HorizontalDivider()
                Column(verticalArrangement = rowSpacing) {
                    MenuRow("Cofrinhos", kattoIconVector("pig")) { navigate("Cofrinhos") }
                    MenuRow("Investimentos", kattoIconVector("trend")) { navigate("Investimentos") }
                }
                HorizontalDivider()
                Column(verticalArrangement = rowSpacing) {
                    MenuRow("Categorias", kattoIconVector("grid")) { navigate("Categorias") }
                    MenuRow("Dados e privacidade", kattoIconVector("shield")) { navigate("Dados e privacidade") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CardsScreen(
    s: Snapshot,
    m: YearMonth,
    onAdd: () -> Unit,
    onCustomize: (Card) -> Unit,
    onPurchase: (Card) -> Unit,
    onPay: (Card, String?) -> Unit,
    onBankEntry: (Entry) -> Unit,
    onInstallment: (Entry) -> Unit,
    onRemove: (Card) -> Unit,
) {
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var pay by remember { mutableStateOf<Card?>(null) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    val visibleCards = s.cards.filter { it.archived == showArchived }
    val bills = remember(s.entries) { Finance.outstandingBills(s.entries) }
    val invoices = remember(s.entries, m, bills) { Finance.cardInvoices(s.entries, m, bills) }
    val dueFormatter = remember { DateTimeFormatter.ofPattern("dd/MM") }
    val bankInstallments = remember(s.entries, m) {
        s.entries.filter { entry ->
            val plan = entry.bankInstallment ?: return@filter false
            (plan.billMonth ?: entry.date.take(7)) == m.toString()
        }
    }

    LazyColumn(contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        item {
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.fillMaxWidth()) {
                if (!showArchived) FilledTonalButton(onClick = onAdd) {
                    Icon(kattoIconVector("plus"), null)
                    Spacer(Modifier.width(Space.sm))
                    Text("Adicionar cartão")
                }
                if (s.cards.any(Card::archived)) TextButton(onClick = { showArchived = !showArchived }) {
                    Text(if (showArchived) "Ver cartões ativos" else "Ver cartões arquivados")
                }
            }
        }
        if (visibleCards.isEmpty() && bankInstallments.isEmpty() && !showArchived) {
            item { EmptyState("Seus cartões", "Cadastre um cartão para acompanhar faturas e parcelas.") }
        }
        items(visibleCards, key = { it.id }) { card ->
            val dueDate = Finance.dayInMonth(m, card.dueDay).format(dueFormatter)
            val invoice = invoices[card.id]
            CardVisual(
                name = card.name, color = card.color, texture = card.texture,
                amount = invoice?.total ?: 0L, due = "Vence em $dueDate", status = invoice?.status,
                modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Ver detalhes de ${card.name}") {
                    detailId = card.id
                },
            )
        }
        if (!showArchived && bankInstallments.isNotEmpty()) {
            item { Heading("Parcelas do Open Finance") }
            items(bankInstallments, key = { it.id }) { entry ->
                EntryRow(entry, s, tabularDigits = true) { onBankEntry(entry) }
            }
        }
    }

    visibleCards.firstOrNull { it.id == detailId }?.let { card ->
        val invoice = invoices[card.id]
        val due = invoice?.due ?: 0L
        val remaining = remember(s.entries, bills) { Finance.pendingInstallments(s.entries, bills) }
        val purchases = invoice?.purchases.orEmpty()
        ModalBottomSheet(onDismissRequest = { detailId = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            LazyColumn(
                contentPadding = PaddingValues(start = Space.lg, end = Space.lg, bottom = Space.xl),
                verticalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                item {
                    Text(card.name, style = MaterialTheme.typography.headlineSmall)
                    val closingMonth = if (card.dueDay <= card.closingDay) m.minusMonths(1) else m
                    Text("Fechamento em ${Finance.dayInMonth(closingMonth, card.closingDay).format(dueFormatter)}", style = MaterialTheme.typography.bodyMedium)
                }
                if (invoice != null) item {
                    Surface(shape = ShapeTokens.surface, color = MaterialTheme.colorScheme.surface) {
                        Column(Modifier.fillMaxWidth().padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(Space.sm),
                                verticalArrangement = Arrangement.spacedBy(Space.xs),
                            ) {
                                Text("Fatura do mês", Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.labelLarge)
                                invoice.status?.let { InvoiceStatusBadge(it, Modifier.align(Alignment.CenterVertically)) }
                            }
                            Text(money(invoice.total), style = MaterialTheme.typography.titleLarge)
                            Text("Vencimento em ${Finance.dayInMonth(m, card.dueDay).displayDate()}", style = MaterialTheme.typography.bodyMedium)
                            if (invoice.paidOn != null) {
                                Text("Paga em ${invoice.paidOn.displayDate()}", style = MaterialTheme.typography.bodyMedium)
                            } else if (due > 0L) {
                                Text("A pagar ${money(due)}", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
                item { Heading("Parcelas nesta fatura") }
                if (purchases.isEmpty()) item { Text("Nenhuma compra nesta fatura.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(purchases, key = { it.id }) { entry ->
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable(role = Role.Button, onClickLabel = "Abrir parcela de ${entry.title}") {
                                detailId = null
                                onInstallment(entry)
                            }
                            .heightIn(min = Space.xxl).padding(vertical = Space.sm),
                        horizontalArrangement = Arrangement.spacedBy(Space.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryBadge(s.categories.firstOrNull { it.id == entry.category })
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                            Text(entry.title, style = MaterialTheme.typography.bodyLarge)
                            if (entry.purchaseDate.isNotEmpty()) {
                                Text(
                                    "Compra em ${LocalDate.parse(entry.purchaseDate).displayDate()}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text("Parcela ${entry.installment} de ${entry.installmentCount} · ${remaining[entry.purchaseId] ?: 0} em faturas pendentes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(money(entry.amount), style = MaterialTheme.typography.titleSmall)
                        Icon(kattoIconVector("right"), null)
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        if (!card.archived) Button(onClick = { detailId = null; onPurchase(card) }, modifier = Modifier.fillMaxWidth()) { Text("Nova compra") }
                        OutlinedButton(onClick = { pay = card }, enabled = due > 0, modifier = Modifier.fillMaxWidth()) {
                            Text(if (invoice?.status == InvoiceStatus.PAID) "Fatura paga" else "Pagar fatura")
                        }
                        if (!card.archived) {
                            TextButton(onClick = { detailId = null; onCustomize(card) }, modifier = Modifier.fillMaxWidth()) { Text("Personalizar capa") }
                            TextButton(onClick = { detailId = null; onRemove(card) }, modifier = Modifier.fillMaxWidth()) {
                                Text("Excluir cartão", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
    pay?.let { card ->
        val due = bills[card.id to m] ?: 0L
        val matches = remember(s.entries, due) { Finance.ofxInvoicePayments(s.entries, due) }
        var choice by remember(card.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { pay = null }, title = { Text("Registrar pagamento?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    if (matches.isEmpty()) Text("Registre o pagamento de ${money(due)} com a data de hoje.")
                    else {
                        Text("Há débitos OFX recentes de ${money(due)}. Se um deles já pagou esta fatura, selecione-o para aproveitar o débito.")
                        Column(Modifier.selectableGroup()) {
                            val options = listOf(null to "Registrar um novo pagamento") + matches.map {
                                it.id to "${it.title} · ${LocalDate.parse(it.date).displayDate()}"
                            }
                            options.forEach { (id, label) ->
                                Row(Modifier.fillMaxWidth().selectable(choice == id, role = Role.RadioButton) { choice = id }
                                    .heightIn(min = Space.xxl), verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected = choice == id, onClick = null)
                                    Spacer(Modifier.width(Space.sm))
                                    Text(label)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { onPay(card, choice); pay = null }) { Text("Confirmar pagamento") } },
            dismissButton = { TextButton(onClick = { pay = null }) { Text("Cancelar") } },
        )
    }
}


@Composable fun RecurringScreen(
    s: Snapshot,
    subscriptions: Boolean,
    month: YearMonth,
    onBankEntry: (Entry) -> Unit,
    onUpcomingEntry: (Entry) -> Unit,
    onAdd: () -> Unit,
    onDelete: (Recurring) -> Unit,
    onChangePayment: (Recurring) -> Unit,
) {
    val rules=s.recurring.filter{it.subscription==subscriptions}
    val salaries = remember(s.entries, month, subscriptions) {
        if (subscriptions) emptyList() else BankLedgerIntegration.detectedSalaries(s.entries, month)
    }
    val today = LocalDate.now()
    val upcomingCharges = remember(s.entries, s.recurring, s.deletedRecurringOccurrences, month, subscriptions, today) {
        if (subscriptions) upcomingSubscriptionCharges(s, month, today) else emptyList()
    }
    var remove by remember{mutableStateOf<Recurring?>(null)}
    var catalogSearch by remember { mutableStateOf("") }
    var catalogExpanded by remember { mutableStateOf(false) }
    fun LazyListScope.ruleRows(rows: List<Recurring>) {
        items(rows, key = { it.id }) { rule ->
            val label = if (rule.annual) {
                val first = YearMonth.parse(rule.startMonth)
                val next = if (month <= first) first else YearMonth.of(month.year, first.month).let {
                    if (it < month) it.plusYears(1) else it
                }
                "Anual · ${Finance.dayInMonth(next, rule.day).displayDate()} · ${money(rule.amount)} por ano\n${money((rule.amount + 6) / 12)}/mês em média"
            } else {
                val type = if (rule.kind == "income") "Receita" else "Despesa"
                "Dia ${rule.day} · $type · ${money(rule.amount)} por mês"
            }
            ListItem(
                modifier = if (subscriptions) Modifier.clickable(role = Role.Button, onClickLabel = "Alterar forma de pagamento de ${rule.title}") {
                    onChangePayment(rule)
                } else Modifier,
                leadingContent = { if (subscriptions) SubscriptionBadge(subscriptionFor(rule.title,rule.category,rule.kind,true)) else KattoIcon("repeat") },
                headlineContent = { Text(rule.title) },
                supportingContent = { Text("$label\n${categoryName(s, rule.category)}${(rule.tag ?: RecurringTag.detect(rule.kind, rule.title))?.let { " · ${it.label}" }.orEmpty()}") },
                trailingContent = { IconButton(onClick = { remove = rule }) { Icon(kattoIconVector("delete"), "Encerrar ${rule.title}") } },
            )
        }
    }
    LazyColumn(contentPadding=contentPadding,verticalArrangement=Arrangement.spacedBy(Space.md)) {
        item{FilledTonalButton(onClick=onAdd){Text(if(subscriptions)"Adicionar assinatura" else "Adicionar recorrência")}}
        if (subscriptions) {
            item { Heading(stringResource(R.string.subscription_upcoming_title)) }
            if (upcomingCharges.isEmpty()) {
                item { Text(stringResource(R.string.subscription_upcoming_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(upcomingCharges, key = { "upcoming-${it.entry.id}" }) { charge ->
                    val paymentLabel = when (charge.payment) {
                        SubscriptionPayment.CARD -> stringResource(R.string.subscription_upcoming_card)
                        SubscriptionPayment.PIX -> stringResource(R.string.subscription_upcoming_pix)
                        null -> stringResource(R.string.subscription_upcoming_method_unknown)
                    }
                    val clickModifier = if (charge.persisted) Modifier.clickable(
                        role = Role.Button,
                        onClickLabel = stringResource(R.string.subscription_upcoming_open, charge.entry.title),
                    ) { onUpcomingEntry(charge.entry) } else Modifier
                    ListItem(
                        modifier = clickModifier,
                        leadingContent = { SubscriptionBadge(subscriptionFor(charge.rule.title, charge.rule.category, charge.rule.kind, true)) },
                        headlineContent = { Text(charge.entry.title) },
                        supportingContent = {
                            Text(if (charge.persisted) {
                                stringResource(R.string.subscription_upcoming_date, LocalDate.parse(charge.entry.date).displayDate(), paymentLabel)
                            } else {
                                stringResource(R.string.subscription_upcoming_forecast, LocalDate.parse(charge.entry.date).displayDate(), paymentLabel)
                            })
                        },
                        trailingContent = { Text(money(charge.entry.amount), style = MaterialTheme.typography.labelLarge) },
                    )
                }
            }
        }
        if (subscriptions && rules.isNotEmpty()) item {
            val total = rules.sumOf(Recurring::annualCost)
            KattoPanel {
                Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Stat("Custo anual estimado", total)
                    Text("${money((total + 6) / 12)} por mês em média", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item{Text("As cobranças aparecem no mês do vencimento. O saldo realizado muda quando você confirma o lançamento.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        if(rules.isEmpty() && salaries.isEmpty())item{EmptyState("Nenhuma ${if(subscriptions)"assinatura" else "recorrência"} cadastrada","Registre o valor e o dia do mês. Dias 29, 30 e 31 se ajustam ao último dia em meses curtos.")}
        if (subscriptions) {
            val byPayment = rules.groupBy(Recurring::payment)
            for (payment in SubscriptionPayment.entries + listOf(null)) {
                val rows = byPayment[payment].orEmpty()
                if (rows.isEmpty()) continue
                item(key = "payment-${payment?.name.orEmpty()}") { Heading(payment?.section ?: "Forma de pagamento a definir") }
                ruleRows(rows)
            }
        } else {
            ruleRows(rules)
        }
        if (salaries.isNotEmpty()) {
            item {
                Heading("Salários detectados")
                Text("Recebimentos confirmados no mês atual. Para planejar próximos meses, adicione uma recorrência.", style=MaterialTheme.typography.bodySmall)
            }
            items(salaries,key={it.id}) { entry -> EntryRow(entry,s) { onBankEntry(entry) } }
        }
        if(subscriptions) {
            item { HorizontalDivider() }
            item { Text("Catálogo de assinaturas",style=MaterialTheme.typography.titleLarge) }
            item { Text("Marcas ajudam a reconhecer cobranças. A identificação não confirma contratação ou cancelamento.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant) }
            item { OutlinedTextField(catalogSearch,{catalogSearch=it},label={Text("Buscar assinatura")},leadingIcon={KattoIcon("search")},singleLine=true,modifier=Modifier.fillMaxWidth()) }
            if (catalogSearch.isBlank()) {
                item { TextButton(onClick={catalogExpanded=!catalogExpanded}){Text(if(catalogExpanded) "Ocultar catálogo" else "Ver ${subscriptionCatalog.size} serviços")} }
            }
            if(catalogExpanded || catalogSearch.isNotBlank()) {
                val matches=searchSubscriptions(catalogSearch)
                if(matches.isEmpty()) item { Text("Nenhuma assinatura encontrada. Tente outro nome.") }
                items(matches,key={"service-"+it.id}) { service ->
                    ListItem(leadingContent={SubscriptionBadge(service)},headlineContent={Text(service.name)},supportingContent={Text(service.category + if(!service.hasIcon) " · ícone genérico" else "")})
                }
            }
        }
    }
    remove?.let{r->AlertDialog(onDismissRequest={remove=null},title={Text("Encerrar ${r.title}?")},text={Text("Novas ocorrências deixarão de ser geradas. Os lançamentos já criados serão preservados e podem ser excluídos pelo Extrato. Isso não cancela um serviço contratado com a empresa.")},confirmButton={TextButton(onClick={onDelete(r);remove=null}){Text("Encerrar recorrência")}},dismissButton={TextButton(onClick={remove=null}){Text("Voltar")}})}
}

@Composable
fun GoalsScreen(s: Snapshot, tab: Boolean, onTab: (Boolean) -> Unit, onAdd: (Boolean) -> Unit,
    onDeposit: (Goal) -> Unit, onEdit: (Goal) -> Unit,
) {
    val pager = rememberPagerState(initialPage = if (tab) 1 else 0) { 2 }
    val scope = rememberCoroutineScope()
    val onTabChanged by rememberUpdatedState(onTab)
    val selectedTab by rememberUpdatedState(tab)
    val reservesScroll = rememberLazyListState()
    val goalsScroll = rememberLazyListState()
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { page ->
            if ((page == 1) != selectedTab) onTabChanged(page == 1)
        }
    }
    LaunchedEffect(tab) {
        val page = if (tab) 1 else 0
        if (pager.settledPage != page) pager.scrollToPage(page)
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(horizontal = ScreenHorizontalPadding).padding(top = Space.md)) {
            KattoTabs(listOf("Reservas", "Metas"), pager.currentPage,
                { page -> scope.launch {
                    if (android.animation.ValueAnimator.areAnimatorsEnabled()) pager.animateScrollToPage(page)
                    else pager.scrollToPage(page)
                } }, KattoTabStyle.PILL)
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
            val planned = page == 1
            val visible = s.goals.filter { !it.archived && it.targetDate.isNotEmpty() == planned }
            LazyColumn(
                Modifier.fillMaxSize(),
                state = if (planned) goalsScroll else reservesScroll,
                contentPadding = PaddingValues(start = ScreenHorizontalPadding, end = ScreenHorizontalPadding,
                    top = Space.lg, bottom = Space.huge + Space.xl + Space.sm),
                verticalArrangement = Arrangement.spacedBy(Space.lg),
            ) {
                item { Text(if (planned) "Metas com prazo" else "Suas reservas", style = MaterialTheme.typography.headlineSmall) }
                item { Text(if (planned) "Planeje quanto guardar por mês para chegar ao objetivo." else "Guarde no seu ritmo, sem prazo obrigatório.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                item { FilledTonalButton(onClick = { onAdd(planned) }, modifier = Modifier.fillMaxWidth().heightIn(min = Space.xxl)) {
                    Text(if (planned) "Criar meta" else "Criar reserva")
                } }
                if (visible.isEmpty()) item {
                    EmptyState(if (planned) "Nenhuma meta com prazo" else "Nenhuma reserva criada",
                        if (planned) "Defina um objetivo e um prazo para calcular o valor mensal sugerido." else "Crie uma reserva e guarde dinheiro quando quiser.")
                }
                items(visible, key = { it.id }) { goal -> GoalProgressCard(goal, onDeposit = { onDeposit(goal) }, onEdit = { onEdit(goal) }) }
                item { Text("Planejar não movimenta o caixa. Aportes e resgates são registrados quando você os confirma.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}
@Composable fun InvestmentsScreen(s:Snapshot,onAdd:()->Unit,onEdit:(Investment)->Unit) {
    val (archived, active) = remember(s.investments) { s.investments.partition { it.archived } }
    LazyColumn(contentPadding=contentPadding,verticalArrangement=Arrangement.spacedBy(Space.lg)) {
        item{FilledTonalButton(onClick=onAdd){Text("Adicionar posição")}}
        item{Stat(stringResource(R.string.investment_active_total), active.sumOf { it.current })}
        item{Text("Registro manual de posições já existentes. Informe o valor aplicado e atualize o valor atual quando quiser. Sem cotação automática ou recomendação de investimento. Ajustar uma posição não movimenta o caixa.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        if(s.investments.isEmpty())item{EmptyState("Seus investimentos em um só lugar","Cadastre uma posição para acompanhar sua evolução em reais.")}
        if (active.isEmpty() && archived.isNotEmpty()) item {
            EmptyState(stringResource(R.string.investment_no_active), stringResource(R.string.investment_no_active_hint))
        }
        items(active, key = { it.id }) { InvestmentRow(it, onEdit) }
        if (archived.isNotEmpty()) {
            item { Heading(stringResource(R.string.investment_archived_heading)) }
            items(archived, key = { it.id }) { InvestmentRow(it, onEdit) }
        }
    }
}

@Composable
private fun InvestmentRow(investment: Investment, onEdit: (Investment) -> Unit) {
    ListItem(
        modifier = Modifier.clickable { onEdit(investment) },
        headlineContent = { Text(investment.name) },
        supportingContent = { Text("Aplicado: ${money(investment.contributed)}\nVariação informada: ${money(investment.current - investment.contributed)}") },
        trailingContent = { Text(money(investment.current), fontWeight = FontWeight.Medium) },
    )
}
@Composable
fun CategoriesScreen(s: Snapshot, onAdd: () -> Unit, onEdit: (Category) -> Unit, onMove: (Category, Int) -> Unit, onRules: () -> Unit = {}) {
    var reordering by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val secondaryColors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface)
    LazyColumn(contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.md)) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (reordering) "Alterar ordem" else "Suas categorias", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { reordering = !reordering }, colors = secondaryColors) { Text(if (reordering) "Concluir" else "Reordenar") }
            }
        }
        item {
            if (reordering) Text("Segure a alça e arraste. Você também pode usar as setas; a ordem é salva automaticamente.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Surface(color = colors.primary, contentColor = colors.onPrimary, shape = ShapeTokens.surface) {
                    Row(Modifier.fillMaxWidth().clickable(onClick = onAdd).padding(Space.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                        Box(Modifier.size(Space.xxl), contentAlignment = Alignment.Center) { Icon(keylineIconVector("plus"), null) }
                        Text("Adicionar categoria", style = MaterialTheme.typography.titleMedium)
                    }
                }
                TextButton(onClick = onRules, colors = secondaryColors) { Text(stringResource(R.string.manage_category_rules)) }
            }
        }
        if (reordering) {
            items(s.categories, key = { it.id }) { category ->
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = ShapeTokens.surface) {
                    Column(Modifier.padding(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                            KeylineCategoryBadge(keylineCategorySymbol(category.icon, category.id))
                            Text(category.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                            DragHandle(category.name, keylineIconVector("grip-horizontal")) { onMove(category, it) }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            IconButton(onClick = { onMove(category, -1) }, enabled = category != s.categories.first()) { Icon(keylineIconVector("arrow-up"), "Mover ${category.name} para cima") }
                            IconButton(onClick = { onMove(category, 1) }, enabled = category != s.categories.last()) { Icon(keylineIconVector("arrow-down"), "Mover ${category.name} para baixo") }
                        }
                    }
                }
            }
        } else {
            categoryGroupChoices.forEach { (group, label) ->
                val categories = s.categories.filter { it.group == group }
                if (categories.isNotEmpty()) {
                    item(key = "group-$group") { Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = Space.md)) }
                    items(categories, key = { it.id }) { category ->
                        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = ShapeTokens.surface) {
                            Row(Modifier.fillMaxWidth().clickable { onEdit(category) }.padding(Space.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                                KeylineCategoryBadge(keylineCategorySymbol(category.icon, category.id))
                                Text(category.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                Icon(keylineIconVector("chevron-right"), "Editar ${category.name}")
                            }
                        }
                    }
                }
            }
        }
    }
}
@Composable fun SettingsScreen(onBackup:()->Unit,exportingBackup:Boolean,onRestore:()->Unit,onImportOfx:()->Unit,importingOfx:Boolean,notificationsEnabled:Boolean,notificationsAllowed:Boolean,onNotificationSettings:()->Unit,onDisableNotifications:()->Unit,onNotifications:()->Unit,onOpenFinance:()->Unit) {
    val context = LocalContext.current
    val version = remember(context) {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }
    LazyColumn(contentPadding=contentPadding,verticalArrangement=Arrangement.spacedBy(Space.lg)) {
        item{Text("Os registros manuais ficam na área privada do aplicativo. Open Finance usa sua conta e um servidor protegido para consultar as instituições autorizadas. Desinstalar o app apaga os dados locais. O Katto não tem anúncios.")}
        item{AppearanceSettings()}
        item{HorizontalDivider()}
        item{Heading("Backup")}
        item{Text("Exporte antes de trocar de aparelho. O arquivo JSON inclui seus registros manuais e preferências, sem criptografia; escolha um destino privado. Consulte novamente seus dados bancários após entrar na sua conta. O Katto não envia o arquivo automaticamente.")}
        item {
            Button(onClick = onBackup, enabled = !exportingBackup, modifier = Modifier.fillMaxWidth()) {
                Icon(kattoIconVector("upload"), null)
                Spacer(Modifier.width(Space.sm))
                Text(stringResource(if (exportingBackup) R.string.backup_export_running else R.string.backup_export_action))
            }
        }
        item{OutlinedButton(onClick=onRestore,modifier=Modifier.fillMaxWidth()){Icon(kattoIconVector("download"),null);Spacer(Modifier.width(Space.sm));Text("Restaurar arquivo")}}
        item{HorizontalDivider()}
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Heading("Importação de extratos")
                Text("Revise os lançamentos de um arquivo OFX antes de salvar no aparelho.", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = onImportOfx, enabled = !importingOfx, modifier = Modifier.fillMaxWidth()) {
                    Text(if (importingOfx) "Lendo OFX…" else "Importar OFX")
                }
            }
        }
        item{HorizontalDivider()}
        item{Heading("Lembretes de vencimento")}
        item{Text("Receba avisos sobre contas vencidas ou que vencem nos próximos três dias. Os avisos não mostram valores na tela bloqueada. A verificação é diária, com horário flexível.")}
        item{if(notificationsEnabled && !notificationsAllowed) {Text("O Android está bloqueando notificações deste aplicativo.",color=MaterialTheme.colorScheme.error);TextButton(onClick=onNotificationSettings){Text("Abrir configurações do Android")}}}
        item{if(notificationsEnabled) OutlinedButton(onClick=onDisableNotifications){Text("Desativar avisos")} else OutlinedButton(onClick=onNotifications){Text("Ativar avisos no Android")}}
        item{MenuRow("Open Finance",kattoIconVector("bank"),"Contas e transações com Pluggy",onOpenFinance)}
        if (!version.isNullOrBlank()) item { Text("Katto · versão $version", style = MaterialTheme.typography.bodySmall) }
    }
}
