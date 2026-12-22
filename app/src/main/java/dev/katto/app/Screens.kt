package dev.katto.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

internal val ScreenHorizontalPadding
    @Composable get() = if (LocalKattoNarrowWindow.current) Space.md else Space.lg
internal const val ALL_SPENDING_CATEGORIES = ""
private val contentPadding
    @Composable get() = PaddingValues(
        start = ScreenHorizontalPadding, end = ScreenHorizontalPadding, top = Space.md,
        bottom = if (LocalKattoShortWindow.current) Space.xxl + Space.xl else Space.huge + Space.xl + Space.sm,
    )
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
        if(action!=null) KattoTextButton(onClick=onAction){Text(action)}
    }
}
@Composable fun EmptyState(title:String,body:String?=null,action:String?=null,onAction:()->Unit={}) {
    Column(Modifier.fillMaxWidth().padding(vertical=Space.lg),verticalArrangement=Arrangement.spacedBy(Space.sm)) {
        Text(title,style=MaterialTheme.typography.titleMedium)
        if(body!=null) Text(body,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(action!=null) KattoOutlinedButton(onClick=onAction){Text(action)}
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
    hiddenWidgets: Set<String> = emptySet(),
) {
    val bills = remember(s.entries) { Finance.outstandingBills(s.entries) }
    val today = LocalDate.now()
    val balance = remember(s.entries, today) { Finance.balance(s.entries, today) }
    val projection = remember(s.entries, m, today) { Finance.projection(s.entries, m.atEndOfMonth(), today) }
    val context = LocalContext.current
    var hideBalances by remember(context) { mutableStateOf(ThemeSettings.balancesHidden(context)) }
    var showProjection by rememberSaveable { mutableStateOf(false) }
    val reducedMotion = LocalKattoMotionScale.current == 0f
    val widgetEntrance = remember { Animatable(0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) widgetEntrance.snapTo(1f)
        else widgetEntrance.animateTo(1f, MotionTokens.response())
    }
    val upcoming = remember(s.entries, m) {
        s.entries.filter { !it.paid && it.kind != "transfer" && it.cardId.isEmpty() && inMonth(it, m) }
            .sortedBy { it.date }.take(3)
    }
    LazyColumn(contentPadding = contentPadding) {
        item {
            val customize: @Composable () -> Unit = {
                KattoTextButton(onClick = onCustomize) { Icon(kattoIconVector("tune"), null); Spacer(Modifier.width(Space.sm)); Text("Personalizar") }
            }
            if (LocalKattoNarrowWindow.current || LocalDensity.current.fontScale >= 1.4f) {
                Column(Modifier.fillMaxWidth()) {
                    Text("Seu resumo", style = MaterialTheme.typography.headlineSmall)
                    Box(Modifier.align(Alignment.End)) { customize() }
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Seu resumo", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    customize()
                }
            }
        }
        item {
            val colors = MaterialTheme.colorScheme
            val projectionLinkColors = ButtonDefaults.textButtonColors(contentColor = colors.onPrimaryContainer)
            Surface(Modifier.padding(top = Space.lg), color = colors.primaryContainer, contentColor = colors.onPrimaryContainer, shape = ShapeTokens.wallet) {
                Box {
                    Column(Modifier.fillMaxWidth().padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Saldo manual realizado hoje", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.width(Space.xl))
                        }
                        VisibleBalance(money(balance), MaterialTheme.typography.displaySmall, hideBalances) {
                            AnimatedMoney(balance, MaterialTheme.typography.displaySmall)
                        }
                        Column {
                            BalanceTileLayout { tileModifier ->
                                BalanceTile(
                                    "Previsto até ${m.atEndOfMonth().format(DateTimeFormatter.ofPattern("dd/MM"))}",
                                    projection.total, "info",
                                    if (showProjection) "Ocultar cálculo do saldo previsto" else "Como foi calculado o saldo previsto?",
                                    tileModifier,
                                    expanded = showProjection, hideAmount = hideBalances,
                                ) { showProjection = !showProjection }
                                BalanceTile(
                                    "Saldo bancário", s.bankBalance, "bank",
                                    "Contas conectadas", tileModifier, hideAmount = hideBalances,
                                ) { navigate("Open Finance") }
                            }
                            AnimatedVisibility(
                                visible = showProjection,
                                enter = fadeIn(if (reducedMotion) snap() else MotionTokens.panel()) +
                                    expandVertically(if (reducedMotion) snap() else MotionTokens.panel(), expandFrom = Alignment.Top),
                                exit = fadeOut(if (reducedMotion) snap() else MotionTokens.panel()) +
                                    shrinkVertically(if (reducedMotion) snap() else MotionTokens.panel(), shrinkTowards = Alignment.Top),
                            ) {
                                Column(Modifier.padding(top = Space.lg), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                                    val current = projection.cashDate == today
                                    val invoiceIds = s.entries.filter {
                                        it.kind == "expense" && it.cardId.isNotEmpty() && it.bankAccountId.isEmpty() &&
                                            (it.cardId to YearMonth.from(LocalDate.parse(it.date))) in projection.invoices &&
                                            !LocalDate.parse(it.date).isAfter(m.atEndOfMonth())
                                    }.map(Entry::id)
                                    ProjectionAmount(if (current) "Saldo de hoje" else "Saldo em ${projection.cashDate.displayDate()}", money(projection.cash), hideBalances)
                                    ProjectionAmount("Entradas previstas", "+ ${money(projection.incomingTotal)}", hideBalances)
                                    if (projection.incoming.isNotEmpty()) KattoTextButton(enabled = showProjection, colors = projectionLinkColors, onClick = {
                                        onProjectionEntries(ProjectionFilter("Entradas previstas", projection.incoming.map(Entry::id).toSet()))
                                    }) { Text("Ver entradas previstas") }
                                    ProjectionAmount("Saídas previstas", "− ${money(projection.outgoingTotal)}", hideBalances)
                                    if (projection.outgoing.isNotEmpty() || invoiceIds.isNotEmpty()) KattoTextButton(enabled = showProjection, colors = projectionLinkColors, onClick = {
                                        onProjectionEntries(ProjectionFilter("Saídas previstas", (projection.outgoing.map(Entry::id) + invoiceIds).toSet(),
                                            projection.invoices.values.sum()))
                                    }) { Text("Ver saídas previstas") }
                                    ProjectionAmount("Saldo projetado", money(projection.total), hideBalances)
                                    Text("Inclui lançamentos locais e faturas em aberto até o fim do período.", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    // Center the 48 dp target on the header's original 24 dp icon.
                    val inset = (Space.xxl - Space.lg) / 2
                    IconToggleButton(
                        checked = hideBalances,
                        onCheckedChange = { hidden ->
                            ThemeSettings.saveBalancesHidden(context, hidden)
                            hideBalances = hidden
                        },
                        modifier = Modifier.align(Alignment.TopEnd)
                            .padding(top = inset, end = inset)
                            .size(Space.xxl)
                            .kattoFocusRing(CircleShape)
                            .semantics { stateDescription = if (hideBalances) "Saldos ocultos" else "Saldos visíveis" },
                    ) {
                        Icon(
                            kattoIconVector(if (hideBalances) "eyeoff" else "eye"),
                            contentDescription = if (hideBalances) "Mostrar saldos" else "Ocultar saldos",
                        )
                    }
                }
            }
        }
        if (s.entries.isEmpty()) item {
            Box(Modifier.padding(top = Space.lg)) {
                EmptyState("Comece pelo seu saldo", "Cadastre o saldo inicial como uma receita recebida e adicione as próximas contas.", "Adicionar lançamento", onAdd)
            }
        }
        items(widgets, key = { it }) { widget ->
            val visible = widget !in hiddenWidgets
            val openWidget: (String) -> Unit = { page -> if (visible) navigate(page) }
            OverviewWidget(visible, reducedMotion, entrance = { widgetEntrance.value }) {
                when (widget) {
                    "evolution" -> KattoPanel { CumulativeSpending(s, m); KattoTextButton(onClick = { openWidget("Extrato") }) { Text("Ver lançamentos"); Icon(kattoIconVector("right"), null) } }
                    "accounts" -> {
                        Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                            Heading("Seu dinheiro")
                            KattoPanel {
                                AccountSummaryRow("Faturas em aberto", money(bills.values.sum()), kattoIconVector("card"), hideAmount = hideBalances) { openWidget("Cartões") }
                                HorizontalDivider()
                                AccountSummaryRow("Cofrinhos", money(s.goals.sumOf { it.saved }), kattoIconVector("pig"), hideAmount = hideBalances) { openWidget("Cofrinhos") }
                                HorizontalDivider()
                                AccountSummaryRow("Investimentos", money(s.investments.filterNot { it.archived }.sumOf { it.current }), kattoIconVector("trend"), hideAmount = hideBalances) { openWidget("Investimentos") }
                            }
                        }
                    }
                    "upcoming" -> Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                        Heading("Próximos compromissos", "Agenda") { openWidget("Agenda") }
                        KattoPanel {
                            if (upcoming.isEmpty()) Text("Nenhuma conta de caixa pendente neste mês.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            upcoming.forEach { entry -> EntryRow(entry, s) { openWidget("Extrato") } }
                            s.cards.forEach { card ->
                                bills[card.id to m]?.let { value -> AccountSummaryRow(card.name, money(value), kattoIconVector("card")) { openWidget("Cartões") } }
                            }
                        }
                    }
                    "categories" -> Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                        Heading("Gastos por categoria", "Editar") { openWidget("Categorias") }
                        KattoPanel { SpendingChart(s, m) { category -> if (visible) onCategoryEntries(category) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewWidget(
    visible: Boolean,
    reducedMotion: Boolean,
    entrance: () -> Float,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = if (reducedMotion) EnterTransition.None else
            fadeIn(MotionTokens.response()) + expandVertically(MotionTokens.response(), expandFrom = Alignment.Top),
        exit = if (reducedMotion) ExitTransition.None else
            fadeOut(MotionTokens.response()) + shrinkVertically(MotionTokens.response(), shrinkTowards = Alignment.Top),
        modifier = if (visible) Modifier else Modifier.clearAndSetSemantics { invisibleToUser() },
    ) {
        Box(Modifier.padding(top = Space.lg).graphicsLayer {
            if (!reducedMotion) {
                val progress = entrance().coerceIn(0f, 1f)
                alpha = 0.8f + 0.2f * progress
                translationY = Space.sm.toPx() * (1f - progress)
            }
        }) { content() }
    }
}

@Composable
private fun BalanceTileLayout(content: @Composable (tileModifier: Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth < 288.dp || (maxWidth < 480.dp && LocalDensity.current.fontScale >= 1.4f)) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) { content(Modifier.fillMaxWidth()) }
        } else {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                content(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun BalanceTile(
    label: String, value: Long?, icon: String, action: String,
    modifier: Modifier, expanded: Boolean? = null, hideAmount: Boolean = false, onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.clip(ShapeTokens.small).kattoFocusRing().clickable(role = Role.Button, onClickLabel = action, onClick = onClick),
        shape = ShapeTokens.small, color = colors.surface, contentColor = colors.onSurface,
    ) {
        Column(Modifier.padding(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            Box(Modifier.fillMaxWidth()) {
                Icon(kattoIconVector(icon), null, Modifier.size(Space.md), tint = colors.primary)
                Icon(
                    kattoIconVector(when (expanded) { true -> "up"; false -> "down"; null -> "right" }),
                    contentDescription = null,
                    modifier = Modifier.align(Alignment.CenterEnd).size(Space.md),
                    tint = colors.onSurfaceVariant,
                )
            }
            Text(label, style = MaterialTheme.typography.bodySmall)
            if (value == null) Text("Indisponível", style = MaterialTheme.typography.titleMedium)
            else VisibleBalance(money(value), MaterialTheme.typography.titleMedium, hideAmount) {
                AnimatedMoney(value, MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
fun AccountSummaryRow(
    title: String, value: String, icon: ImageVector, supportingText: String? = null,
    hideAmount: Boolean = false, onClick: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = Space.xxl).kattoFocusRing().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            supportingText?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        val style = MaterialTheme.typography.titleSmall
        VisibleBalance(value, style, hideAmount)
        Icon(kattoIconVector("right"), null, modifier = Modifier.size(Space.md))
    }
}

@Composable
fun SpendingChart(s: Snapshot, m: YearMonth, onCategoryEntries: (String?) -> Unit = {}) {
    val spending = remember(s.entries, m) { Finance.spendingByCategory(s.entries, m) }
    val total = spending.values.sum()
    val colors = MaterialTheme.colorScheme
    val palette = nucleoChartColors(currentThemePalette(), LocalKattoIsDark.current)
    val openCategoryMonth = stringResource(R.string.spending_open_category_month)
    val percent = remember {
        NumberFormat.getPercentInstance(br).apply { maximumFractionDigits = 1 }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        if (total > 0L) {
            Text(stringResource(R.string.spending_total), style = MaterialTheme.typography.bodyMedium)
            Text(money(total), style = MaterialTheme.typography.titleLarge.withTabularDigits())
            Text(stringResource(R.string.spending_period_description), style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant)
            Column {
                spending.entries.forEachIndexed { index, (id, amount) ->
                    val share = (amount.toDouble() / total).coerceIn(0.0, 1.0)
                    val participation = if (share > 0 && share < 0.001) "<${percent.format(0.001)}" else percent.format(share)
                    HorizontalDivider(color = colors.outline)
                    Column(
                        Modifier.fillMaxWidth().heightIn(min = Space.xxl).clip(ShapeTokens.small)
                            .kattoFocusRing().clickable(
                                role = Role.Button,
                                onClickLabel = openCategoryMonth,
                                onClick = { onCategoryEntries(id) },
                            ).padding(vertical = Space.sm),
                        verticalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                            Icon(keylineIconVector(keylineCategorySymbol(s.categories.firstOrNull { it.id == id }?.icon.orEmpty(), id)),
                                null, Modifier.size(Space.md), tint = colors.onSurfaceVariant)
                            Text(categoryName(s, id), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Column(horizontalAlignment = Alignment.End) {
                                Text(money(amount), style = MaterialTheme.typography.titleSmall.withTabularDigits())
                                Text(participation, style = MaterialTheme.typography.bodySmall.withTabularDigits(), color = colors.onSurfaceVariant)
                            }
                            Icon(kattoIconVector("right"), null, Modifier.size(Space.md), tint = colors.onSurfaceVariant)
                        }
                        Box(Modifier.fillMaxWidth().height(Space.xs).clip(CircleShape).background(colors.surfaceVariant)) {
                            Box(Modifier.fillMaxWidth(share.toFloat()).fillMaxHeight()
                                .background(palette[index % palette.size], CircleShape))
                        }
                    }
                }
            }
            KattoTextButton(onClick = { onCategoryEntries(null) }) { Text(stringResource(R.string.spending_view_entries)) }
            Text(stringResource(R.string.spending_coverage), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            HorizontalDivider(color = colors.outline)
        } else {
            Text(stringResource(R.string.spending_empty), color = colors.onSurfaceVariant)
        }
        MonthlyFlowChart(s, m)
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

@Composable fun EntryRow(
    e: Entry, s: Snapshot, isPending: Boolean = false, showDate: Boolean = true,
    tabularDigits: Boolean = true, installmentSummary: String? = null, onClick: () -> Unit,
) {
    val isIncome=e.kind=="income" || (e.kind=="transfer" && e.transferIn)
    val card=s.cards.firstOrNull{it.id==e.cardId}
    val knownSubscription=s.recurring.any { it.subscription && it.title.equals(e.title, ignoreCase=true) }
    val service=subscriptionFor(e.title,e.category,e.kind,knownSubscription)
        ?: subscriptionVisualFor(e.title,e.category,e.kind)
    val stackAmount = LocalKattoNarrowWindow.current || LocalDensity.current.fontScale >= 1.4f
    val amount = remember(e.amount, e.bankAccountId, e.bankCurrency, isIncome) {
        (if (isIncome) "+" else "−") +
            (if (e.bankAccountId.isNotEmpty()) bankMoney(e.amount, e.bankCurrency) else money(e.amount))
    }
    val amountStyle = MaterialTheme.typography.labelLarge
    val amountContent: @Composable () -> Unit = {
        Text(amount, style = if (tabularDigits) amountStyle.withTabularDigits() else amountStyle)
    }
    val entryIcon: @Composable () -> Unit = {
        if (service != null) SubscriptionBadge(service, shape = CircleShape)
        else KeylineCategoryBadge(keylineLedgerSymbol(e, s.categories.firstOrNull { it.id == e.category }))
    }
    Box {
        ListItem(
            modifier = Modifier.kattoFocusRing().clickable(onClick = onClick),
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = { Text(e.title) },
            supportingContent = {
                val date=if(showDate) LocalDate.parse(e.date).format(DateTimeFormatter.ofPattern("dd/MM"))+" · " else ""
                val style = LocalTextStyle.current
                val tag = listOfNotNull(e.recurringTag?.label, e.bankInstallment?.summary(e.date)).joinToString(" · ")
                val status = when {
                    card != null && e.kind == "expense" -> "${card.name} · ${if (isPending) "Fatura pendente" else "Fatura paga"}"
                    e.bankAccountId.isNotEmpty() -> {
                        val review = when {
                            e.bankManualEntryId.isNotEmpty() -> " · Conciliado"
                            e.bankNeedsReview -> " · Revisar categoria"
                            else -> ""
                        }
                        stringResource(if (e.paid) R.string.entry_bank_confirmed else R.string.entry_bank_pending) + review
                    }
                    !e.paid -> "Pendente"
                    e.settledOn.isNotEmpty() && e.settledOn != e.date ->
                        "Realizado em ${LocalDate.parse(e.settledOn).format(DateTimeFormatter.ofPattern("dd/MM"))}"
                    else -> "Realizado"
                }
                val description = buildString {
                    append(date).append(categoryName(s, e.category))
                    if (e.installmentCount > 0 && installmentSummary == null) append(" · ${e.installment}/${e.installmentCount}")
                    if (installmentSummary == null) append('\n').append(status)
                    if (tag.isNotEmpty()) append('\n').append(tag)
                    if (installmentSummary != null) {
                        if (e.purchaseDate.isNotEmpty()) append("\nCompra em ${LocalDate.parse(e.purchaseDate).displayDate()}")
                        append('\n').append(installmentSummary)
                    }
                }
                if (stackAmount) {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        amountContent()
                        Text(description, style = if (tabularDigits) style.withTabularDigits() else style)
                    }
                } else Text(description, style = if (tabularDigits) style.withTabularDigits() else style)
            },
            leadingContent = {
                Spacer(Modifier.size(Space.xxl))
            },
            trailingContent = amountContent.takeUnless { stackAmount },
        )
        // Material places multiline leading content at the top. Keep its slot and center the icon over it.
        Box(
            Modifier.align(Alignment.CenterStart).padding(start = Space.md).size(Space.xxl),
            contentAlignment = Alignment.Center,
        ) { entryIcon() }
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
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
                if (last) Spacer(Modifier.height(Space.md))
            }
        }
    }
}

data class ProjectionFilter(val label: String, val ids: Set<String>, val invoices: Long = 0)

@Composable
private fun ProjectionAmount(label: String, value: String, hideAmount: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        VisibleBalance(value, MaterialTheme.typography.bodyMedium, hideAmount)
    }
}

@Composable
private fun VisibleBalance(
    value: String,
    style: TextStyle,
    hidden: Boolean,
    revealedContent: @Composable () -> Unit = { Text(value, style = style.withTabularDigits()) },
) {
    val hiddenLabel = stringResource(R.string.balance_hidden)
    val reducedMotion = LocalKattoMotionScale.current == 0f
    val reveal = updateTransition(hidden, label = "Visibilidade do saldo").animateFloat(
        transitionSpec = { if (targetState || reducedMotion) snap() else MotionTokens.response() },
        label = "Opacidade do saldo",
    ) { masked -> if (masked) 0f else 1f }
    Box(
        modifier = Modifier.clearAndSetSemantics {
            if (hidden) contentDescription = hiddenLabel else text = AnnotatedString(value)
        },
    ) {
        if (hidden) {
            Text("••••••", style = style.withTabularDigits())
        } else {
            Box(Modifier.graphicsLayer { alpha = reveal.value }) { revealedContent() }
        }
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
    val minimumTouchTarget = LocalMinimumInteractiveComponentSize.current
        .takeIf { it.value > Space.xxl.value } ?: Space.xxl
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides minimumTouchTarget) {
        LazyColumn(contentPadding = contentPadding) {
            item(key = "ledger-controls") {
                Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    OutlinedTextField(search, { search = it }, label = { Text("Buscar lançamento") },
                        leadingIcon = { Icon(keylineIconVector("search"), null) }, modifier = Modifier.fillMaxWidth(), singleLine = true,
                        colors = kattoOutlinedFieldColors())
                    KattoTabs(ledgerDirections, direction, { direction = it }, KattoTabStyle.LINE)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            TextButton(onClick = { filtersOpen = true }, colors = filterColors, modifier = Modifier.kattoFocusRing(CircleShape)) {
                                Text(stringResource(R.string.ledger_filters))
                                Spacer(Modifier.width(Space.xs))
                                Icon(kattoIconVector(if (filtersOpen) "up" else "down"), null, Modifier.size(Space.md))
                            }
                            DropdownMenu(expanded = filtersOpen, onDismissRequest = ::closeFilters) {
                                if (choosingDay) {
                                    DropdownMenuItem(text = { Text("Voltar aos filtros") }, onClick = { choosingDay = false }, modifier = Modifier.kattoFocusRing())
                                    groups.keys.forEach { day ->
                                        DropdownMenuItem(text = { Text(LocalDate.parse(day).displayDate()) },
                                            onClick = { selectedDay = day; closeFilters() }, modifier = Modifier.kattoFocusRing())
                                    }
                                } else {
                                    (ledgerFilters + "OFX").forEach { label ->
                                        DropdownMenuItem(text = { Text(label) }, onClick = { filter = label; closeFilters() }, modifier = Modifier.kattoFocusRing())
                                    }
                                    if (projection == null && groups.isNotEmpty()) {
                                        DropdownMenuItem(text = { Text("Filtrar por dia") }, onClick = { choosingDay = true }, modifier = Modifier.kattoFocusRing())
                                    }
                                }
                            }
                        }
                        Box {
                            TextButton(onClick = { categoriesOpen = true }, colors = filterColors, modifier = Modifier.kattoFocusRing(CircleShape)) {
                                Text(stringResource(R.string.ledger_category))
                                Spacer(Modifier.width(Space.xs))
                                Icon(kattoIconVector(if (categoriesOpen) "up" else "down"), null, Modifier.size(Space.md))
                            }
                            DropdownMenu(expanded = categoriesOpen, onDismissRequest = { categoriesOpen = false }) {
                                s.categories.forEach { option ->
                                    DropdownMenuItem(text = { Text(option.name) }, onClick = { category = option.id; categoriesOpen = false }, modifier = Modifier.kattoFocusRing())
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
                            LedgerFilterChip(
                                stringResource(R.string.spending_month_filter, label, m.month.getDisplayName(java.time.format.TextStyle.SHORT, br).trimEnd('.'), m.year),
                                onClearSpendingCategory,
                            )
                        }
                    }
                    projection?.takeIf { it.invoices > 0 }?.let {
                        Text("Faturas em aberto: ${money(it.invoices)}. A lista mostra as compras. Pagamentos parciais reduzem o total devido.", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = onCards, modifier = Modifier.kattoFocusRing(CircleShape)) { Text("Ver faturas em Cartões") }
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
}

@Composable
private fun LedgerFilterChip(label: String, clear: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    InputChip(selected = true, onClick = clear, label = { Text(label) }, interactionSource = interaction,
        modifier = Modifier.kattoActionTarget().kattoPressScale(interaction).semantics {
        contentDescription = "Remover filtro $label"
    }.kattoFocusRing(), colors = InputChipDefaults.inputChipColors(selectedContainerColor = colors.primary, selectedLabelColor = colors.onPrimary))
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
    val scheme = MaterialTheme.colorScheme
    val tokens = LocalNucleoColors.current
    val statusColor = when {
        phase != null -> scheme.primary
        partial -> tokens.warning
        issue != null -> scheme.error
        oldest != null -> tokens.success
        else -> scheme.onSurfaceVariant
    }
    Surface(Modifier.fillMaxWidth(), shape = ShapeTokens.small, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(horizontal = Space.md, vertical = Space.xs)) {
            Row(Modifier.fillMaxWidth().heightIn(min = Space.xxl),
                horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) {
                        Icon(keylineIconVector(icon), contentDescription = null, modifier = Modifier.size(Space.md), tint = statusColor)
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
                KattoTextButton(onClick = refresh, enabled = phase == null,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.align(Alignment.Top).semantics { contentDescription = "Sincronizar extrato bancário" }) { Text("Sincronizar") }
            }
            issue?.takeIf { phase == null }?.let {
                Text(it, Modifier.padding(bottom = Space.sm), style = MaterialTheme.typography.bodySmall)
            }
            if (dates.size > 1) {
                KattoTextButton(onClick = { details = !details },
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

@Composable fun CalendarScreen(s: Snapshot, m: YearMonth, interactive: Boolean = true, onEntry: (Entry) -> Unit) {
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
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                    java.time.DayOfWeek.entries.forEach { day ->
                        val fullName = day.getDisplayName(java.time.format.TextStyle.FULL, br)
                        val shortName = day.getDisplayName(java.time.format.TextStyle.SHORT, br).trimEnd('.')
                            .replaceFirstChar { it.titlecase(br) }
                        Text(shortName, modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = fullName },
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                    }
                }
                (0 until ((offset+m.lengthOfMonth()+6)/7)).forEach{week->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(Space.xs)) {
                        for (day in 0..6) {
                            val value=week*7+day-offset+1
                            if (value !in 1..m.lengthOfMonth()) {
                                Spacer(Modifier.weight(1f))
                                continue
                            }
                            val has=value in pendingDays
                            val selectedDay = value == selected
                            val colors = MaterialTheme.colorScheme
                            val dayModifier = Modifier.weight(1f).heightIn(min = Space.xxl)
                                .kattoFocusRing().selectable(
                                        selected = selectedDay,
                                        enabled = interactive,
                                        role = Role.RadioButton,
                                        onClick = { selected = value },
                                    )
                                    .semantics {
                                        contentDescription = "Dia $value${if (has) ", com compromisso pendente" else ""}"
                                    }
                            Surface(
                                modifier = dayModifier,
                                color = if (selectedDay) colors.primary else colors.surface,
                                contentColor = if (selectedDay) colors.onPrimary else colors.onSurface,
                                shape = ShapeTokens.small,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(vertical = Space.xs),
                                ) {
                                    Text("$value", style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (has) FontWeight.Bold else FontWeight.Normal)
                                    Box(
                                        Modifier.size(Space.sm).background(
                                            if (has) (if (selectedDay) colors.onPrimary else colors.primary) else Color.Transparent,
                                            CircleShape,
                                        ),
                                    )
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
                .kattoFocusRing().clickable(role = Role.Button, onClick = onClick)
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
        modifier = Modifier.kattoFocusRing().clickable(onClick = onClick),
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
    val bankInstallments = remember(s.entries, m) {
        s.entries.filter { entry ->
            val plan = entry.bankInstallment ?: return@filter false
            (plan.billMonth ?: entry.date.take(7)) == m.toString()
        }
    }

    LazyColumn(contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        item {
            Column(horizontalAlignment = Alignment.End, modifier = Modifier.fillMaxWidth()) {
                if (!showArchived) KattoTonalButton(onClick = onAdd) {
                    Icon(kattoIconVector("plus"), null)
                    Spacer(Modifier.width(Space.sm))
                    Text("Adicionar cartão")
                }
                if (s.cards.any(Card::archived)) KattoTextButton(onClick = { showArchived = !showArchived }) {
                    Text(if (showArchived) "Ver cartões ativos" else "Ver cartões arquivados")
                }
            }
        }
        if (visibleCards.isEmpty() && bankInstallments.isEmpty() && !showArchived) {
            item { EmptyState("Seus cartões", "Cadastre um cartão para acompanhar faturas e parcelas.") }
        }
        items(visibleCards, key = { it.id }) { card ->
            val dueDate = Finance.dayInMonth(m, card.dueDay).format(cardCycleDateFormat)
            val invoice = invoices[card.id]
            CardVisual(
                name = card.name, tone = AppearanceTone.fromStored(card.color), texture = card.texture,
                amount = invoice?.total ?: 0L, due = "Vence em $dueDate", status = invoice?.status,
                modifier = Modifier.kattoFocusRing().clickable(role = Role.Button, onClickLabel = "Ver detalhes de ${card.name}") {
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
            KattoDialogMotionOwner()
            LazyColumn(
                contentPadding = PaddingValues(start = Space.lg, end = Space.lg, bottom = Space.xl),
                verticalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                item {
                    Text(card.name, style = MaterialTheme.typography.headlineSmall)
                    val closingMonth = if (card.dueDay <= card.closingDay) m.minusMonths(1) else m
                    Text("Fechamento em ${Finance.dayInMonth(closingMonth, card.closingDay).format(cardCycleDateFormat)}", style = MaterialTheme.typography.bodyMedium)
                }
                if (invoice != null) item { CardInvoiceSummary(invoice, Finance.dayInMonth(m, card.dueDay)) }
                item { Heading("Parcelas nesta fatura") }
                if (purchases.isEmpty()) item { Text("Nenhuma compra nesta fatura.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                items(purchases, key = { it.id }) { entry ->
                    EntryRow(entry, s, isPending = due > 0L, showDate = false,
                        installmentSummary = "Parcela ${entry.installment} de ${entry.installmentCount} · ${remaining[entry.purchaseId] ?: 0} em faturas pendentes",
                    ) {
                        detailId = null
                        onInstallment(entry)
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                        if (!card.archived) KattoPrimaryButton(onClick = { detailId = null; onPurchase(card) }, modifier = Modifier.fillMaxWidth()) { Text("Nova compra") }
                        KattoOutlinedButton(onClick = { pay = card }, enabled = due > 0, modifier = Modifier.fillMaxWidth()) {
                            Text(if (invoice?.status == InvoiceStatus.PAID) "Fatura paga" else "Pagar fatura")
                        }
                        if (!card.archived) {
                            KattoTextButton(onClick = { detailId = null; onCustomize(card) }, modifier = Modifier.fillMaxWidth()) { Text("Personalizar capa") }
                            KattoTextButton(onClick = { detailId = null; onRemove(card) }, modifier = Modifier.fillMaxWidth()) {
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
            onDismissRequest = { pay = null }, title = {
                KattoDialogMotionOwner()
                Text("Registrar pagamento?")
            },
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
                                Row(Modifier.fillMaxWidth().kattoFocusRing().selectable(choice == id, role = Role.RadioButton) { choice = id }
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
            confirmButton = { KattoTextButton(onClick = { onPay(card, choice); pay = null }) { Text("Confirmar pagamento") } },
            dismissButton = { KattoTextButton(onClick = { pay = null }) { Text("Cancelar") } },
        )
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CardInvoiceSummary(invoice: Finance.CardInvoice, dueDate: LocalDate) {
    val due = invoice.due
    Surface(shape = ShapeTokens.surface, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text("Fatura do mês", Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.labelLarge)
                invoice.status?.let { InvoiceStatusBadge(it, Modifier.align(Alignment.CenterVertically)) }
            }
            Text(money(invoice.total), style = MaterialTheme.typography.titleLarge.withTabularDigits())
            Text("Vence em ${dueDate.format(cardCycleDateFormat)}", style = MaterialTheme.typography.bodyMedium)
            if (invoice.total > 0L) {
                val paidFraction = (1.0 - due.toDouble() / invoice.total).coerceIn(0.0, 1.0)
                LinearProgressIndicator(progress = { paidFraction.toFloat() }, modifier = Modifier.fillMaxWidth())
                Text("${NumberFormat.getPercentInstance(br).format(paidFraction)} da fatura paga",
                    style = MaterialTheme.typography.bodySmall.withTabularDigits())
            }
            if (invoice.paidOn != null) {
                Text("Paga em ${invoice.paidOn.displayDate()}", style = MaterialTheme.typography.bodyMedium)
            } else if (due > 0L) {
                Text("A pagar ${money(due)}", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private val cardCycleDateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d 'de' MMMM", br)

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
            val payment = if (subscriptions) when (rule.payment) {
                SubscriptionPayment.CARD -> "Cartão"
                SubscriptionPayment.PIX -> "Pix"
                null -> "Forma de pagamento a definir"
            } else null
            ListItem(
                modifier = if (subscriptions) Modifier.kattoFocusRing().clickable(role = Role.Button, onClickLabel = "Alterar forma de pagamento de ${rule.title}") {
                    onChangePayment(rule)
                } else Modifier,
                leadingContent = { if (subscriptions) SubscriptionBadge(subscriptionFor(rule.title,rule.category,rule.kind,true)) else KattoIcon("repeat") },
                headlineContent = { Text(rule.title) },
                supportingContent = {
                    val method = payment?.let { if (rule.annual) "$it\n" else "$it · ${money(rule.annualCost)} por ano\n" }.orEmpty()
                    Text("$method$label\n${categoryName(s, rule.category)}${(rule.tag ?: RecurringTag.detect(rule.kind, rule.title))?.let { " · ${it.label}" }.orEmpty()}",
                        style = LocalTextStyle.current.withTabularDigits())
                },
                trailingContent = { IconButton(onClick = { remove = rule }, modifier = Modifier.kattoFocusRing(CircleShape)) { Icon(kattoIconVector("delete"), "Encerrar ${rule.title}") } },
            )
        }
    }
    LazyColumn(contentPadding=contentPadding,verticalArrangement=Arrangement.spacedBy(Space.md)) {
        item{KattoTonalButton(onClick=onAdd){Text(if(subscriptions)"Adicionar assinatura" else "Adicionar recorrência")}}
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
                    val clickModifier = if (charge.persisted) Modifier.kattoFocusRing().clickable(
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
            item { OutlinedTextField(catalogSearch,{catalogSearch=it},label={Text("Buscar assinatura")},leadingIcon={KattoIcon("search")},singleLine=true,modifier=Modifier.fillMaxWidth(),
                colors = kattoOutlinedFieldColors()) }
            if (catalogSearch.isBlank()) {
                item { KattoTextButton(onClick={catalogExpanded=!catalogExpanded}){Text(if(catalogExpanded) "Ocultar catálogo" else "Ver ${subscriptionCatalog.size} serviços")} }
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
    remove?.let{r->AlertDialog(onDismissRequest={remove=null},title={KattoDialogMotionOwner();Text("Encerrar ${r.title}?")},text={Text("Novas ocorrências deixarão de ser geradas. Os lançamentos já criados serão preservados e podem ser excluídos pelo Extrato. Isso não cancela um serviço contratado com a empresa.")},confirmButton={KattoTextButton(onClick={onDelete(r);remove=null}){Text("Encerrar recorrência")}},dismissButton={KattoTextButton(onClick={remove=null}){Text("Voltar")}})}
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
    val reducedMotion = LocalKattoMotionScale.current == 0f
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { page ->
            if ((page == 1) != selectedTab) onTabChanged(page == 1)
        }
    }
    LaunchedEffect(tab) {
        val page = if (tab) 1 else 0
        if (pager.targetPage != page) {
            if (reducedMotion) pager.scrollToPage(page)
            else pager.animateScrollToPage(page, animationSpec = MotionTokens.response())
        }
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.padding(horizontal = ScreenHorizontalPadding).padding(top = Space.md)) {
            KattoTabs(listOf("Reservas", "Metas"), pager.currentPage,
                { page -> scope.launch {
                    if (!reducedMotion) pager.animateScrollToPage(page, animationSpec = MotionTokens.response())
                    else pager.scrollToPage(page)
                } }, KattoTabStyle.PILL,
                pillPosition = { pager.currentPage + pager.currentPageOffsetFraction },
            )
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
                item { KattoTonalButton(onClick = { onAdd(planned) }, modifier = Modifier.fillMaxWidth()) {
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
        item{KattoTonalButton(onClick=onAdd){Text("Adicionar posição")}}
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
    val change = investment.current - investment.contributed
    val signedValue = when {
        change > 0 -> "+${money(change)}"
        change < 0 -> "−${money(-change)}"
        else -> money(0)
    }
    val description = when {
        change > 0 -> "Valorização"
        change < 0 -> "Desvalorização"
        else -> "Sem variação"
    }
    ListItem(
        modifier = Modifier.kattoFocusRing().clickable { onEdit(investment) },
        headlineContent = { Text(investment.name) },
        supportingContent = {
            Text("Aplicado: ${money(investment.contributed)}\n$description · $signedValue",
                style = LocalTextStyle.current.withTabularDigits())
        },
        trailingContent = { Text(money(investment.current), fontWeight = FontWeight.Medium, style = LocalTextStyle.current.withTabularDigits()) },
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
                KattoTextButton(onClick = { reordering = !reordering }, colors = secondaryColors) { Text(if (reordering) "Concluir" else "Reordenar") }
            }
        }
        item {
            if (reordering) Text("Segure a alça e arraste. Você também pode usar as setas; a ordem é salva automaticamente.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Surface(color = colors.primary, contentColor = colors.onPrimary, shape = ShapeTokens.surface) {
                    Row(Modifier.fillMaxWidth().kattoFocusRing().clickable(onClick = onAdd).padding(Space.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                        Box(Modifier.size(Space.xxl), contentAlignment = Alignment.Center) { Icon(keylineIconVector("plus"), null) }
                        Text("Adicionar categoria", style = MaterialTheme.typography.titleMedium)
                    }
                }
                KattoTextButton(onClick = onRules, colors = secondaryColors) { Text(stringResource(R.string.manage_category_rules)) }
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
                            IconButton(onClick = { onMove(category, -1) }, enabled = category != s.categories.first(), modifier = Modifier.kattoFocusRing(CircleShape)) { Icon(keylineIconVector("arrow-up"), "Mover ${category.name} para cima") }
                            IconButton(onClick = { onMove(category, 1) }, enabled = category != s.categories.last(), modifier = Modifier.kattoFocusRing(CircleShape)) { Icon(keylineIconVector("arrow-down"), "Mover ${category.name} para baixo") }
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
                            Row(Modifier.fillMaxWidth().kattoFocusRing().clickable { onEdit(category) }.padding(Space.md), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.md)) {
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
        item { KattoPanel { AppearanceSettings() } }
        item{HorizontalDivider()}
        item{Heading("Backup")}
        item{Text("Exporte antes de trocar de aparelho. O arquivo JSON inclui seus registros manuais e preferências, sem criptografia; escolha um destino privado. Consulte novamente seus dados bancários após entrar na sua conta. O Katto não envia o arquivo automaticamente.")}
        item {
            KattoPrimaryButton(onClick = onBackup, enabled = !exportingBackup, modifier = Modifier.fillMaxWidth()) {
                Icon(kattoIconVector("upload"), null)
                Spacer(Modifier.width(Space.sm))
                Text(stringResource(if (exportingBackup) R.string.backup_export_running else R.string.backup_export_action))
            }
        }
        item{KattoOutlinedButton(onClick=onRestore,modifier=Modifier.fillMaxWidth()){Icon(kattoIconVector("download"),null);Spacer(Modifier.width(Space.sm));Text("Restaurar arquivo")}}
        item{HorizontalDivider()}
        item {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Heading("Importação de extratos")
                Text("Revise os lançamentos de um arquivo OFX antes de salvar no aparelho.", style = MaterialTheme.typography.bodyMedium)
                KattoOutlinedButton(onClick = onImportOfx, enabled = !importingOfx, modifier = Modifier.fillMaxWidth()) {
                    Text(if (importingOfx) "Lendo OFX…" else "Importar OFX")
                }
            }
        }
        item{HorizontalDivider()}
        item{Heading("Lembretes de vencimento")}
        item{Text("Receba avisos sobre contas vencidas ou que vencem nos próximos três dias. Os avisos não mostram valores na tela bloqueada. A verificação é diária, com horário flexível.")}
        item{if(notificationsEnabled && !notificationsAllowed) {Text("O Android está bloqueando notificações deste aplicativo.",color=MaterialTheme.colorScheme.error);KattoTextButton(onClick=onNotificationSettings){Text("Abrir configurações do Android")}}}
        item{if(notificationsEnabled) KattoOutlinedButton(onClick=onDisableNotifications){Text("Desativar avisos")} else KattoOutlinedButton(onClick=onNotifications){Text("Ativar avisos no Android")}}
        item{MenuRow("Open Finance",kattoIconVector("bank"),"Contas e transações com Pluggy",onOpenFinance)}
        if (!version.isNullOrBlank()) item { Text("Katto · versão $version", style = MaterialTheme.typography.bodySmall) }
    }
}
