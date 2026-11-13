package dev.katto.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val contentPadding = PaddingValues(start=Space.lg,end=Space.lg,top=Space.md,bottom=Space.huge+Space.xl+Space.sm)
fun categoryName(s:Snapshot,id:String) = s.categories.firstOrNull{it.id==id}?.name ?: if(id=="card-payment") "Pagamento de fatura" else "Movimentação de patrimônio"
fun inMonth(e:Entry,m:YearMonth) = YearMonth.from(LocalDate.parse(e.date))==m
fun pending(e:Entry,s:Snapshot):Boolean = when { e.kind=="transfer"->false; e.cardId.isNotEmpty()->Finance.billDue(s.entries,e.cardId,YearMonth.from(LocalDate.parse(e.date)))>0; else->!e.paid }

@Composable fun Heading(text:String,action:String?=null,onAction:()->Unit={}) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
        Text(text,style=MaterialTheme.typography.titleLarge,modifier=Modifier.weight(1f))
        if(action!=null) TextButton(onClick=onAction){Text(action)}
    }
}
@Composable fun EmptyState(title:String,body:String,action:String?=null,onAction:()->Unit={}) {
    Column(Modifier.fillMaxWidth().padding(vertical=Space.lg),verticalArrangement=Arrangement.spacedBy(Space.sm)) {
        Text(title,style=MaterialTheme.typography.titleMedium)
        Text(body,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
        if(action!=null) OutlinedButton(onClick=onAction){Text(action)}
    }
}
@Composable fun Stat(label:String,value:Long,modifier:Modifier=Modifier) {
    Column(modifier,verticalArrangement=Arrangement.spacedBy(Space.xs)) { Text(label,style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.onSurfaceVariant);Text(money(value),style=MaterialTheme.typography.titleLarge) }
}
@Composable fun Overview(s:Snapshot,m:YearMonth,navigate:(String)->Unit,onAdd:()->Unit) {
    val balance=Finance.balance(s.entries)
    val projection=Finance.projected(s.entries,m.atEndOfMonth())
    val rows=s.entries.filter{inMonth(it,m)}
    val upcoming=rows.filter{!it.paid && it.kind!="transfer" && it.cardId.isEmpty()}.sortedBy{it.date}.take(4)
    LazyColumn(contentPadding=contentPadding,verticalArrangement=Arrangement.spacedBy(Space.lg)) {
        item {
            Column(verticalArrangement=Arrangement.spacedBy(Space.sm)) {
                Text("Visão geral",style=MaterialTheme.typography.headlineSmall)
                Text("Saldo realizado hoje",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                Text(money(balance),style=MaterialTheme.typography.displaySmall,fontWeight=FontWeight.SemiBold)
                Surface(color=MaterialTheme.colorScheme.primaryContainer,shape=RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(Space.md),verticalArrangement=Arrangement.spacedBy(Space.sm)) {
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {Text("Previsto até o fim do mês");Icon(Icons.AutoMirrored.Outlined.TrendingUp,null)}
                        Text(money(projection),style=MaterialTheme.typography.headlineMedium)
                        Text("Inclui lançamentos previstos, atrasados e faturas cadastradas até ${m.atEndOfMonth().format(DateTimeFormatter.ofPattern("dd/MM"))}.",style=MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        item {Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(Space.md)) {Stat("Receitas no mês",rows.filter{it.kind=="income"}.sumOf{it.amount},Modifier.weight(1f));Stat("Despesas no mês",rows.filter{it.kind=="expense"}.sumOf{it.amount},Modifier.weight(1f))}}
        if(s.entries.isEmpty()) item {EmptyState("Comece pelo que já conhece","Cadastre o saldo inicial como uma receita recebida e adicione as próximas contas.","Adicionar lançamento",onAdd)}
        item {Heading("Próximos compromissos","Agenda"){navigate("Agenda")}}
        if(upcoming.isEmpty()) item {Text("Nenhuma conta de caixa pendente neste mês.",color=MaterialTheme.colorScheme.onSurfaceVariant)}
        items(upcoming,key={it.id}) { EntryRow(it,s) {navigate("Extrato")} }
        if(s.cards.isNotEmpty()) item {
            val bills=s.cards.map{it to Finance.billDue(s.entries,it.id,m)}.filter{it.second>0}
            Column(verticalArrangement=Arrangement.spacedBy(Space.sm)) {
                if(bills.isNotEmpty()) {Text("Faturas a vencer",style=MaterialTheme.typography.titleMedium);bills.forEach{(card,value)->Text("${card.name} · dia ${Finance.dayInMonth(m,card.dueDay).dayOfMonth} · ${money(value)}")}}
                OutlinedButton(onClick={navigate("Cartões")},modifier=Modifier.fillMaxWidth()){Icon(Icons.Outlined.CreditCard,null);Spacer(Modifier.width(Space.sm));Text("Ver faturas dos cartões")}
            }
        }
        item {Heading("Gastos por categoria")}
        item {SpendingChart(s,m)}
    }
}

@Composable fun SpendingChart(s:Snapshot,m:YearMonth) {
    val spending=Finance.spendingByCategory(s.entries,m)
    val total=spending.values.sum()
    if(total==0L) {Text("As despesas cadastradas aparecerão aqui, com valores e categorias.",color=MaterialTheme.colorScheme.onSurfaceVariant);return}
    Column(verticalArrangement=Arrangement.spacedBy(Space.md)) {
        Text("${money(total)} em despesas previstas e realizadas",style=MaterialTheme.typography.bodyMedium)
        spending.forEach { (id,amount)->
            val name=categoryName(s,id)
            val color=hexColor(s.categories.firstOrNull{it.id==id}?.color ?: "#607D6A")
            Column(verticalArrangement=Arrangement.spacedBy(Space.sm)) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {Text(name,modifier=Modifier.weight(1f));Text("${money(amount)} · ${(amount.toDouble()/total*100).toInt()}%",fontWeight=FontWeight.Medium)}
                LinearProgressIndicator(progress={amount.toFloat()/total},modifier=Modifier.fillMaxWidth().height(Space.sm).semantics{contentDescription="$name: ${money(amount)}, ${(amount.toDouble()/total*100).toInt()} por cento"},color=color,trackColor=MaterialTheme.colorScheme.surfaceVariant)
            }
        }
        Text("Compras no cartão aparecem no mês de cada parcela. Pagar a fatura não repete o gasto.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable fun EntryRow(e:Entry,s:Snapshot,onClick:()->Unit) {
    val isIncome=e.kind=="income" || (e.kind=="transfer" && e.transferIn)
    val card=s.cards.firstOrNull{it.id==e.cardId}
    ListItem(modifier=Modifier.clickable(onClick=onClick),colors=ListItemDefaults.colors(containerColor=MaterialTheme.colorScheme.surface),headlineContent={Text(e.title)},supportingContent={
        val date=LocalDate.parse(e.date).format(DateTimeFormatter.ofPattern("dd/MM"))
        Text("$date · ${categoryName(s,e.category)}${if(e.installmentCount>0) " · ${e.installment}/${e.installmentCount}" else ""}\n${if(card!=null && e.kind=="expense") "Cartão ${card.name} · ${if(pending(e,s)) "Fatura pendente" else "Fatura paga"}" else if(e.paid) "Realizado${if(e.settledOn.isNotEmpty() && e.settledOn!=e.date) " em ${LocalDate.parse(e.settledOn).format(DateTimeFormatter.ofPattern("dd/MM"))}" else ""}" else "Pendente"}")
    },leadingContent={Icon(when{e.kind=="transfer"->Icons.Outlined.SwapHoriz;isIncome->Icons.Outlined.ArrowDownward;else->Icons.Outlined.ArrowUpward},null,tint=if(isIncome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)},trailingContent={Text((if(isIncome) "+" else "−")+money(e.amount),style=MaterialTheme.typography.labelLarge)})
}
@Composable fun Ledger(s:Snapshot,m:YearMonth,onEntry:(Entry)->Unit) {
    var search by remember {mutableStateOf("")}
    var filter by remember {mutableStateOf("Todos")}
    val rows=s.entries.filter{inMonth(it,m) && it.title.contains(search,true) && when(filter){"Receitas"->it.kind=="income";"Despesas"->it.kind=="expense";"Pendentes"->pending(it,s);else->true}}
    LazyColumn(contentPadding=contentPadding,verticalArrangement=Arrangement.spacedBy(Space.sm)) {
        item {OutlinedTextField(search,{search=it},label={Text("Buscar lançamento")},leadingIcon={Icon(Icons.Outlined.Search,null)},modifier=Modifier.fillMaxWidth(),singleLine=true)}
        item {Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(Space.sm)){listOf("Todos","Receitas","Despesas","Pendentes").forEach{choice->FilterChip(selected=filter==choice,onClick={filter=choice},label={Text(choice)})}}}
        item {Text("${rows.size} lançamentos · toque para ver ou atualizar",style=MaterialTheme.typography.bodySmall)}
        if(rows.isEmpty()) item {EmptyState("Nenhum lançamento encontrado","Use o botão + para registrar uma receita ou despesa, ou ajuste os filtros.")}
        items(rows,key={it.id}){EntryRow(it,s){onEntry(it)};HorizontalDivider(color=MaterialTheme.colorScheme.surfaceVariant)}
    }
}

@Composable fun CalendarScreen(s:Snapshot,m:YearMonth,onEntry:(Entry)->Unit) {
    var selected by remember(m){mutableIntStateOf(if(m==YearMonth.now()) LocalDate.now().dayOfMonth else 1)}
    val rows=s.entries.filter{inMonth(it,m) && LocalDate.parse(it.date).dayOfMonth==selected}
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
                            val has=valid && s.entries.any{inMonth(it,m)&&LocalDate.parse(it.date).dayOfMonth==value && pending(it,s)}
                            Surface(modifier=Modifier.weight(1f).heightIn(min=Space.xxl).then(if(valid) Modifier.clickable{selected=value} else Modifier),color=if(valid&&value==selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,shape=RoundedCornerShape(8.dp)) {
                                Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center,modifier=Modifier.padding(vertical=Space.xs).semantics{if(valid)contentDescription="Dia $value${if(has) ", com compromisso pendente" else ""}"}) {
                                    Text(if(valid) "$value" else "",style=MaterialTheme.typography.bodyMedium)
                                    Box(Modifier.size(Space.xs).background(if(has) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(2.dp)))
                                }
                            }
                        }
                    }
                }
            }
        }
        item {Heading("Dia $selected")}
        if(rows.isEmpty())item{EmptyState("Dia livre de registros","Adicione uma conta pelo botão +. Os avisos podem ser ativados em Dados e privacidade.")}
        items(rows,key={it.id}){EntryRow(it,s){onEntry(it)}}
        item {Text("Os avisos são verificados diariamente em segundo plano e dependem da permissão de notificações e das restrições de bateria do Android.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
    }
}

@Composable fun MenuRow(title:String,detail:String,icon:ImageVector,onClick:()->Unit) {ListItem(modifier=Modifier.clickable(onClick=onClick),headlineContent={Text(title)},supportingContent={Text(detail)},leadingContent={Icon(icon,null)},trailingContent={Icon(Icons.Outlined.ChevronRight,null)})}
@Composable fun Planner(s:Snapshot,navigate:(String)->Unit) {
    LazyColumn(contentPadding=contentPadding,verticalArrangement=Arrangement.spacedBy(Space.md)) {
        item{Text("Dê um destino ao seu dinheiro.",style=MaterialTheme.typography.headlineSmall)}
        item{MenuRow("Cartões","${s.cards.size} cadastrados · faturas e parcelas",Icons.Outlined.CreditCard){navigate("Cartões")}}
        item{MenuRow("Recorrências","Recebimentos e despesas fixas",Icons.Outlined.Repeat){navigate("Recorrências")}}
        item{MenuRow("Assinaturas","Renovações e custo mensal",Icons.Outlined.Subscriptions){navigate("Assinaturas")}}
        item{HorizontalDivider()}
        item{MenuRow("Cofrinhos","${money(s.goals.sumOf{it.saved})} guardados",Icons.Outlined.Savings){navigate("Cofrinhos")}}
        item{MenuRow("Investimentos","${money(s.investments.sumOf{it.current})} em posições manuais",Icons.AutoMirrored.Outlined.TrendingUp){navigate("Investimentos")}}
        item{HorizontalDivider()}
        item{MenuRow("Categorias","Editar nomes, cores e ordem",Icons.Outlined.Category){navigate("Categorias")}}
        item{MenuRow("Dados e privacidade","Backup, avisos e Open Finance",Icons.Outlined.Shield){navigate("Dados e privacidade")}}
    }
}

@Composable fun CardsScreen(s:Snapshot,m:YearMonth,onAdd:()->Unit,onPurchase:(Card)->Unit,onPay:(Card)->Unit) {
    var pay by remember{mutableStateOf<Card?>(null)}
    LazyColumn(contentPadding=contentPadding,verticalArrangement=Arrangement.spacedBy(Space.lg)) {
        item{FilledTonalButton(onClick=onAdd){Icon(Icons.Outlined.Add,null);Spacer(Modifier.width(Space.sm));Text("Adicionar cartão")}}
        if(s.cards.isEmpty())item{EmptyState("Um lugar para suas faturas","Cadastre o limite e os dias de fechamento e vencimento. Depois, registre as compras e suas parcelas.")}
        items(s.cards,key={it.id}){card->
            val due=Finance.billDue(s.entries,card.id,m)
            val outstanding=Finance.cardOutstanding(s.entries,card.id)
            Column(verticalArrangement=Arrangement.spacedBy(Space.md)) {
                Surface(color=MaterialTheme.colorScheme.primaryContainer,shape=RoundedCornerShape(16.dp)) {
                    Column(Modifier.fillMaxWidth().padding(Space.lg),verticalArrangement=Arrangement.spacedBy(Space.md)) {
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){Text(card.name,style=MaterialTheme.typography.titleLarge);Icon(Icons.Outlined.CreditCard,null)}
                        Text("Fatura pendente no mês",style=MaterialTheme.typography.bodyMedium)
                        Text(money(due),style=MaterialTheme.typography.headlineLarge)
                        Text("Vence dia ${Finance.dayInMonth(m,card.dueDay).dayOfMonth} · fecha dia ${card.closingDay}")
                    }
                }
                Text("Limite disponível: ${money((card.limit-outstanding).coerceAtLeast(0))} de ${money(card.limit)}",style=MaterialTheme.typography.bodyMedium)
                Text("Total a pagar, incluindo parcelas futuras: ${money(outstanding)}",style=MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement=Arrangement.spacedBy(Space.sm)){OutlinedButton(onClick={onPurchase(card)}){Text("Registrar compra")};Button(onClick={pay=card},enabled=due>0){Text("Pagar fatura")}}
                s.entries.filter{it.cardId==card.id&&it.kind=="expense"&&inMonth(it,m)}.forEach{e->
                    Text("${e.title} · ${e.installment}/${e.installmentCount} · ${money(e.amount)}\n${Finance.remainingInstallments(s.entries,e.purchaseId)} parcelas em faturas pendentes",style=MaterialTheme.typography.bodyMedium)
                }
                HorizontalDivider()
            }
        }
    }
    pay?.let{card->AlertDialog(onDismissRequest={pay=null},title={Text("Registrar pagamento?")},text={Text("A fatura de ${money(Finance.billDue(s.entries,card.id,m))} será registrada como paga hoje. Isso reduz o saldo de caixa sem repetir a despesa.")},confirmButton={TextButton(onClick={onPay(card);pay=null}){Text("Confirmar pagamento")}},dismissButton={TextButton(onClick={pay=null}){Text("Cancelar")}})}
}

@Composable fun RecurringScreen(s:Snapshot,subscriptions:Boolean,onAdd:()->Unit,onDelete:(Recurring)->Unit) {
    val rules=s.recurring.filter{it.subscription==subscriptions}
    var remove by remember{mutableStateOf<Recurring?>(null)}
    LazyColumn(contentPadding=contentPadding,verticalArrangement=Arrangement.spacedBy(Space.md)) {
        item{FilledTonalButton(onClick=onAdd){Text(if(subscriptions)"Adicionar assinatura" else "Adicionar recorrência")}}
        if(subscriptions)item{Stat("Custo mensal cadastrado",rules.sumOf{it.amount})}
        item{Text("As ocorrências são geradas ao abrir o mês. Novos registros começam neste mês e permanecem pendentes até você confirmar.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        if(rules.isEmpty())item{EmptyState("Nenhuma ${if(subscriptions)"assinatura" else "recorrência"} cadastrada","Registre o valor e o dia do mês. Dias 29, 30 e 31 se ajustam ao último dia em meses curtos.")}
        items(rules,key={it.id}){r->ListItem(headlineContent={Text(r.title)},supportingContent={Text("Dia ${r.day} · ${categoryName(s,r.category)}\n${if(r.kind=="income")"Receita" else "Despesa"} · ${money(r.amount)} por mês")},trailingContent={IconButton(onClick={remove=r}){Icon(Icons.Outlined.DeleteOutline,"Encerrar ${r.title}")}})}
    }
    remove?.let{r->AlertDialog(onDismissRequest={remove=null},title={Text("Encerrar ${r.title}?")},text={Text("Novas ocorrências deixarão de ser geradas. Os lançamentos já criados serão preservados e podem ser excluídos pelo Extrato. Isso não cancela um serviço contratado com a empresa.")},confirmButton={TextButton(onClick={onDelete(r);remove=null}){Text("Encerrar recorrência")}},dismissButton={TextButton(onClick={remove=null}){Text("Voltar")}})}
}

@Composable fun GoalsScreen(s:Snapshot,onAdd:()->Unit,onDeposit:(Goal)->Unit) {
    LazyColumn(contentPadding=contentPadding,verticalArrangement=Arrangement.spacedBy(Space.lg)) {
        item{FilledTonalButton(onClick=onAdd){Text("Criar cofrinho")}}
        if(s.goals.isEmpty())item{EmptyState("Uma reserva começa com um destino","Dê um nome à sua meta e defina quanto quer guardar. Cada aporte sai do saldo disponível, sem virar uma despesa.")}
        items(s.goals,key={it.id}){g->Column(verticalArrangement=Arrangement.spacedBy(Space.sm)) {
            Heading(g.name)
            Text("${money(g.saved)} de ${money(g.target)}",style=MaterialTheme.typography.titleMedium)
            LinearProgressIndicator(progress={(g.saved.toFloat()/g.target).coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
            Text("Faltam ${money((g.target-g.saved).coerceAtLeast(0))}",style=MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick={onDeposit(g)}){Text("Guardar ou resgatar")}
        }}
    }
}
@Composable fun InvestmentsScreen(s:Snapshot,onAdd:()->Unit,onEdit:(Investment)->Unit) {
    LazyColumn(contentPadding=contentPadding,verticalArrangement=Arrangement.spacedBy(Space.lg)) {
        item{FilledTonalButton(onClick=onAdd){Text("Adicionar posição")}}
        item{Stat("Patrimônio informado",s.investments.sumOf{it.current})}
        item{Text("Registro manual de posições já existentes. Informe o valor aplicado e atualize o valor atual quando quiser. Sem cotação automática ou recomendação de investimento. Ajustar uma posição não movimenta o caixa.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)}
        if(s.investments.isEmpty())item{EmptyState("Seus investimentos em um só lugar","Cadastre uma posição para acompanhar sua evolução em reais.")}
        items(s.investments,key={it.id}){i->ListItem(modifier=Modifier.clickable{onEdit(i)},headlineContent={Text(i.name)},supportingContent={Text("Aplicado: ${money(i.contributed)}\nVariação informada: ${money(i.current-i.contributed)}")},trailingContent={Text(money(i.current),fontWeight=FontWeight.Medium)})}
    }
}
@Composable fun CategoriesScreen(s:Snapshot,onAdd:()->Unit,onEdit:(Category)->Unit,onMove:(Category,Int)->Unit) {
    LazyColumn(contentPadding=contentPadding,verticalArrangement=Arrangement.spacedBy(Space.sm)) {
        item{FilledTonalButton(onClick=onAdd){Text("Nova categoria")}}
        item{Text("Renomear preserva o histórico. Use as setas para mudar a ordem das categorias.",style=MaterialTheme.typography.bodyMedium)}
        items(s.categories,key={it.id}){c->Column {
            ListItem(modifier=Modifier.clickable{onEdit(c)},headlineContent={Text(c.name)},leadingContent={Box(Modifier.size(Space.md).background(hexColor(c.color),RoundedCornerShape(4.dp)))},trailingContent={Row{IconButton(onClick={onMove(c,-1)},enabled=c!=s.categories.first()){Icon(Icons.Outlined.ArrowUpward,"Mover ${c.name} para cima")};IconButton(onClick={onMove(c,1)},enabled=c!=s.categories.last()){Icon(Icons.Outlined.ArrowDownward,"Mover ${c.name} para baixo")}}})
        }}
    }
}
@Composable fun SettingsScreen(onBackup:()->Unit,onRestore:()->Unit,notificationsEnabled:Boolean,notificationsAllowed:Boolean,onNotificationSettings:()->Unit,onDisableNotifications:()->Unit,onNotifications:()->Unit,onOpenFinance:()->Unit) {
    LazyColumn(contentPadding=contentPadding,verticalArrangement=Arrangement.spacedBy(Space.lg)) {
        item{Text("Seus dados ficam neste aparelho.",style=MaterialTheme.typography.headlineSmall)}
        item{Text("O Katto funciona sem conta e sem anúncios. O banco está na área privada do aplicativo. Desinstalar o app apaga os dados locais.")}
        item{Heading("Backup")}
        item{Text("Exporte antes de trocar de aparelho. O arquivo JSON contém seus dados financeiros sem criptografia; escolha um destino privado. O Katto não envia o arquivo automaticamente.")}
        item{Button(onClick=onBackup,modifier=Modifier.fillMaxWidth()){Icon(Icons.Outlined.FileUpload,null);Spacer(Modifier.width(Space.sm));Text("Exportar backup")}}
        item{OutlinedButton(onClick=onRestore,modifier=Modifier.fillMaxWidth()){Icon(Icons.Outlined.FileDownload,null);Spacer(Modifier.width(Space.sm));Text("Restaurar arquivo")}}
        item{HorizontalDivider()}
        item{Heading("Lembretes de vencimento")}
        item{Text("Receba avisos sobre contas vencidas ou que vencem nos próximos três dias. Os avisos não mostram valores na tela bloqueada. A verificação é diária, com horário flexível.")}
        item{if(notificationsEnabled && !notificationsAllowed) {Text("O Android está bloqueando notificações deste aplicativo.",color=MaterialTheme.colorScheme.error);TextButton(onClick=onNotificationSettings){Text("Abrir configurações do Android")}}}
        item{if(notificationsEnabled) OutlinedButton(onClick=onDisableNotifications){Text("Desativar avisos")} else OutlinedButton(onClick=onNotifications){Text("Ativar avisos no Android")}}
        item{MenuRow("Open Finance","Pluggy · conexão ainda indisponível",Icons.Outlined.AccountBalance,onOpenFinance)}
        item{Text("Katto 0.1.0 · versão inicial de desenvolvimento",style=MaterialTheme.typography.bodySmall)}
    }
}
@Composable fun OpenFinanceScreen() {
    LazyColumn(contentPadding=contentPadding,verticalArrangement=Arrangement.spacedBy(Space.lg)) {
        item{Icon(Icons.Outlined.AccountBalance,null,modifier=Modifier.size(Space.xxl))}
        item{Text("Conexões bancárias",style=MaterialTheme.typography.headlineMedium)}
        item{SuggestionChip(onClick={},label={Text("Em preparação")})}
        item{Text("O plugin Pluggy está definido para uma próxima etapa. Você já pode organizar tudo manualmente no Katto.")}
        item{Text("Para conectar uma instituição, será necessário um servidor seguro que emita sessões temporárias. O aplicativo nunca deve pedir sua chave secreta Pluggy.")}
        item{Text("A conexão deverá permitir revisar dados importados, resolver duplicatas e revogar o compartilhamento. Nenhuma conta está conectada e nenhum dado bancário foi enviado.")}
    }
}
