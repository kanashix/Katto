package dev.katto.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import java.time.LocalDate

data class FormOperation(val busy:Boolean=false,val error:String?=null)
val LocalFormOperation=staticCompositionLocalOf { FormOperation() }

internal class FieldIssue(val field: String, message: String) : IllegalArgumentException(message)
internal class FormIssues {
    var current by mutableStateOf<FieldIssue?>(null)
    fun message(field: String): String? = current?.takeIf { it.field == field }?.message
    fun clear(field: String) { if (current?.field == field) current = null }
}
internal val LocalFormIssues = compositionLocalOf<FormIssues?> { null }

internal fun <T> atField(field: String, validate: () -> T): T = try {
    validate()
} catch (invalid: IllegalArgumentException) {
    throw FieldIssue(field, invalid.message ?: "Confira este campo.")
} catch (invalid: IllegalStateException) {
    throw FieldIssue(field, invalid.message ?: "Confira este campo.")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.fieldIssue(message: String?): Modifier {
    val bring = remember { BringIntoViewRequester() }
    LaunchedEffect(message) { if (message != null) bring.bringIntoView() }
    return this.bringIntoViewRequester(bring).semantics { if (message != null) error(message) }
}

@Composable
internal fun FieldIssueText(message: String, style: TextStyle = LocalTextStyle.current) {
    Text(message, color = MaterialTheme.colorScheme.error, style = style, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormSheet(
    title: String,
    onClose: () -> Unit,
    onSave: () -> Unit,
    cardCreation: Boolean = false,
    cardSaved: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    var error by remember { mutableStateOf<String?>(null) }
    val issues = remember { FormIssues() }
    val operation = LocalFormOperation.current
    val busyNow = rememberUpdatedState(operation.busy)
    val canChangeSheet = remember { { next: SheetValue -> !busyNow.value || next != SheetValue.Hidden } }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = canChangeSheet)
    val save = {
        error = null
        try {
            onSave()
            issues.current = null
        } catch (issue: FieldIssue) {
            issues.current = issue
        } catch (e: Exception) {
            issues.current = null
            error = e.message ?: "Confira os campos e tente novamente."
        }
    }
    val fields: @Composable ColumnScope.() -> Unit = {
        CompositionLocalProvider(LocalFormIssues provides issues) { content() }
        (error ?: operation.error)?.let {
            FieldIssueText(it, style = MaterialTheme.typography.bodyMedium)
        }
        if (operation.busy) KattoBusyLine(Modifier.fillMaxWidth())
    }

    if (cardCreation) {
        CardCreationPanel(operation.busy, cardSaved, onClose) { close, closing, dragHandle ->
            Column(
                Modifier.fillMaxWidth()
                    .padding(horizontal = Space.lg).padding(top = Space.sm, bottom = Space.md),
                verticalArrangement = Arrangement.spacedBy(Space.sm),
            ) {
                Row(Modifier.fillMaxWidth().then(dragHandle), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                    IconButton(onClick = close, enabled = !operation.busy && !closing, modifier = Modifier.kattoFocusRing(CircleShape)) {
                        Icon(kattoIconVector("close"), "Fechar cadastro do cartão")
                    }
                }
                Column(
                    Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Space.md),
                    content = fields,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    OutlinedButton(onClick = close, enabled = !operation.busy && !closing, modifier = Modifier.weight(1f).kattoFocusRing(CircleShape)) { Text("Cancelar") }
                    KattoPrimaryButton(onClick = save, enabled = !operation.busy && !closing, modifier = Modifier.weight(1f)) { Text("Salvar") }
                }
            }
        }
    } else {
        ModalBottomSheet(
            onDismissRequest = { if (!operation.busy) onClose() },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                // The modal already subtracts the IME. Cap tall forms against that viewport.
                Column(
                    Modifier.fillMaxWidth().heightIn(max = maxHeight * 0.8f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Space.lg).padding(bottom = Space.lg),
                    verticalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    Text(title, style = MaterialTheme.typography.headlineSmall)
                    fields()
                    KattoPrimaryButton(enabled = !operation.busy, modifier = Modifier.fillMaxWidth(), onClick = save) { Text("Salvar") }
                    TextButton(enabled = !operation.busy, onClick = onClose, modifier = Modifier.fillMaxWidth().kattoFocusRing(CircleShape)) { Text("Cancelar") }
                }
            }
        }
    }
}
@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, numeric: Boolean = false, helper: String? = null) {
    val issues = LocalFormIssues.current
    val message = issues?.message(label)
    OutlinedTextField(
        value = value,
        onValueChange = { issues?.clear(label); onChange(it) },
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth().fieldIssue(message),
        isError = message != null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text),
        supportingText = when {
            message != null -> {{ FieldIssueText(message) }}
            helper != null -> {{ Text(helper) }}
            else -> null
        },
    )
}
@Composable
internal fun FormChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = {
            Box(Modifier.size(Space.md), contentAlignment = Alignment.Center) {
                if (selected) KattoIcon("check", Modifier.fillMaxSize(), colors.onPrimary)
            }
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = colors.primary,
            selectedLabelColor = colors.onPrimary,
        ),
        modifier = Modifier.heightIn(min = Space.xxl).kattoPressScale(interactionSource).kattoFocusRing(),
        interactionSource = interactionSource,
    )
}

@Composable fun Choices(items:List<Pair<String,String>>,selected:String,onSelect:(String)->Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        items.forEach { (id, label) -> FormChoice(label, selected == id) { onSelect(id) } }
    }
}
fun validTitle(title:String):String=title.trim().also{require(it.isNotBlank()&&it.length<=160){"Informe um nome de até 160 caracteres."}}
fun validDay(day:String)=day.toIntOrNull()?.also{require(it in 1..31){"O dia deve estar entre 1 e 31."}} ?: error("Informe um dia entre 1 e 31.")

@Composable fun EntryForm(s:Snapshot,fixedCard:Card?,onClose:()->Unit,initial:Entry?=null,onSave:(String,Long,String,String,String,Boolean,Card?,Int)->Unit) {
    var title by remember{mutableStateOf(initial?.title ?: "")}
    var amount by remember{mutableStateOf(initial?.let{it.amount.toString()} ?: "")}
    var kind by remember{mutableStateOf(initial?.kind ?: "expense")}
    var date by remember(initial?.id) { mutableStateOf(initial?.let { LocalDate.parse(it.date) } ?: LocalDate.now()) }
    var category by remember{mutableStateOf(initial?.category ?: s.categories.firstOrNull()?.id.orEmpty())}
    var paid by remember{mutableStateOf(initial?.paid ?: false)}
    var count by remember{mutableStateOf("1")}
    val amountLabel = if (fixedCard == null) "Valor em reais" else "Valor total da compra em reais"
    FormSheet(if(fixedCard!=null) "Compra no ${fixedCard.name}" else if(initial!=null) "Editar lançamento" else "Novo lançamento",onClose,{
        val description = atField("Descrição") { validTitle(title) }
        val value = atField(amountLabel) { readMoneyInput(amount) }
        atField("Categoria") { require(category.isNotBlank()) { "Selecione uma categoria." } }
        val installments = if (fixedCard == null) 1 else atField("Quantidade de parcelas") {
            val number = count.toIntOrNull()?.takeIf { it in 1..360 } ?: error("Use de 1 a 360 parcelas.")
            require(value >= number) { "Cada parcela deve ter ao menos um centavo." }
            number
        }
        onSave(description,value,if(fixedCard!=null)"expense" else kind,date.toString(),category,paid,fixedCard,installments)
    }) {
        if(fixedCard==null) Choices(listOf("expense" to "Despesa","income" to "Receita"),kind,{kind=it})
        Field("Descrição",title,{title=it})
        val formIssues = LocalFormIssues.current
        MoneyField(amountLabel,amount) { formIssues?.clear("Quantidade de parcelas"); amount=it }
        CalendarDateField(if (fixedCard == null) CalendarContext.ENTRY else CalendarContext.PURCHASE, date) { date=it }
        val categoryError = formIssues?.message("Categoria")
        Text("Categoria", modifier = Modifier.fieldIssue(categoryError), style = MaterialTheme.typography.labelLarge)
        Choices(s.categories.map{it.id to it.name},category,{formIssues?.clear("Categoria");category=it})
        categoryError?.let { FieldIssueText(it) }
        if(fixedCard!=null) {
            Field("Quantidade de parcelas",count,{count=it},true)
            val firstDue = Finance.invoiceDueDate(date, fixedCard)
            Text("Primeiro vencimento em ${firstDue.displayDate()}. Compras a partir do fechamento entram na próxima fatura.", style = MaterialTheme.typography.bodySmall)
        } else Row(verticalAlignment=Alignment.CenterVertically) {Checkbox(paid,{paid=it}, modifier = Modifier.kattoFocusRing());Text(if(kind=="income")"Já recebi este valor" else "Já paguei este valor")}
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardForm(initial: Card?, onClose: () -> Unit, saved: Boolean = false, onSave: (Card) -> Unit) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var closing by remember { mutableStateOf("") }
    var due by remember { mutableStateOf("") }
    val initialTone = AppearanceTone.fromStored(initial?.color)
    var tone by remember { mutableStateOf(initialTone) }
    var texture by remember { mutableStateOf(initial?.texture ?: CardTexture.PLAIN) }
    FormSheet(if (initial == null) "Seu novo cartão" else "Personalizar capa", onClose, {
        val nickname = atField("Apelido do cartão") { validTitle(name) }
        val color = if (initial != null && tone == initialTone) initial.color else tone.key
        onSave(initial?.copy(name = nickname, color = color, texture = texture) ?: Card(
            name = nickname,
            limit = 0,
            closingDay = atField("Fechamento") { validDay(closing) },
            dueDay = atField("Vencimento") { validDay(due) },
            color = color,
            texture = texture,
        ))
    }, cardCreation = initial == null, cardSaved = saved) {
        CardVisual(name, tone, texture)
        Field("Apelido do cartão", name, { name = it })
        Text("Cor da capa", style = MaterialTheme.typography.titleSmall)
        ColorChoices(tone) { tone = it }
        Text("Textura da capa", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            CardTexture.entries.forEach { choice ->
                FormChoice(choice.label, texture == choice) { texture = choice }
            }
        }
        if (initial == null) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                Column(Modifier.weight(1f)) { Field("Fechamento", closing, { closing = it }, true, "Dia do mês") }
                Column(Modifier.weight(1f)) { Field("Vencimento", due, { due = it }, true, "Dia do mês") }
            }
        }
        Text("Use um apelido sem número do cartão, código de segurança ou senha.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ColorChoices(selected: AppearanceTone, onSelect: (AppearanceTone) -> Unit) {
    val tokens = LocalNucleoColors.current
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        AppearanceTone.entries.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                row.forEach { tone ->
                    val (background, foreground) = appearanceSwatch(tone, tokens)
                    Surface(
                        modifier = Modifier.size(Space.xxl).kattoFocusRing().clickable { onSelect(tone) },
                        color = background, shape = CircleShape,
                        border = androidx.compose.foundation.BorderStroke(if (tone == selected) 3.dp else 1.dp, foreground),
                    ) {
                        Box(Modifier.semantics { contentDescription = "${tone.label}${if (tone == selected) ", selecionada" else ""}" }, contentAlignment = Alignment.Center) {
                            if (tone == selected) Icon(kattoIconVector("check"), null, tint = foreground)
                        }
                    }
                }
            }
        }
    }
}

@Composable fun RecurringForm(s:Snapshot,subscription:Boolean,onClose:()->Unit,onSave:(String,Long,String,String,Int,RecurringTag?,LocalDate?,SubscriptionPayment?)->Unit) {
    var title by remember{mutableStateOf("")};var amount by remember{mutableStateOf("")};var day by remember{mutableStateOf("")};var kind by remember{mutableStateOf("expense")};var category by remember{mutableStateOf((if(subscription)s.categories.firstOrNull{it.id=="subscriptions"} else null)?.id ?: s.categories.firstOrNull()?.id.orEmpty())}
    var tag by remember { mutableStateOf<RecurringTag?>(null) }
    var selectingTag by remember { mutableStateOf(false) }
    var annual by remember { mutableStateOf(false) }
    var payment by remember { mutableStateOf<SubscriptionPayment?>(null) }
    var firstDue by remember { mutableStateOf<LocalDate?>(null) }
    val suggestedTag = RecurringTag.detect(kind,title)
    val amountLabel = if (annual) "Valor anual em reais" else "Valor mensal em reais"
    FormSheet(if(subscription)"Adicionar assinatura" else "Adicionar recorrência",onClose,{
        val first = if (annual) atField(CalendarContext.ANNUAL_SUBSCRIPTION.label) {
            requireNotNull(firstDue) { "Selecione o primeiro vencimento." }
        } else null
        onSave(atField("Descrição") { validTitle(title) }, atField(amountLabel) { readMoneyInput(amount) },
            kind, category, first?.dayOfMonth ?: atField("Dia do mês") { validDay(day) }, tag ?: suggestedTag, first,
            if (subscription) atField(subscriptionPaymentLabel) { requireSubscriptionPayment(payment) } else null)
    }) {
        if(!subscription)Choices(listOf("expense" to "Despesa fixa","income" to "Recebimento fixo"),kind,{kind=it;tag=null})
        if(subscription) {
            SubscriptionSuggestionPicker { service -> title=service.name;s.categories.firstOrNull{it.id=="subscriptions"}?.let{category=it.id} }
            Choices(listOf("monthly" to "Mensal", "annual" to "Anual"), if (annual) "annual" else "monthly") { annual = it == "annual" }
            SubscriptionPaymentField(payment) { payment = it }
        }
        Field("Descrição",title,{title=it})
        MoneyField(amountLabel,amount) { amount=it }
        if (annual) CalendarDateField(CalendarContext.ANNUAL_SUBSCRIPTION, firstDue) { firstDue = it }
        else Field("Dia do mês",day,{day=it},true)
        Choices(s.categories.map{it.id to it.name},category,{category=it})
        Box {
            OutlinedButton(onClick={selectingTag=true}, modifier = Modifier.kattoFocusRing(CircleShape)) {
                Text((tag ?: suggestedTag)?.label?.let { "Etiqueta · $it" } ?: "Escolher etiqueta")
            }
            DropdownMenu(expanded=selectingTag,onDismissRequest={selectingTag=false}) {
                DropdownMenuItem(text={Text("Identificar pelo nome")},onClick={tag=null;selectingTag=false}, modifier = Modifier.kattoFocusRing())
                RecurringTag.entries.filter { it.accepts(kind) }.forEach { option ->
                    DropdownMenuItem(text={Text(option.label)},onClick={tag=option;selectingTag=false}, modifier = Modifier.kattoFocusRing())
                }
            }
        }
        Text("Para mudar o valor, encerre a regra anterior e crie uma nova. Os lançamentos já registrados ficam no Extrato.",style=MaterialTheme.typography.bodySmall)
    }
}
private const val subscriptionPaymentLabel = "Forma de pagamento"

private fun requireSubscriptionPayment(payment: SubscriptionPayment?): SubscriptionPayment =
    requireNotNull(payment) { "Escolha Cartão ou Pix." }

@Composable
private fun SubscriptionPaymentField(payment: SubscriptionPayment?, onChange: (SubscriptionPayment) -> Unit) {
    val issues = LocalFormIssues.current
    val error = issues?.message(subscriptionPaymentLabel)
    Text(subscriptionPaymentLabel, modifier = Modifier.fieldIssue(error), style = MaterialTheme.typography.labelLarge)
    Choices(SubscriptionPayment.entries.map { it.name to it.label }, payment?.name.orEmpty()) { key ->
        issues?.clear(subscriptionPaymentLabel)
        onChange(SubscriptionPayment.valueOf(key))
    }
    error?.let { FieldIssueText(it) }
}

@Composable
internal fun SubscriptionPaymentForm(rule: Recurring, onClose: () -> Unit, onSave: (SubscriptionPayment) -> Unit) {
    var payment by remember(rule.id) { mutableStateOf(rule.payment) }
    FormSheet("Editar assinatura", onClose, {
        onSave(atField(subscriptionPaymentLabel) { requireSubscriptionPayment(payment) })
    }) {
        Text(rule.title, style = MaterialTheme.typography.titleSmall)
        SubscriptionPaymentField(payment) { payment = it }
    }
}

@Composable fun GoalForm(initial:Goal?=null,planned:Boolean=false,onClose:()->Unit,onDelete:(()->Unit)?=null,onSave:(String,Long,String)->Unit) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var target by remember(initial?.id) { mutableStateOf(initial?.let { it.target.toString() } ?: "") }
    val previousDate=remember(initial?.targetDate) { runCatching { LocalDate.parse(initial?.targetDate) }.getOrNull() }
    var date by remember(initial?.id) { mutableStateOf(previousDate) }
    var wantsDate by remember(initial?.id,planned) { mutableStateOf(planned || !initial?.targetDate.isNullOrEmpty()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val operation=LocalFormOperation.current
    val keyboard=LocalSoftwareKeyboardController.current
    val parsedAmount=runCatching { readMoneyInput(target) }.getOrNull()
    val parsedDate=date
    val preview=if(wantsDate && parsedAmount!=null && parsedDate!=null) {
        runCatching { GoalFundingPlan.calculate(Goal(name=name.ifBlank { "Meta" },target=parsedAmount,saved=initial?.saved ?: 0L,targetDate=parsedDate.toString())) }.getOrNull()
    } else null
    FormSheet(if(initial!=null) "Editar objetivo" else if(planned) "Criar meta" else "Criar reserva",onClose,{
        val title = atField("Nome do objetivo") { validTitle(name) }
        val value = atField("Objetivo em reais") { readMoneyInput(target) }
        val deadline = if (wantsDate) atField(CalendarContext.GOAL.label) {
            val parsed = requireNotNull(date) { "Selecione uma data para o objetivo." }
            require(goalDateAllowed(parsed, LocalDate.now(), previousDate)) { "Escolha um prazo de hoje em diante." }
            parsed.toString()
        } else ""
        onSave(title,value,deadline)
    }) {
        Field("Nome do objetivo",name,{name=it})
        MoneyField("Objetivo em reais",target) { target=it }
        val issues = LocalFormIssues.current
        Choices(listOf("no" to "Sem prazo","yes" to "Com prazo"),if(wantsDate) "yes" else "no",{
            wantsDate = it == "yes"
            if (!wantsDate) issues?.clear(CalendarContext.GOAL.label)
        })
        if(wantsDate) {
            CalendarDateField(CalendarContext.GOAL, date, previous=previousDate) { date=it }
            if(preview!=null) {
                val example=Goal(name=name.ifBlank { "Meta" },target=parsedAmount!!,saved=initial?.saved ?: 0L,targetDate=parsedDate.toString())
                Text(goalPlanDescription(example),style=MaterialTheme.typography.bodyMedium)
                if(preview.status==GoalPlanStatus.ACTIVE) Text("Inclui este mês. Sem rendimentos.",style=MaterialTheme.typography.bodySmall)
            }
        }
        if(initial!=null) Text("Valor já guardado: ${money(initial.saved)}. Editar o plano não movimenta seu caixa.",style=MaterialTheme.typography.bodySmall)
        else Text("Criar o objetivo não movimenta seu caixa. Aportes são feitos separadamente.",style=MaterialTheme.typography.bodySmall)
        if(initial!=null && onDelete!=null) TextButton(onClick={keyboard?.hide();confirmDelete=true},enabled=!operation.busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp).kattoFocusRing(CircleShape)) {
            Text(if(initial.targetDate.isBlank()) "Excluir cofrinho" else "Excluir meta",color=MaterialTheme.colorScheme.error)
        }
    }
    if(confirmDelete && onDelete!=null) AlertDialog(
        onDismissRequest={if(!operation.busy)confirmDelete=false},
        title={Text(if(initial?.targetDate.isNullOrBlank()) "Excluir cofrinho?" else "Excluir meta?")},
        text={Column { Text("O saldo guardado retorna ao caixa e o histórico permanece."); operation.error?.let { Text(it,color=MaterialTheme.colorScheme.error) } }},
        confirmButton={TextButton(enabled=!operation.busy,onClick=onDelete,modifier=Modifier.heightIn(min=48.dp).kattoFocusRing(CircleShape)){Text("Excluir")}},
        dismissButton={TextButton(enabled=!operation.busy,onClick={confirmDelete=false},modifier=Modifier.heightIn(min=48.dp).kattoFocusRing(CircleShape)){Text("Cancelar")}},
    )
}
@Composable fun DepositForm(goal:Goal,onClose:()->Unit,onSave:(Long)->Unit) {
    var amount by remember{mutableStateOf("")};var mode by remember{mutableStateOf("deposit")}
    FormSheet(goal.name,onClose,{
        val value = atField("Valor em reais") {
            readMoneyInput(amount).also { require(mode != "withdraw" || it <= goal.saved) { "O resgate não pode ultrapassar o valor guardado." } }
        }
        onSave(if(mode=="deposit")value else -value)
    }) {
        Text("${money(goal.saved)} guardados")
        val issues = LocalFormIssues.current
        Choices(listOf("deposit" to "Guardar","withdraw" to "Resgatar"),mode,{
            issues?.clear("Valor em reais")
            mode=it
        })
        MoneyField("Valor em reais",amount) { amount=it }
        Text("Guardar transfere dinheiro do caixa para o cofrinho. Resgatar devolve ao caixa. Nenhuma das ações conta como receita ou despesa.",style=MaterialTheme.typography.bodySmall)
    }
}
@Composable
fun InvestmentForm(
    initial: Investment?,
    hasMovements: Boolean,
    onClose: () -> Unit,
    onArchiveChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
    onSave: (String, Long, Long) -> Unit,
) {
    var confirmDelete by remember(initial?.id) { mutableStateOf(false) }
    val operation = LocalFormOperation.current
    val keyboard = LocalSoftwareKeyboardController.current
    var name by remember{mutableStateOf(initial?.name ?: "")};var invested by remember{mutableStateOf(initial?.let{it.contributed.toString()} ?: "")};var current by remember{mutableStateOf(initial?.let{it.current.toString()} ?: "")}
    FormSheet(if(initial==null)"Adicionar posição" else "Atualizar posição",onClose,{onSave(atField("Nome do investimento") { validTitle(name) }, atField("Valor aplicado em reais") { readMoneyInput(invested, allowZero = true) }, atField("Valor atual em reais") { readMoneyInput(current, allowZero = true) })}) {
        Field("Nome do investimento",name,{name=it});MoneyField("Valor aplicado em reais",invested) { invested=it };MoneyField("Valor atual em reais",current) { current=it }
        Text("Cadastro de patrimônio existente. Os valores não alteram o saldo de caixa e não representam cotação em tempo real.",style=MaterialTheme.typography.bodySmall)
        if (initial != null) {
            if (initial.archived || hasMovements) {
                if (!initial.archived) {
                    Text(stringResource(R.string.investment_archive_help), style = MaterialTheme.typography.bodySmall)
                }
                TextButton(
                    onClick = { keyboard?.hide(); onArchiveChange(!initial.archived) },
                    enabled = !operation.busy,
                    modifier = Modifier.fillMaxWidth().kattoFocusRing(CircleShape),
                ) {
                    Text(stringResource(if (initial.archived) R.string.investment_reactivate else R.string.investment_archive))
                }
            } else {
                TextButton(
                    onClick = { keyboard?.hide(); confirmDelete = true },
                    enabled = !operation.busy,
                    modifier = Modifier.fillMaxWidth().kattoFocusRing(CircleShape),
                ) {
                    Text(stringResource(R.string.investment_delete), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { if (!operation.busy) confirmDelete = false },
        title = { Text(stringResource(R.string.investment_delete_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                Text(stringResource(R.string.investment_delete_description))
                operation.error?.let { FieldIssueText(it) }
                if (operation.busy) KattoBusyLine(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = !operation.busy, onClick = onDelete, modifier = Modifier.kattoFocusRing(CircleShape)) {
                Text(stringResource(R.string.investment_confirm_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(enabled = !operation.busy, onClick = { confirmDelete = false }, modifier = Modifier.kattoFocusRing(CircleShape)) {
                Text(stringResource(R.string.investment_cancel_delete))
            }
        },
    )
}
@Composable
fun CategoryForm(initial: Category?, onClose: () -> Unit, onSave: (String, String, String, String) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    val initialTone = AppearanceTone.fromStored(initial?.color)
    var tone by remember { mutableStateOf(initialTone) }
    var icon by remember { mutableStateOf(initial?.icon ?: "category") }
    var group by remember { mutableStateOf(initial?.group ?: "everyday") }
    val scheme = MaterialTheme.colorScheme
    val categoryId = initial?.id.orEmpty()
    FormSheet(if (initial == null) "Nova categoria" else "Editar categoria", onClose, {
        val color = if (initial != null && tone == initialTone) initial.color else tone.key
        onSave(atField("Nome") { validTitle(name) }, color, icon, group)
    }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            val (background, ink) = appearanceSwatch(tone, LocalNucleoColors.current)
            Surface(Modifier.size(Space.xxl), shape = CircleShape, color = background, contentColor = ink) {
                Box(contentAlignment = Alignment.Center) { Icon(keylineIconVector(keylineCategorySymbol(icon, categoryId)), null) }
            }
        }
        Field("Nome", name, { name = it })
        Text("Grupo", style = MaterialTheme.typography.titleSmall)
        Choices(categoryGroupChoices, group) { group = it }
        Text("Ícone", style = MaterialTheme.typography.titleSmall)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
            categoryIconChoices.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                    row.forEach { (id, label) ->
                        val selected = icon == id
                        Surface(
                            color = if (selected) scheme.primary else scheme.surfaceContainer,
                            contentColor = if (selected) scheme.onPrimary else scheme.onSurface,
                            shape = ShapeTokens.control,
                            modifier = Modifier.weight(1f).heightIn(min = Space.huge)
                                .kattoFocusRing().selectable(selected, role = Role.RadioButton, onClick = { icon = id }),
                        ) {
                            Column(Modifier.padding(Space.sm), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                                Icon(keylineIconVector(keylineCategorySymbol(id, categoryId)), null)
                                Text(
                                    if (id == "shopping-cart" && categoryId == "food") "Alimentação" else label,
                                    style = MaterialTheme.typography.labelSmall,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                )
                            }
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Text("Cor", style = MaterialTheme.typography.titleSmall)
        ColorChoices(tone) { tone = it }
        Text("Renomear e trocar o visual preserva os lançamentos e seus valores.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable fun EntryDetail(e:Entry,s:Snapshot,onClose:()->Unit,onPaid:()->Unit,onDelete:()->Unit,onUpdate:(Entry)->Unit) {
    var deleting by remember{mutableStateOf(false)}
    var editing by remember{mutableStateOf(false)}
    val operation=LocalFormOperation.current
    val isAsset=e.assetId.isNotEmpty()
    val isCard=e.cardId.isNotEmpty()
    val installment = isCard && e.kind == "expense"
    val hasPayment = installment && Finance.hasInvoicePayment(s.entries, e)
    if (editing && installment) {
        CardInstallmentForm(e, s, onClose, onUpdate)
        return
    }
    val status = if (isCard && e.kind == "expense") {
        if (pending(e, s)) "Fatura pendente" else "Fatura paga"
    } else if (e.paid) "Realizado" else "Previsto"
    if(editing) {EntryForm(s,null,onClose,initial=e) {title,amount,kind,date,category,paid,_,_->onUpdate(e.copy(title=title,amount=amount,kind=kind,date=date,category=category,paid=paid))};return}
    AlertDialog(onDismissRequest={if(!operation.busy)onClose()},title={Text(if (deleting && installment) "Excluir parcela?" else if (deleting) "Excluir lançamento?" else e.title)},text={Column(verticalArrangement=Arrangement.spacedBy(Space.md)) {
        val dateLabel = if (isCard && e.kind == "expense") "Vencimento em " else ""
        Text("${money(e.amount)} · ${categoryName(s,e.category)}\n$dateLabel${LocalDate.parse(e.date).displayDate()} · $status")
        if (e.purchaseDate.isNotEmpty()) Text("Compra em ${LocalDate.parse(e.purchaseDate).displayDate()}")
        operation.error?.let { Text(it,color=MaterialTheme.colorScheme.error) }
        if(operation.busy)KattoBusyLine(Modifier.fillMaxWidth())
        if(isAsset)Text("Esta transferência faz parte do histórico patrimonial. O registro preserva a consistência do patrimônio.")
        else if(deleting)Text(if (installment) "Só esta parcela será excluída. As outras parcelas e seus vencimentos serão preservados." else "Este registro será excluído. A ação não pode ser desfeita.")
        else {
            if(!isCard) {OutlinedButton(enabled=!operation.busy,onClick=onPaid, modifier = Modifier.kattoFocusRing(CircleShape)){Text(if(e.paid)"Marcar como pendente" else if(e.kind=="income")"Confirmar recebimento" else "Confirmar pagamento")};TextButton(enabled=!operation.busy,onClick={editing=true}, modifier = Modifier.kattoFocusRing(CircleShape)){Text("Editar lançamento")}}
            if (hasPayment) {
                Text("Esta fatura já tem pagamento registrado.")
            } else {
                if (installment) TextButton(enabled = !operation.busy, onClick = { editing = true }, modifier = Modifier.kattoFocusRing(CircleShape)) { Text("Editar parcela") }
                TextButton(enabled = !operation.busy, onClick = { deleting = true }, modifier = Modifier.kattoFocusRing(CircleShape)) {
                    Text(if (installment) "Excluir parcela" else "Excluir registro", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }},confirmButton={TextButton(enabled=!operation.busy,onClick={if(deleting)onDelete() else onClose()}, modifier = Modifier.kattoFocusRing(CircleShape)){Text(if(deleting)"Excluir" else "Fechar")}},dismissButton={if(deleting)TextButton(enabled=!operation.busy,onClick={deleting=false}, modifier = Modifier.kattoFocusRing(CircleShape)){Text("Cancelar")}})
}


@Composable
private fun CardInstallmentForm(entry: Entry, snapshot: Snapshot, onClose: () -> Unit, onUpdate: (Entry) -> Unit) {
    var title by remember(entry.id) { mutableStateOf(entry.title) }
    var amount by remember(entry.id) { mutableStateOf(entry.amount.toString()) }
    var category by remember(entry.id) { mutableStateOf(entry.category) }
    val amountLabel = "Valor da parcela em reais"
    FormSheet("Editar parcela", onClose, {
        onUpdate(entry.copy(
            title = atField("Descrição") { validTitle(title) },
            amount = atField(amountLabel) { readMoneyInput(amount) },
            category = category,
        ))
    }) {
        Text("Vence em ${LocalDate.parse(entry.date).displayDate()}")
        Field("Descrição", title, { title = it })
        MoneyField(amountLabel, amount) { amount = it }
        Text("Categoria", style = MaterialTheme.typography.labelLarge)
        Choices(snapshot.categories.filter { it.group != "income" }.map { it.id to it.name }, category) { category = it }
    }
}
