package dev.katto.app

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Currency

fun bankMoney(value: Long, currency: String): String = runCatching {
    NumberFormat.getCurrencyInstance(br).apply { this.currency = Currency.getInstance(currency); minimumFractionDigits = 2; maximumFractionDigits = 2 }.format(BigDecimal.valueOf(value,2))
}.getOrElse { "$currency ${BigDecimal.valueOf(value,2).toPlainString()}" }
private fun lastBankSync(value: String): String = runCatching {
    DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm",br).format(Instant.parse(value).atZone(ZoneId.systemDefault()))
}.getOrDefault("data indisponível")
private fun bankStatus(value: String): String = when(value) {
    "UPDATED", "SUCCESS" -> "Atualizada"
    "UPDATING", "CREATED", "QUEUED", "RUNNING" -> "Buscando dados"
    "WAITING_USER_INPUT", "WAITING_USER_ACTION", "USER_INPUT_REQUIRED", "USER_ACTION_REQUIRED" -> "Autorização necessária"
    "LOGIN_ERROR", "OUTDATED", "CONSENT_EXPIRED", "ERROR" -> "Reconexão necessária"
    else -> "Conexão registrada"
}
internal fun bankFailure(error: Exception): String = when(error) {
    is OpenFinanceException -> error.message ?: "Não foi possível atualizar os dados. Tente novamente."
    is IOException -> "Sem conexão com o serviço. Verifique a internet e tente novamente."
    else -> "A atualização não foi concluída. Tente novamente; sua última cópia continua disponível."
}

@Composable
fun OpenFinanceScreen(loginStatus: FinanceLoginStatus? = null, onLoginStatusConsumed: (FinanceLoginStatus) -> Unit = {}) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val plugin = remember(context) { PluggyPlugin(context) }
    val scope = rememberCoroutineScope()
    var autoSync by remember { mutableStateOf(BankSync.enabled(context)) }
    var authorized by remember { mutableStateOf(plugin.configured) }
    var snapshot by remember { mutableStateOf(BankSnapshot()) }
    var connections by remember { mutableStateOf<List<BankConnection>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    val controlsDisabled = busy || loginStatus == FinanceLoginStatus.Verifying
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf(plugin.pending() != null) }
    var loginPending by remember { mutableStateOf(plugin.hasPendingLogin()) }
    var resume by remember { mutableIntStateOf(0) }
    var accountId by remember { mutableStateOf<String?>(null) }
    var disconnect by remember { mutableStateOf<BankConnection?>(null) }
    var revoke by remember { mutableStateOf(false) }
    var forget by remember { mutableStateOf(false) }

    fun run(action: suspend () -> Unit) {
        if(busy) return
        busy = true; error = null; notice = null
        scope.launch {
            try { action() }
            catch(cancelled: CancellationException) { throw cancelled }
            catch(problem: Exception) { error = bankFailure(problem) }
            finally {
                authorized = plugin.configured
                pending = plugin.pending() != null
                loginPending = plugin.hasPendingLogin()
                busy = false
            }
        }
    }
    suspend fun loadCache() { snapshot = withContext(Dispatchers.IO) { plugin.cached() } }
    suspend fun refreshConnection() {
        val result = plugin.connectionState()
        if(result?.state == "completed") {
            plugin.sync();loadCache();notice = "Instituição conectada. Dados bancários atualizados."
        } else if(result?.state == "cancelled") notice = "A conexão foi cancelada. Você pode tentar novamente."
        else if(result?.state == "expired") notice = "A conexão temporária expirou. Toque em Conectar instituição para recomeçar."
        connections = plugin.connections()
    }
    fun connect(id: String? = null) = run {
        val launch = plugin.createConnection(id)
        try { context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(launch.url)).addCategory(Intent.CATEGORY_BROWSABLE)) }
        catch (_: android.content.ActivityNotFoundException) { throw OpenFinanceException(0,"Instale ou habilite um navegador para abrir a autorização bancária.") }
        notice = "Conclua a autorização no navegador e volte ao Katto."
    }
    fun login() = run {
        val launch = plugin.beginLogin("Katto para Android")
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(launch.url)).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: android.content.ActivityNotFoundException) {
            plugin.cancelLogin(launch.id)
            throw OpenFinanceException(0, "Habilite um navegador para entrar com seu e-mail.")
        }
    }
    LaunchedEffect(loginStatus, busy) {
        if (busy) return@LaunchedEffect
        when (loginStatus) {
            FinanceLoginStatus.Authorized -> run {
                try {
                    loadCache()
                    connections = snapshot.connections
                    notice = "Login concluído. Você já pode conectar uma instituição."
                    connections = plugin.connections()
                } finally {
                    onLoginStatusConsumed(loginStatus)
                }
            }
            is FinanceLoginStatus.Failed -> {
                loginPending = plugin.hasPendingLogin()
                error = loginStatus.message
                onLoginStatusConsumed(loginStatus)
            }
            else -> Unit
        }
    }
    LaunchedEffect(resume) {
        try {
            loadCache()
            authorized = plugin.configured
            loginPending = plugin.hasPendingLogin()
            connections = snapshot.connections
            if(authorized && !controlsDisabled && loginStatus == null) run { refreshConnection() }
        } catch(cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { error = "Não foi possível abrir a cópia bancária. Tente atualizar a conexão." }
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if(event == Lifecycle.Event.ON_RESUME) resume++ }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); plugin.close() }
    }
    BackHandler(accountId != null) { accountId = null }
    val selected = snapshot.accounts.firstOrNull { it.id == accountId }
    LaunchedEffect(authorized,autoSync) { if(authorized && autoSync) BankSync.schedule(context) }
    val padding = PaddingValues(start=Space.lg,end=Space.lg,top=Space.md,bottom=Space.lg)
    LazyColumn(contentPadding=padding,verticalArrangement=Arrangement.spacedBy(Space.lg)) {
        item {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Space.md)) {
                Text("Atualizar extrato automaticamente",modifier=Modifier.weight(1f))
                Switch(checked=autoSync,onCheckedChange={ autoSync=it;BankSync.configure(context,it) })
            }
            Text("Atualiza ao abrir o app e tenta a cada hora em segundo plano, com internet e bateria. O Android pode adiar; a disponibilidade dos dados depende da instituição e do plano Pluggy.",style=MaterialTheme.typography.bodySmall)
            Text("Os movimentos aparecem no Extrato. Toque neles para revisar a categoria ou vincular um registro manual já existente.",style=MaterialTheme.typography.bodySmall)
        }
        item {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Space.md)) {
                Icon(Icons.Outlined.AccountBalance,null)
                Text(if(selected == null) "Conexões bancárias" else selected.name,style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f))
            }
        }
        item { if(controlsDisabled) { LinearProgressIndicator(Modifier.fillMaxWidth());Spacer(Modifier.height(Space.sm));Text(if (authorized && loginStatus != FinanceLoginStatus.Verifying) "Atualizando sua conexão…" else "Processando login…",style=MaterialTheme.typography.bodySmall,modifier=Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } }
        error?.let { value -> item { Surface(color=MaterialTheme.colorScheme.errorContainer,contentColor=MaterialTheme.colorScheme.onErrorContainer,shape=androidx.compose.foundation.shape.RoundedCornerShape(Space.md)) {
            Row(Modifier.padding(Space.md),horizontalArrangement=Arrangement.spacedBy(Space.sm)) { Icon(Icons.Outlined.Info,null);Text(value,modifier=Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }) }
        } } }
        notice?.let { value -> item { Text(value,style=MaterialTheme.typography.bodyMedium,modifier=Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } }
        if(!authorized) {
            item {
                Text(
                    if (loginPending) "Conclua a verificação no navegador para autorizar este aparelho."
                    else "Verifique seu e-mail no navegador para acessar suas conexões bancárias."
                )
            }
            item {
                Button(onClick={login()},enabled=!controlsDisabled,modifier=Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Outlined.Login,null)
                    Spacer(Modifier.width(Space.sm))
                    Text(if (loginPending) "Reiniciar login" else "Entrar com e-mail")
                }
            }
            if (loginPending) item {
                TextButton(onClick={run { plugin.cancelLogin(); notice = "Login cancelado." }},enabled=!controlsDisabled) {
                    Text("Cancelar login")
                }
            }
        } else {
            item { Button(onClick={connect()},enabled=!controlsDisabled,modifier=Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Add,null);Spacer(Modifier.width(Space.sm));Text("Conectar instituição") } }
            item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(Space.sm)) {
                OutlinedButton(onClick={run { plugin.sync();loadCache();connections=snapshot.connections;notice="Dados bancários atualizados." }},enabled=!controlsDisabled,modifier=Modifier.weight(1f)) { Icon(Icons.Outlined.Sync,null);Spacer(Modifier.width(Space.sm));Text("Atualizar") }
                if(pending) OutlinedButton(onClick={run { refreshConnection() }},enabled=!controlsDisabled,modifier=Modifier.weight(1f)) { Text("Verificar conexão") }
            } }
        }
        if(!authorized && (snapshot.syncedAt != null || snapshot.accounts.isNotEmpty())) item {
            TextButton(onClick={forget=true},enabled=!controlsDisabled) { Text("Apagar cópia bancária deste aparelho") }
        }
        snapshot.syncedAt?.let { value -> item { Text("Cópia no aparelho · ${lastBankSync(value)}",style=MaterialTheme.typography.bodySmall) } }
        if(selected != null) {
            item { TextButton(onClick={accountId=null}) { Icon(Icons.AutoMirrored.Outlined.ArrowBack,null);Spacer(Modifier.width(Space.sm));Text("Todas as contas") } }
            item { KattoPanel {
                Text(if(selected.type=="CREDIT") "Saldo do cartão informado pela instituição" else "Saldo informado pela instituição",style=MaterialTheme.typography.bodySmall)
                Text(bankMoney(selected.balanceMinor,selected.currency),style=MaterialTheme.typography.headlineMedium)
                if(selected.currency!="BRL") Text("Moeda da conta: ${selected.currency}",style=MaterialTheme.typography.bodySmall)
            } }
            item { Heading("Transações bancárias") }
            val transactions = snapshot.transactions.filter { it.accountId == selected.id }.sortedWith(compareByDescending<BankTransaction>{it.occurredOn}.thenBy{it.id})
            if(transactions.isEmpty()) item { Text("Nenhuma transação disponível nesta cópia. Atualize após a instituição concluir o processamento.") }
            items(transactions,key={it.accountId+":"+it.id}) { value ->
                Column(verticalArrangement=Arrangement.spacedBy(Space.xs)) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(Space.md)) {
                        Text(value.description,style=MaterialTheme.typography.bodyLarge,modifier=Modifier.weight(1f))
                        Text((if(value.direction=="CREDIT") "+" else "−")+bankMoney(value.amountMinor,value.currency),style=MaterialTheme.typography.bodyMedium)
                    }
                    Text("${LocalDate.parse(value.occurredOn).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))} · ${if(value.status=="PENDING") "Pendente" else "Confirmada"}",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider()
                }
            }
        } else {
            if(connections.isNotEmpty()) item { Heading("Instituições") }
            items(connections,key={it.id}) { value -> KattoPanel {
                Text(value.institutionName,style=MaterialTheme.typography.titleMedium)
                Text(bankStatus(value.status),style=MaterialTheme.typography.bodyMedium)
                if(authorized) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(Space.sm)) {
                    TextButton(onClick={connect(value.id)},enabled=!controlsDisabled) { Text("Reconectar") }
                    TextButton(onClick={disconnect=value},enabled=!controlsDisabled) { Text("Desconectar") }
                }
            } }
            item { Heading("Contas bancárias") }
            if(snapshot.accounts.isEmpty()) item { Text(if(connections.isEmpty()) "Conecte uma instituição para consultar saldos e transações bancárias." else "A instituição ainda está preparando os dados. Toque em Atualizar após concluir a conexão.") }
            items(snapshot.accounts,key={it.id}) { value -> Surface(color=MaterialTheme.colorScheme.surfaceContainerLow,shape=androidx.compose.foundation.shape.RoundedCornerShape(Space.md),modifier=Modifier.clickable{accountId=value.id}) {
                Column(Modifier.fillMaxWidth().padding(Space.md),verticalArrangement=Arrangement.spacedBy(Space.sm)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Space.sm)) {
                        Icon(if(value.type=="CREDIT") Icons.Outlined.CreditCard else Icons.Outlined.AccountBalance,null)
                        Text(value.name,style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f))
                        Icon(Icons.Outlined.ChevronRight,"Ver transações de ${value.name}")
                    }
                    Text(bankMoney(value.balanceMinor,value.currency),style=MaterialTheme.typography.titleLarge)
                    Text(if(value.type=="CREDIT") "Cartão de crédito · ${value.currency}" else "Conta bancária · ${value.currency}",style=MaterialTheme.typography.bodySmall)
                }
            } }
            item { Text("Saldos informados pela instituição já incluem seu histórico bancário. Os registros manuais do Katto permanecem na sua organização financeira.",style=MaterialTheme.typography.bodySmall) }
            if(authorized) item { TextButton(onClick={revoke=true},enabled=!controlsDisabled) { Text("Remover autorização deste aparelho") } }
        }
    }
    disconnect?.let { value -> AlertDialog(onDismissRequest={disconnect=null},title={Text("Desconectar ${value.institutionName}?")},text={Text("A conexão será removida da Pluggy e sua cópia bancária será apagada deste aparelho. Seus lançamentos manuais continuam disponíveis.")},confirmButton={TextButton(onClick={disconnect=null;run { plugin.disconnect(value.id);loadCache();connections=plugin.connections();notice="Instituição desconectada." }}){Text("Desconectar")}},dismissButton={TextButton(onClick={disconnect=null}){Text("Voltar")}}) }
    if(forget) AlertDialog(onDismissRequest={forget=false},title={Text("Apagar a cópia bancária?")},text={Text("As contas e transações bancárias salvas neste aparelho serão removidas. Seus lançamentos manuais continuam disponíveis.")},confirmButton={TextButton(onClick={forget=false;run { BankSync.configure(context,false);autoSync=false;plugin.clearLocal();loadCache();connections=emptyList();accountId=null;notice="Cópia bancária removida deste aparelho." }}){Text("Apagar cópia")}},dismissButton={TextButton(onClick={forget=false}){Text("Voltar")}})
    if(revoke) AlertDialog(onDismissRequest={revoke=false},title={Text("Remover autorização do aparelho?")},text={Text("A cópia bancária e a autorização local serão removidas. Para usar Open Finance novamente, entre com seu e-mail. As conexões bancárias continuam disponíveis na sua conta.")},confirmButton={TextButton(onClick={revoke=false;run { plugin.revokeDevice();loadCache();connections=emptyList();notice="Autorização do aparelho removida." }}){Text("Remover autorização")}},dismissButton={TextButton(onClick={revoke=false}){Text("Voltar")}})
}
