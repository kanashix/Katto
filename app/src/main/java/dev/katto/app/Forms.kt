package dev.katto.app

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import java.math.BigDecimal
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class FormOperation(val busy:Boolean=false,val error:String?=null)
val LocalFormOperation=staticCompositionLocalOf { FormOperation() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun FormSheet(title:String,onClose:()->Unit,onSave:()->Unit,content:@Composable ColumnScope.()->Unit) {
    var error by remember{mutableStateOf<String?>(null)}
    val operation=LocalFormOperation.current
    val busyNow=rememberUpdatedState(operation.busy)
    val canChangeSheet=remember { { next:SheetValue -> !busyNow.value || next != SheetValue.Hidden } }
    ModalBottomSheet(onDismissRequest={if(!operation.busy)onClose()},sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true,confirmValueChange=canChangeSheet)) {
        Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState()).padding(horizontal=Space.lg).padding(bottom=Space.lg),verticalArrangement=Arrangement.spacedBy(Space.md)) {
            Text(title,style=MaterialTheme.typography.headlineSmall)
            content()
            (error ?: operation.error)?.let{Text(it,color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodyMedium)}
            if(operation.busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            Button(enabled=!operation.busy,onClick={error=null;try{onSave()}catch(e:Exception){error=e.message ?: "Confira os campos e tente novamente."}},modifier=Modifier.fillMaxWidth()){Text("Salvar")}
            TextButton(enabled=!operation.busy,onClick=onClose,modifier=Modifier.fillMaxWidth()){Text("Cancelar")}
        }
    }
}
@Composable fun Field(label:String,value:String,onChange:(String)->Unit,numeric:Boolean=false,helper:String?=null) {
    OutlinedTextField(value=value,onValueChange=onChange,label={Text(label)},modifier=Modifier.fillMaxWidth(),singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=if(numeric)KeyboardType.Decimal else KeyboardType.Text),supportingText=if(helper!=null){{Text(helper)}}else null)
}
@Composable fun Choices(items:List<Pair<String,String>>,selected:String,onSelect:(String)->Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(Space.sm)){items.forEach{(id,label)->FilterChip(selected=selected==id,onClick={onSelect(id)},label={Text(label)})}}
}
fun validTitle(title:String):String=title.trim().also{require(it.isNotBlank()&&it.length<=160){"Informe um nome de até 160 caracteres."}}
fun validDay(day:String)=day.toIntOrNull()?.also{require(it in 1..31){"O dia deve estar entre 1 e 31."}} ?: error("Informe um dia entre 1 e 31.")
fun decimalValue(amount:Long)=BigDecimal.valueOf(amount,2).toPlainString().replace('.',',')
fun nonnegativeAmount(text:String):Long=if(text.trim() in listOf("0","0,00","0.00"))0 else amountOf(text)

@Composable fun EntryForm(s:Snapshot,fixedCard:Card?,onClose:()->Unit,initial:Entry?=null,onSave:(String,Long,String,String,String,Boolean,Card?,Int)->Unit) {
    var title by remember{mutableStateOf(initial?.title ?: "")}
    var amount by remember{mutableStateOf(initial?.let{decimalValue(it.amount)} ?: "")}
    var kind by remember{mutableStateOf(initial?.kind ?: "expense")}
    var date by remember{mutableStateOf(initial?.date ?: LocalDate.now().toString())}
    var category by remember{mutableStateOf(initial?.category ?: s.categories.firstOrNull()?.id.orEmpty())}
    var paid by remember{mutableStateOf(initial?.paid ?: false)}
    var count by remember{mutableStateOf("1")}
    FormSheet(if(fixedCard!=null) "Compra no ${fixedCard.name}" else if(initial!=null) "Editar lançamento" else "Novo lançamento",onClose,{
        val parsed=LocalDate.parse(date).toString()
        require(category.isNotBlank()){"Selecione uma categoria."}
        val installments=if(fixedCard!=null) count.toIntOrNull()?.also{require(it in 1..360){"Use de 1 a 360 parcelas."}} ?: error("Informe a quantidade de parcelas.") else 1
        val value=amountOf(amount)
        require(value>=installments){"Cada parcela deve ter ao menos um centavo."}
        onSave(validTitle(title),value,if(fixedCard!=null)"expense" else kind,parsed,category,paid,fixedCard,installments)
    }) {
        if(fixedCard==null) Choices(listOf("expense" to "Despesa","income" to "Receita"),kind,{kind=it})
        Field("Descrição",title,{title=it})
        Field(if(fixedCard==null)"Valor em reais" else "Valor total da compra em reais",amount,{amount=it},true,"Exemplo: 1234,56")
        Field(if(fixedCard!=null)"Data da compra (AAAA-MM-DD)" else "Data prevista (AAAA-MM-DD)",date,{date=it},helper="Exemplo: 2026-11-13")
        Text("Categoria",style=MaterialTheme.typography.labelLarge)
        Choices(s.categories.map{it.id to it.name},category,{category=it})
        if(fixedCard!=null) {
            Field("Quantidade de parcelas",count,{count=it},true)
            Text("O primeiro vencimento será calculado pelo fechamento do cartão. O total será distribuído sem perder centavos.",style=MaterialTheme.typography.bodySmall)
        } else Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {Checkbox(paid,{paid=it});Text(if(kind=="income")"Já recebi este valor" else "Já paguei este valor")}
    }
}
@Composable
fun CardForm(onClose: () -> Unit, onSave: (String, Long, Int, Int, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var limit by remember { mutableStateOf("") }
    var close by remember { mutableStateOf("") }
    var due by remember { mutableStateOf("") }
    var color by remember { mutableStateOf(cardColorChoices.first().first) }
    FormSheet("Seu novo cartão", onClose, { onSave(validTitle(name), amountOf(limit), validDay(close), validDay(due), color) }) {
        CardVisual(name, color, null, "Um lugar para acompanhar faturas e parcelas")
        Text("Escolha um modelo", style = MaterialTheme.typography.titleSmall)
        cardColorChoices.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                row.forEach { (hex, label) ->
                    val background = hexColor(hex)
                    Surface(
                        modifier = Modifier.weight(1f).clickable { color = hex },
                        color = background, contentColor = paletteForeground(background),
                        shape = ShapeTokens.surface,
                        border = androidx.compose.foundation.BorderStroke(if (color == hex) 3.dp else 1.dp, MaterialTheme.colorScheme.onSurface),
                    ) {
                        Column(Modifier.padding(Space.md).semantics { contentDescription = "$label${if (color == hex) ", selecionado" else ""}" }, verticalArrangement = Arrangement.spacedBy(Space.lg)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Icon(kattoIconVector("card"), null)
                                if (color == hex) Icon(kattoIconVector("check"), null)
                            }
                            Text(label, style = MaterialTheme.typography.titleSmall)
                        }
                    }
                }
            }
        }
        Field("Nome do cartão", name, { name = it })
        Field("Limite em reais", limit, { limit = it }, true)
        Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            Column(Modifier.weight(1f)) { Field("Fechamento", close, { close = it }, true, "Dia do mês") }
            Column(Modifier.weight(1f)) { Field("Vencimento", due, { due = it }, true, "Dia do mês") }
        }
        Text("Não informe número, código de segurança ou senha. Compras no dia do fechamento entram na fatura atual.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ColorChoices(choices: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        choices.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                row.forEach { (hex, label) ->
                    Surface(
                        modifier = Modifier.size(Space.xxl).clickable { onSelect(hex) },
                        color = hexColor(hex), shape = CircleShape,
                        border = androidx.compose.foundation.BorderStroke(if (hex == selected) 3.dp else 1.dp, paletteForeground(hexColor(hex))),
                    ) {
                        Box(Modifier.semantics { contentDescription = "$label${if (hex == selected) ", selecionada" else ""}" }, contentAlignment = Alignment.Center) {
                            if (hex == selected) Icon(kattoIconVector("check"), null, tint = paletteForeground(hexColor(hex)))
                        }
                    }
                }
            }
        }
    }
}

@Composable fun RecurringForm(s:Snapshot,subscription:Boolean,onClose:()->Unit,onSave:(String,Long,String,String,Int)->Unit) {
    var title by remember{mutableStateOf("")};var amount by remember{mutableStateOf("")};var day by remember{mutableStateOf("")};var kind by remember{mutableStateOf("expense")};var category by remember{mutableStateOf((if(subscription)s.categories.firstOrNull{it.id=="subscriptions"} else null)?.id ?: s.categories.firstOrNull()?.id.orEmpty())}
    FormSheet(if(subscription)"Adicionar assinatura" else "Adicionar recorrência",onClose,{onSave(validTitle(title),amountOf(amount),kind,category,validDay(day))}) {
        if(!subscription)Choices(listOf("expense" to "Despesa fixa","income" to "Recebimento fixo"),kind,{kind=it})
        if(subscription)SubscriptionSuggestionPicker { service -> title=service.name;s.categories.firstOrNull{it.id=="subscriptions"}?.let{category=it.id} }
        Field("Descrição",title,{title=it});Field("Valor mensal em reais",amount,{amount=it},true);Field("Dia do mês",day,{day=it},true)
        Choices(s.categories.map{it.id to it.name},category,{category=it})
        Text("Recorrência mensal. Para valores variáveis, encerre a regra anterior e crie uma nova. O histórico permanece preservado.",style=MaterialTheme.typography.bodySmall)
    }
}
@Composable fun GoalForm(initial:Goal?=null,planned:Boolean=false,onClose:()->Unit,onDelete:(()->Unit)?=null,onSave:(String,Long,String)->Unit) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var target by remember(initial?.id) { mutableStateOf(initial?.let { decimalValue(it.target) } ?: "") }
    var date by remember(initial?.id) { mutableStateOf(initial?.targetDate ?: "") }
    var wantsDate by remember(initial?.id,planned) { mutableStateOf(planned || !initial?.targetDate.isNullOrEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val operation=LocalFormOperation.current
    val keyboard=LocalSoftwareKeyboardController.current
    val parsedAmount=runCatching { amountOf(target) }.getOrNull()
    val parsedDate=runCatching { LocalDate.parse(date.trim()) }.getOrNull()
    val preview=if(wantsDate && parsedAmount!=null && parsedDate!=null) {
        runCatching { GoalFundingPlan.calculate(Goal(name=name.ifBlank { "Meta" },target=parsedAmount,saved=initial?.saved ?: 0L,targetDate=parsedDate.toString())) }.getOrNull()
    } else null
    FormSheet(if(initial!=null) "Editar objetivo" else if(planned) "Criar meta" else "Criar reserva",onClose,{
        val value=amountOf(target)
        val deadline=if(wantsDate) {
            val parsed=runCatching { GoalFundingPlan.parseDeadline(date.trim()) }.getOrNull() ?: throw IllegalArgumentException("Selecione uma data para o objetivo.")
            require(!parsed.isBefore(LocalDate.now()) || parsed.toString()==initial?.targetDate) { "Escolha um prazo de hoje em diante." }
            parsed.toString()
        } else ""
        onSave(validTitle(name),value,deadline)
    }) {
        Field("Nome do objetivo",name,{name=it})
        Field("Objetivo em reais",target,{target=it},true,"Exemplo: 1234,56")
        Choices(listOf("no" to "Sem prazo","yes" to "Com prazo"),if(wantsDate) "yes" else "no",{wantsDate=it=="yes"})
        if(wantsDate) {
            Text("Data do objetivo",style=MaterialTheme.typography.labelLarge)
            OutlinedButton(onClick={keyboard?.hide();showDatePicker=true},enabled=!operation.busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {
                Icon(kattoIconVector("calendar"),contentDescription=null)
                Spacer(Modifier.width(Space.sm))
                Text(parsedDate?.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) ?: "Selecionar data")
            }
            if(preview!=null) {
                val example=Goal(name=name.ifBlank { "Meta" },target=parsedAmount!!,saved=initial?.saved ?: 0L,targetDate=parsedDate.toString())
                Text(goalPlanDescription(example),style=MaterialTheme.typography.bodyMedium)
                if(preview.status==GoalPlanStatus.ACTIVE) Text("Inclui este mês. Sem rendimentos.",style=MaterialTheme.typography.bodySmall)
            }
        }
        if(initial!=null) Text("Valor já guardado: ${money(initial.saved)}. Editar o plano não movimenta seu caixa.",style=MaterialTheme.typography.bodySmall)
        else Text("Criar o objetivo não movimenta seu caixa. Aportes são feitos separadamente.",style=MaterialTheme.typography.bodySmall)
        if(initial!=null && onDelete!=null) TextButton(onClick={keyboard?.hide();confirmDelete=true},enabled=!operation.busy,modifier=Modifier.fillMaxWidth().heightIn(min=48.dp)) {
            Text(if(initial.targetDate.isBlank()) "Excluir cofrinho" else "Excluir meta",color=MaterialTheme.colorScheme.error)
        }
    }
    if(showDatePicker) GoalDatePicker(date,initial?.targetDate,onDismiss={showDatePicker=false},onConfirm={date=it;showDatePicker=false})
    if(confirmDelete && onDelete!=null) AlertDialog(
        onDismissRequest={if(!operation.busy)confirmDelete=false},
        title={Text(if(initial?.targetDate.isNullOrBlank()) "Excluir cofrinho?" else "Excluir meta?")},
        text={Column { Text("O saldo guardado retorna ao caixa e o histórico permanece."); operation.error?.let { Text(it,color=MaterialTheme.colorScheme.error) } }},
        confirmButton={TextButton(enabled=!operation.busy,onClick=onDelete,modifier=Modifier.heightIn(min=48.dp)){Text("Excluir")}},
        dismissButton={TextButton(enabled=!operation.busy,onClick={confirmDelete=false},modifier=Modifier.heightIn(min=48.dp)){Text("Cancelar")}},
    )
}
@Composable fun DepositForm(goal:Goal,onClose:()->Unit,onSave:(Long)->Unit) {
    var amount by remember{mutableStateOf("")};var mode by remember{mutableStateOf("deposit")}
    FormSheet(goal.name,onClose,{
        val value=amountOf(amount)
        require(mode!="withdraw"||value<=goal.saved){"O resgate não pode ultrapassar o valor guardado."}
        onSave(if(mode=="deposit")value else -value)
    }) {
        Text("${money(goal.saved)} guardados")
        Choices(listOf("deposit" to "Guardar","withdraw" to "Resgatar"),mode,{mode=it})
        Field("Valor em reais",amount,{amount=it},true)
        Text("Guardar transfere dinheiro do caixa para o cofrinho. Resgatar devolve ao caixa. Nenhuma das ações conta como receita ou despesa.",style=MaterialTheme.typography.bodySmall)
    }
}
@Composable fun InvestmentForm(initial:Investment?,onClose:()->Unit,onSave:(String,Long,Long)->Unit) {
    var name by remember{mutableStateOf(initial?.name ?: "")};var invested by remember{mutableStateOf(initial?.let{decimalValue(it.contributed)} ?: "")};var current by remember{mutableStateOf(initial?.let{decimalValue(it.current)} ?: "")}
    FormSheet(if(initial==null)"Adicionar posição" else "Atualizar posição",onClose,{onSave(validTitle(name),nonnegativeAmount(invested),nonnegativeAmount(current))}) {
        Field("Nome do investimento",name,{name=it});Field("Valor aplicado em reais",invested,{invested=it},true);Field("Valor atual em reais",current,{current=it},true)
        Text("Cadastro de patrimônio existente. Os valores não alteram o saldo de caixa e não representam cotação em tempo real.",style=MaterialTheme.typography.bodySmall)
    }
}
@Composable
fun CategoryForm(initial: Category?, onClose: () -> Unit, onSave: (String, String, String, String) -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var color by remember { mutableStateOf(paletteHex(initial?.color ?: KattoPalette.tealHex)) }
    var icon by remember { mutableStateOf(initial?.icon ?: "category") }
    var group by remember { mutableStateOf(initial?.group ?: "everyday") }
    val colors = cardColorChoices
    FormSheet(if (initial == null) "Nova categoria" else "Editar categoria", onClose, { onSave(validTitle(name), color, icon, group) }) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            CategoryBadge(Category(name = name.ifBlank { "Categoria" }, color = color, icon = icon, group = group), Modifier)
        }
        Field("Nome", name, { name = it })
        Text("Grupo", style = MaterialTheme.typography.titleSmall)
        Choices(categoryGroupChoices, group) { group = it }
        Text("Ícone", style = MaterialTheme.typography.titleSmall)
        categoryIconChoices.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                row.forEach { (id, label) ->
                    Surface(
                        color = if (icon == id) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        shape = ShapeTokens.control,
                        modifier = Modifier.weight(1f).heightIn(min = Space.huge).clickable { icon = id },
                    ) {
                        Column(Modifier.padding(Space.sm).semantics { contentDescription = "$label${if (icon == id) ", selecionado" else ""}" }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                            Icon(categoryIcon(id), null)
                            Text(label, style = MaterialTheme.typography.labelSmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Text("Cor", style = MaterialTheme.typography.titleSmall)
        ColorChoices(colors, color) { color = it }
        Text("Renomear e trocar o visual preserva os lançamentos e seus valores.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable fun EntryDetail(e:Entry,s:Snapshot,onClose:()->Unit,onPaid:()->Unit,onDelete:()->Unit,onUpdate:(Entry)->Unit) {
    var deleting by remember{mutableStateOf(false)}
    var editing by remember{mutableStateOf(false)}
    val operation=LocalFormOperation.current
    val isAsset=e.assetId.isNotEmpty()
    val isCard=e.cardId.isNotEmpty()
    val status = if (isCard && e.kind == "expense") {
        if (pending(e, s)) "Fatura pendente" else "Fatura paga"
    } else if (e.paid) "Realizado" else "Previsto"
    if(editing) {EntryForm(s,null,onClose,initial=e) {title,amount,kind,date,category,paid,_,_->onUpdate(e.copy(title=title,amount=amount,kind=kind,date=date,category=category,paid=paid))};return}
    AlertDialog(onDismissRequest={if(!operation.busy)onClose()},title={Text(if(deleting)"Excluir lançamento?" else e.title)},text={Column(verticalArrangement=Arrangement.spacedBy(Space.md)) {
        Text("${money(e.amount)} · ${categoryName(s,e.category)}\n${e.date} · $status")
        operation.error?.let { Text(it,color=MaterialTheme.colorScheme.error) }
        if(operation.busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(isAsset)Text("Esta transferência faz parte do histórico patrimonial. O registro preserva a consistência do patrimônio.")
        else if(deleting)Text("${if(e.installmentCount>1)"Apenas esta parcela será excluída." else "Este registro será excluído."} A ação não pode ser desfeita.")
        else {
            if(!isCard) {OutlinedButton(enabled=!operation.busy,onClick=onPaid){Text(if(e.paid)"Marcar como pendente" else if(e.kind=="income")"Confirmar recebimento" else "Confirmar pagamento")};TextButton(enabled=!operation.busy,onClick={editing=true}){Text("Editar lançamento")}}
            if(isCard && e.kind=="expense")Text("Gerencie o pagamento pela fatura na tela Cartões.")
            TextButton(enabled=!operation.busy,onClick={deleting=true}){Text("Excluir registro",color=MaterialTheme.colorScheme.error)}
        }
    }},confirmButton={TextButton(enabled=!operation.busy,onClick={if(deleting)onDelete() else onClose()}){Text(if(deleting)"Excluir" else "Fechar")}},dismissButton={if(deleting)TextButton(enabled=!operation.busy,onClick={deleting=false}){Text("Cancelar")}})
}
