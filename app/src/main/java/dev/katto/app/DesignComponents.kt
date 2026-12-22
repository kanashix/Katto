package dev.katto.app

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.LocalIndication
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

@Composable
internal fun Modifier.kattoPressScale(
    interactionSource: InteractionSource,
    enabled: Boolean = true,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val motionScale = LocalKattoMotionScale.current
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed && motionScale > 0f) MotionTokens.pressScale else 1f,
        animationSpec = if (motionScale == 0f) snap() else MotionTokens.response(),
        label = "Pressão do controle",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

@Composable
internal fun KattoPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val hovered by interactionSource.collectIsHoveredAsState()
    val tokens = LocalNucleoColors.current
    val motionScale = LocalKattoMotionScale.current
    val press by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = if (motionScale == 0f) snap() else MotionTokens.response(),
        label = "Pressão do botão",
    )
    val fraction = press.coerceIn(0f, 1f)
    val base = if (hovered) tokens.brandHover else tokens.brand
    Button(
        onClick = onClick,
        modifier = modifier.kattoActionTarget().kattoPressScale(interactionSource, enabled).kattoFocusRing(CircleShape),
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(
            containerColor = lerp(base, tokens.brandPressed, fraction),
            contentColor = lerp(tokens.onBrand, tokens.onBrandPressed, fraction),
        ).withKattoDisabledState(),
        interactionSource = interactionSource,
        content = content,
    )
}

@Composable
private fun ButtonColors.withKattoDisabledState(): ButtonColors {
    val tokens = LocalNucleoColors.current
    return copy(
        disabledContainerColor = tokens.disabledContainer,
        disabledContentColor = tokens.disabledContent,
    )
}

internal fun Modifier.kattoActionTarget(): Modifier = sizeIn(minWidth = Space.xxl, minHeight = Space.xxl)

@Composable
internal fun KattoTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    content: @Composable RowScope.() -> Unit,
) {
    TextButton(onClick = onClick, modifier = modifier.kattoActionTarget().kattoFocusRing(CircleShape),
        enabled = enabled, colors = colors.withKattoDisabledState(), content = content)
}

@Composable
internal fun KattoTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    FilledTonalButton(onClick = onClick, modifier = modifier.kattoActionTarget().kattoFocusRing(CircleShape),
        enabled = enabled, colors = ButtonDefaults.filledTonalButtonColors().withKattoDisabledState(), content = content)
}

@Composable
internal fun KattoOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    OutlinedButton(onClick = onClick, modifier = modifier.kattoActionTarget().kattoFocusRing(CircleShape),
        enabled = enabled, colors = ButtonDefaults.outlinedButtonColors().withKattoDisabledState(),
        border = if (enabled) ButtonDefaults.outlinedButtonBorder(enabled) else null, content = content)
}

val categoryIconChoices = listOf(
    "shopping-cart" to "Mercado", "home" to "Casa", "bus" to "Transporte",
    "health" to "Saúde", "gamepad" to "Lazer", "shopping-bag" to "Compras",
    "restaurant" to "Restaurantes", "repeat" to "Assinaturas", "banknote" to "Receitas",
    "plane" to "Viagens", "school" to "Estudos", "pets" to "Pets",
    "coffee" to "Café", "personal" to "Gastos pessoais", "category" to "Outros",
)
val categoryGroupChoices = listOf("everyday" to "Dia a dia", "lifestyle" to "Estilo de vida", "income" to "Recebimentos")
internal fun appearanceSwatch(tone: AppearanceTone, tokens: NucleoColors): Pair<Color, Color> {
    return when (tone) {
        AppearanceTone.TINTED -> tokens.soft to tokens.ink
        AppearanceTone.ELEVATED -> tokens.elevated to tokens.ink
        AppearanceTone.NEUTRAL -> tokens.background to tokens.ink
        AppearanceTone.INVERSE -> tokens.ink to tokens.background
    }
}

fun categoryIcon(name: String): ImageVector = kattoIconVector(when(name) {
    "shopping-cart", "food" -> "cart"
    "home" -> "home"
    "bus", "transport" -> "car"
    "health" -> "health"
    "gamepad", "leisure" -> "gamepad"
    "shopping-bag" -> "bag"
    "restaurant" -> "food"
    "repeat", "subscriptions" -> "repeat"
    "banknote", "income" -> "bank"
    "plane" -> "plane"
    "school", "pets", "coffee" -> name
    "personal", "personal-spending" -> "personal"
    else -> "other"
})

@Composable
fun CategoryBadge(category: Category?, modifier: Modifier = Modifier) {
    val (background, ink) = appearanceSwatch(AppearanceTone.fromStored(category?.color), LocalNucleoColors.current)
    Surface(color = background, contentColor = ink, border = androidx.compose.foundation.BorderStroke(1.dp, ink), shape = CircleShape, modifier = modifier.size(Space.xxl)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(categoryIcon(category?.icon?.takeUnless { it == "category" } ?: category?.id.orEmpty()), null)
        }
    }
}

internal fun keylineCategorySymbol(icon: String, categoryId: String): String = when (icon) {
    "shopping-cart" -> if (categoryId == "food") "utensils" else "shopping-cart"
    "restaurant" -> "utensils"
    "home" -> "house"
    "bus" -> "car"
    "health" -> "briefcase-medical"
    "banknote" -> "wallet"
    "school" -> "book-open"
    "pets" -> "paw-print"
    "personal" -> "user"
    "gamepad", "shopping-bag", "repeat", "plane", "coffee" -> icon
    else -> "more-horizontal"
}

@Composable
internal fun KeylineCategoryBadge(symbol: String, container: Color = MaterialTheme.colorScheme.surfaceContainerLow) {
    val ink = MaterialTheme.colorScheme.onSurface
    Surface(
        modifier = Modifier.size(Space.xxl),
        shape = CircleShape,
        color = lerp(container, ink, 0.09f),
        contentColor = ink,
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(keylineIconVector(symbol), null) }
    }
}

@Composable
fun KattoPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = modifier.fillMaxWidth(), shape = ShapeTokens.card, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.md), content = content)
    }
}

internal enum class KattoTabStyle { LINE, PILL, SEGMENT }

@Composable
internal fun KattoTabs(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    style: KattoTabStyle,
    pillPosition: (() -> Float)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val framed = style != KattoTabStyle.LINE
    val shape = if (style == KattoTabStyle.PILL) CircleShape else ShapeTokens.small
    val track = if (framed) Modifier.background(colors.surfaceContainerLow, shape).padding(Space.xs) else Modifier
    val pillInMotion by remember(pillPosition, selected) {
        derivedStateOf { pillPosition?.let { abs(it() - selected) > 0.001f } == true }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().then(track)) {
        val slotWidth = maxWidth / labels.size
        val offset by animateDpAsState(
            targetValue = slotWidth * selected,
            animationSpec = if (pillPosition != null || LocalKattoMotionScale.current == 0f) snap() else MotionTokens.response(),
            label = "indicador de aba",
        )
        if (framed) {
            val fill = when {
                style != KattoTabStyle.PILL -> colors.surfaceContainerHighest
                pillInMotion -> colors.primaryContainer
                else -> colors.primary
            }
            Box(Modifier.matchParentSize()) {
                Surface(
                    modifier = Modifier.offset {
                        val position = pillPosition?.invoke()?.coerceIn(0f, labels.lastIndex.toFloat())
                        IntOffset(((position?.let { slotWidth * it }) ?: offset).roundToPx(), 0)
                    }.width(slotWidth).fillMaxHeight(),
                    shape = shape,
                    color = fill,
                    border = if (style == KattoTabStyle.SEGMENT) androidx.compose.foundation.BorderStroke(1.dp, colors.outline) else null,
                ) {}
            }
        }
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            labels.forEachIndexed { index, label ->
                val active = index == selected
                val interactionSource = remember(label) { MutableInteractionSource() }
                Box(
                    modifier = Modifier.weight(1f)
                        .heightIn(min = Space.xxl)
                        .kattoPressScale(interactionSource)
                        .kattoFocusRing().selectable(
                            selected = active,
                            role = Role.Tab,
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            onClick = { onSelect(index) },
                        )
                        .padding(horizontal = Space.xs, vertical = Space.sm),
                    contentAlignment = Alignment.Center,
                ) {
                    val ink = when {
                        active && style == KattoTabStyle.PILL && !pillInMotion -> colors.onPrimary
                        active -> colors.onSurface
                        else -> colors.onSurfaceVariant
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalAlignment = Alignment.CenterVertically) {
                        if (style == KattoTabStyle.SEGMENT) {
                            Box(Modifier.size(Space.md)) {
                                if (active) Icon(kattoIconVector("check"), null, tint = ink)
                            }
                        }
                        Text(label, color = ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            style = MaterialTheme.typography.labelLarge, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
        }
        if (!framed) {
            HorizontalDivider(Modifier.align(Alignment.BottomCenter), color = colors.outline)
            Box(Modifier.align(Alignment.BottomStart).offset { IntOffset(offset.roundToPx(), 0) }.width(slotWidth).height(2.dp).background(colors.primary))
        }

    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardVisual(
    name: String,
    tone: AppearanceTone,
    texture: CardTexture,
    modifier: Modifier = Modifier,
    amount: Long? = null,
    due: String? = null,
    status: InvoiceStatus? = null,
) {
    val (background, foreground) = appearanceSwatch(tone, LocalNucleoColors.current)
    Surface(
        modifier = modifier.fillMaxWidth(), color = background, contentColor = foreground,
        shape = ShapeTokens.wallet,
        border = androidx.compose.foundation.BorderStroke(1.dp, foreground.copy(alpha = 0.28f)),
    ) {
        Row(
            Modifier.padding(Space.md),
            horizontalArrangement = Arrangement.spacedBy(Space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text(name.ifBlank { "Meu cartão" }, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (amount != null) {
                    Text("Fatura do mês", style = MaterialTheme.typography.bodyMedium)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Space.sm),
                        verticalArrangement = Arrangement.spacedBy(Space.xs),
                    ) {
                        Text(money(amount), Modifier.align(Alignment.CenterVertically), style = MaterialTheme.typography.headlineSmall.withTabularDigits(), fontWeight = FontWeight.SemiBold)
                        if (status != null) InvoiceStatusBadge(status, Modifier.align(Alignment.CenterVertically), compact = true)
                    }
                }
                if (due != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Text(due, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium)
                        Icon(kattoIconVector("right"), null, Modifier.size(Space.md))
                    }
                }
            }
            CardCoverArt(texture, foreground)
        }
    }
}

@Composable
internal fun InvoiceStatusBadge(status: InvoiceStatus, modifier: Modifier = Modifier, compact: Boolean = false) {
    val tokens = LocalNucleoColors.current
    val ink = when (status) {
        InvoiceStatus.OPEN -> tokens.warning
        InvoiceStatus.PAID -> tokens.success
    }
    Surface(modifier, shape = if (compact) ShapeTokens.small else CircleShape, color = tokens.elevated, contentColor = ink) {
        Row(
            Modifier.widthIn(min = 96.dp).heightIn(min = Space.lg).padding(horizontal = Space.sm),
            horizontalArrangement = Arrangement.spacedBy(Space.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(kattoIconVector(status.symbol), null, Modifier.size(Space.md))
            Text(status.label.uppercase(br), style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clearAndSetSemantics { text = AnnotatedString(status.label) })
        }
    }
}

@Composable
private fun CardCoverArt(texture: CardTexture, ink: Color) {
    if (texture == CardTexture.PLAIN) {
        Box(Modifier.size(Space.huge), contentAlignment = Alignment.Center) {
            KattoIcon("card", tint = ink)
        }
        return
    }
    Canvas(Modifier.size(Space.huge)) {
        val color = ink.copy(alpha = 0.46f)
        val stroke = 1.dp.toPx()
        val step = Space.sm.toPx()
        when (texture) {
            CardTexture.RINGS -> {
                val center = Offset(size.width * 0.55f, size.height * 0.45f)
                for (ring in 1..3) drawCircle(color, ring * step, center, style = Stroke(stroke))
            }
            CardTexture.DIAGONAL -> {
                for (line in -2..2) {
                    val shift = line * step
                    drawLine(color, Offset(step + shift.coerceAtLeast(0f), size.height - step + shift.coerceAtMost(0f)),
                        Offset(size.width - step + shift.coerceAtMost(0f), step + shift.coerceAtLeast(0f)), stroke)
                }
            }
            CardTexture.DOTS -> {
                for (row in 1..7) for (column in 1..7) {
                    drawCircle(color, stroke, Offset(column * step, row * step))
                }
            }
            CardTexture.PLAIN -> Unit
        }
    }
}

@Composable
fun CumulativeSpending(s: Snapshot, month: YearMonth) {
    val daily = remember(s.entries, month) {
        val expenses = s.entries.asSequence()
            .filter { it.kind == "expense" && (it.bankAccountId.isEmpty() ||
                it.bankCurrency == "BRL" && it.bankStatus == "POSTED" && it.bankManualEntryId.isEmpty()) }
            .map { LocalDate.parse(it.date) to it.amount }
            .filter { (date, _) -> YearMonth.from(date) == month }
            .toList()
        (1..month.lengthOfMonth()).map { day -> expenses.sumOf { (date, amount) -> if (date.dayOfMonth <= day) amount else 0L } }
    }
    val total = daily.lastOrNull() ?: 0L
    val primary = MaterialTheme.colorScheme.onSurface
    val chartFill = MaterialTheme.colorScheme.surfaceVariant
    val grid = MaterialTheme.colorScheme.outline
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Text("Gastos no mês", style = MaterialTheme.typography.titleMedium)
        Text(money(total), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold)
        Text("Despesas cadastradas, previstas e realizadas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Canvas(Modifier.fillMaxWidth().height(136.dp).semantics { contentDescription = "Evolução acumulada de despesas em ${month.monthValue}/${month.year}: ${money(total)}. O detalhe por categoria aparece abaixo." }) {
            val floor = size.height - 2.dp.toPx()
            val ceiling = 8.dp.toPx()
            listOf(0f, 0.5f, 1f).forEach { fraction ->
                val y = ceiling + (floor - ceiling) * fraction
                drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            if (total > 0) {
                val line = Path()
                val fill = Path().apply { moveTo(0f, floor) }
                daily.forEachIndexed { index, value ->
                    val x = size.width * index / (daily.size - 1).coerceAtLeast(1)
                    val y = floor - (floor - ceiling) * (value.toDouble() / total).toFloat()
                    if (index == 0) line.moveTo(x, y) else line.lineTo(x, y)
                    fill.lineTo(x, y)
                }
                fill.lineTo(size.width, floor)
                fill.close()
                drawPath(fill, chartFill)
                drawPath(line, primary, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Dia 1", style = MaterialTheme.typography.labelSmall)
            Text("Dia 15", style = MaterialTheme.typography.labelSmall)
            Text("Dia ${month.lengthOfMonth()}", style = MaterialTheme.typography.labelSmall)
        }
        if (total == 0L) Text("O gráfico começa quando você cadastrar uma despesa.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun MonthlyFlowChart(s: Snapshot, month: YearMonth) {
    val rows = s.entries.filter { inMonth(it, month) && (it.bankAccountId.isEmpty() || it.bankCurrency=="BRL" && it.bankStatus=="POSTED" && it.bankManualEntryId.isEmpty()) }
    val values = listOf(rows.filter { it.kind == "income" }.sumOf { it.amount }, rows.filter { it.kind == "expense" }.sumOf { it.amount })
    val labels = listOf("Receitas", "Despesas")
    val scheme = MaterialTheme.colorScheme
    val colors = listOf(scheme.primary, scheme.outlineVariant)
    val max = values.maxOf { abs(it) }.coerceAtLeast(1L)
    val grid = scheme.outline
    Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
        Text("Receitas e despesas", style = MaterialTheme.typography.titleMedium)
        Text("Valores em reais", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Canvas(Modifier.fillMaxWidth().height(112.dp).semantics { contentDescription = labels.zip(values).joinToString { (label, value) -> "$label: ${money(value)}" } }) {
            val hasNegative = values.any { it < 0 }
            val baseline = if (hasNegative) size.height / 2 else size.height
            val availableHeight = if (hasNegative) size.height / 2 else size.height
            drawLine(grid, Offset(0f, baseline), Offset(size.width, baseline), 1.dp.toPx())
            values.forEachIndexed { index, value ->
                val width = size.width / 4f
                val height = (abs(value).toDouble() / max).toFloat() * (availableHeight - 8.dp.toPx())
                val x = size.width * (index + 0.5f) / values.size - width / 2f
                drawRoundRect(colors[index], Offset(x, if (value < 0) baseline else baseline - height), Size(width, height), androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            values.forEachIndexed { index, value -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(money(value), style = MaterialTheme.typography.labelLarge.withTabularDigits())
                Text(labels[index], style = MaterialTheme.typography.bodySmall)
            } }
        }
        Text("Previsto manual: ${money(Finance.projected(s.entries, month.atEndOfMonth()))}",
            style = MaterialTheme.typography.bodyMedium.withTabularDigits(), color = scheme.onSurfaceVariant)
    }
}

fun dashboardWidgetName(id: String) = when (id) {
    "evolution" -> "Evolução dos gastos"
    "accounts" -> "Seu dinheiro"
    "upcoming" -> "Próximos compromissos"
    "categories" -> "Gastos por categoria"
    else -> id
}

@Composable
fun DragHandle(
    label: String,
    icon: ImageVector = kattoIconVector("grip"),
    enabled: Boolean = true,
    onMove: (Int) -> Unit,
) {
    val density = LocalDensity.current
    val threshold = with(density) { 48.dp.toPx() }
    var movement by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier.size(Space.xxl).semantics {
            if (enabled) contentDescription = "Segure e arraste para mover $label. As setas também alteram a ordem."
        }
            .pointerInput(label, threshold, enabled) {
                if (!enabled) return@pointerInput
                detectDragGesturesAfterLongPress(onDragStart = { movement = 0f }, onDragCancel = { movement = 0f }, onDragEnd = { movement = 0f }) { change, amount ->
                    change.consume()
                    movement += amount.y
                    if (abs(movement) >= threshold) { onMove(if (movement > 0) 1 else -1); movement = 0f }
                }
            },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardEditor(order: List<String>, hidden: Set<String>, onMove: (String, Int) -> Unit, onToggle: (String) -> Unit, onClose: () -> Unit) {
    val busy = LocalFormOperation.current.busy
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    KattoDialogMotionOwner()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(Space.lg).padding(bottom = Space.huge), verticalArrangement = Arrangement.spacedBy(Space.lg)) {
        Text("Seu resumo, do seu jeito", style = MaterialTheme.typography.headlineSmall)
        Column {
            Text("Escolha o que aparece e altere a ordem. O cartão de saldo fica no topo.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.padding(top = Space.xs).semantics { liveRegion = LiveRegionMode.Polite }) {
                Text("Salvando o resumo…", style = MaterialTheme.typography.bodySmall,
                    modifier = if (busy) Modifier else Modifier.alpha(0f).clearAndSetSemantics {})
            }
        }
        order.forEachIndexed { index, id ->
            KattoPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(id !in hidden, { onToggle(id) },
                        modifier = Modifier.kattoFocusRing().semantics { contentDescription = dashboardWidgetName(id) },
                        enabled = !busy)
                    Text(dashboardWidgetName(id), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    DragHandle(dashboardWidgetName(id), enabled = !busy) { onMove(id, it) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    KattoTextButton(onClick = { onMove(id, -1) }, enabled = !busy && index > 0) { Icon(kattoIconVector("arrow-up"), null); Spacer(Modifier.width(Space.sm)); Text("Subir") }
                    KattoTextButton(onClick = { onMove(id, 1) }, enabled = !busy && index < order.lastIndex) { Icon(kattoIconVector("arrow-down"), null); Spacer(Modifier.width(Space.sm)); Text("Descer") }
                }
            }
        }
        KattoPrimaryButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Concluir") }
    }
    }
}
