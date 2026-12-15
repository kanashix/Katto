package dev.katto.app

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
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
    "DISCONNECT_PENDING" -> "Desconexão pendente"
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

internal enum class BankReviewFilter(val label: String) {
    ALL("Todos"), PENDING("Pendentes"), REVIEW("Revisar");

    fun includes(entry: Entry): Boolean = when (this) {
        ALL -> true
        PENDING -> entry.bankStatus == "PENDING"
        REVIEW -> entry.bankNeedsReview
    }
}

internal fun bankReviewEntries(entries: List<Entry>, accounts: Set<String>, selectedAccount: String?): List<Entry> =
    entries.filter { it.bankAccountId in accounts && (selectedAccount == null || it.bankAccountId == selectedAccount) }

internal enum class BankFeedbackTone { INFO, SUCCESS, ATTENTION, ERROR }
internal data class BankFeedback(val title: String, val description: String, val tone: BankFeedbackTone)

@Composable
internal fun BankFeedbackPanel(feedback: BankFeedback) {
    val colors = MaterialTheme.colorScheme
    val tokens = LocalNucleoColors.current
    val (foreground, icon) = when (feedback.tone) {
        BankFeedbackTone.INFO -> colors.onSurface to "info"
        BankFeedbackTone.SUCCESS -> tokens.success to "check"
        BankFeedbackTone.ATTENTION -> tokens.warning to "info"
        BankFeedbackTone.ERROR -> colors.onErrorContainer to "close"
    }
    Surface(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = ShapeTokens.surface,
        color = if (feedback.tone == BankFeedbackTone.ERROR) colors.errorContainer else colors.surfaceContainerLow,
        contentColor = foreground,
    ) {
        Row(Modifier.padding(Space.md), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            Icon(kattoIconVector(icon), contentDescription = null)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(feedback.title, style = MaterialTheme.typography.titleSmall)
                Text(feedback.description, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun OpenFinanceScreen(
    ledger: Snapshot,
    loginStatus: FinanceLoginStatus?,
    onLoginStatusConsumed: (FinanceLoginStatus) -> Unit,
    onEntry: (Entry) -> Unit,
) {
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
    var syncPhase by remember { mutableStateOf<BankSyncPhase?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<BankFeedback?>(null) }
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
    suspend fun syncBanks(): SyncResult {
        syncPhase = BankSyncPhase.CONNECTIONS
        return try {
            plugin.sync { phase -> withContext(Dispatchers.Main) { syncPhase = phase } }
        } finally {
            syncPhase = null
        }
    }
    suspend fun refreshConnection() {
        val result = plugin.connectionState()
        if(result?.state == "completed") {
            val sync = syncBanks()
            loadCache()
            notice = sync.feedback("Instituição conectada")
        } else if(result?.state == "cancelled") notice = BankFeedback("Conexão cancelada", "Você pode tentar novamente.", BankFeedbackTone.INFO)
        else if(result?.state == "expired") notice = BankFeedback("Autorização expirada", "Toque em Conectar instituição para recomeçar.", BankFeedbackTone.ATTENTION)
        connections = plugin.connections()
    }
    fun connect(id: String? = null) = run {
        val launch = plugin.createConnection(id)
        try { context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(launch.url)).addCategory(Intent.CATEGORY_BROWSABLE)) }
        catch (_: android.content.ActivityNotFoundException) { throw OpenFinanceException(0,"Instale ou habilite um navegador para abrir a autorização bancária.") }
        notice = BankFeedback("Autorização em andamento", "Conclua a autorização no navegador e volte ao Katto.", BankFeedbackTone.ATTENTION)
    }
    fun login() = run {
        val launch = plugin.beginLogin("Katto para Android")
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(launch.url)).addCategory(Intent.CATEGORY_BROWSABLE))
        } catch (_: android.content.ActivityNotFoundException) {
            plugin.cancelLogin(launch.id)
            throw OpenFinanceException(0, "Habilite um navegador para continuar a entrada.")
        }
    }
    LaunchedEffect(loginStatus, busy) {
        if (busy) return@LaunchedEffect
        when (loginStatus) {
            FinanceLoginStatus.Authorized -> run {
                try {
                    loadCache()
                    connections = snapshot.connections
                    notice = BankFeedback("Login concluído", "Você já pode conectar uma instituição.", BankFeedbackTone.SUCCESS)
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
    var reviewFilter by rememberSaveable(selected?.id) { mutableStateOf(BankReviewFilter.ALL) }
    val scopedEntries = remember(ledger.entries, snapshot.accounts, selected?.id) {
        val ids = snapshot.accounts.mapTo(hashSetOf()) { it.id }
        bankReviewEntries(ledger.entries, ids, selected?.id)
    }
    val reviewCount = scopedEntries.count { it.bankNeedsReview }
    val reviewEntries = remember(scopedEntries, reviewFilter) { scopedEntries.filter(reviewFilter::includes) }
    val cachedSyncIssue = snapshot.partialSyncDetail()
    val feedback = when {
        error != null -> BankFeedback("Não foi possível concluir", error.orEmpty(), BankFeedbackTone.ERROR)
        controlsDisabled -> BankFeedback(
            syncPhase?.label ?: if (authorized && loginStatus != FinanceLoginStatus.Verifying) "Atualizando sua conexão…" else "Processando login…",
            if (syncPhase != null && snapshot.syncedAt != null) "Você pode consultar a última cópia enquanto aguarda."
            else "Aguarde a conclusão.", BankFeedbackTone.INFO,
        )
        notice != null -> notice
        pending -> BankFeedback("Autorização pendente", "Conclua a autorização e toque em Verificar conexão.", BankFeedbackTone.ATTENTION)
        cachedSyncIssue != null -> BankFeedback("Sincronização parcial", cachedSyncIssue, BankFeedbackTone.ATTENTION)
        reviewCount > 0 -> BankFeedback("Categoria a revisar", "Use a aba Revisar nas transações bancárias.", BankFeedbackTone.ATTENTION)
        snapshot.syncedAt != null -> BankFeedback("Sincronizado", "Cópia no aparelho · ${lastBankSync(snapshot.syncedAt.orEmpty())}", BankFeedbackTone.SUCCESS)
        else -> null
    }
    LaunchedEffect(authorized,autoSync) { if(authorized && autoSync) BankSync.schedule(context) }
    val padding = PaddingValues(start=Space.lg,end=Space.lg,top=Space.md,bottom=Space.lg)
    LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(Space.md)) {
        item {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Space.md)) {
                Text("Atualizar extrato automaticamente",modifier=Modifier.weight(1f))
                Switch(checked=autoSync,onCheckedChange={ autoSync=it;BankSync.configure(context,it) }, modifier = Modifier.kattoFocusRing())
            }
            Text("Atualiza ao abrir o app e tenta a cada hora em segundo plano, com internet e bateria. O Android pode adiar; a disponibilidade dos dados depende da instituição e do plano Pluggy.",style=MaterialTheme.typography.bodySmall)
            Text("Os movimentos aparecem no Extrato. Toque neles para revisar a categoria ou vincular um registro manual já existente.",style=MaterialTheme.typography.bodySmall)
        }
        item {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Space.md)) {
                Icon(kattoIconVector("bank"),null)
                Text(if(selected == null) "Conexões bancárias" else selected.name,style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f))
            }
        }
        if(!authorized) {
            item {
                Text(
                    if (loginPending) "Conclua a verificação no navegador para autorizar este aparelho."
                    else "Entre no navegador para acessar suas conexões bancárias."
                )
            }
            item {
                KattoPrimaryButton(onClick={login()},enabled=!controlsDisabled,modifier=Modifier.fillMaxWidth()) {
                    Icon(kattoIconVector("right"),null)
                    Spacer(Modifier.width(Space.sm))
                    Text(if (loginPending) "Reiniciar login" else "Entrar no Open Finance")
                }
            }
            if (loginPending) item {
                TextButton(onClick={run { plugin.cancelLogin(); notice = BankFeedback("Login cancelado", "Você pode entrar novamente a qualquer momento.", BankFeedbackTone.INFO) }},enabled=!controlsDisabled, modifier = Modifier.kattoFocusRing(CircleShape)) {
                    Text("Cancelar login")
                }
            }
        } else {
            item { KattoPrimaryButton(onClick={connect()},enabled=!controlsDisabled,modifier=Modifier.fillMaxWidth()) { Icon(kattoIconVector("plus"),null);Spacer(Modifier.width(Space.sm));Text("Conectar instituição") } }
            item { Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(Space.sm)) {
                OutlinedButton(onClick={run { val result = syncBanks(); loadCache(); connections = snapshot.connections; notice = result.feedback("Sincronizado") }},enabled=!controlsDisabled,modifier=Modifier.weight(1f).kattoFocusRing(CircleShape)) { Icon(kattoIconVector("repeat"),null);Spacer(Modifier.width(Space.sm));Text("Atualizar") }
                if(pending) OutlinedButton(onClick={run { refreshConnection() }},enabled=!controlsDisabled,modifier=Modifier.weight(1f).kattoFocusRing(CircleShape)) { Text("Verificar conexão") }
            } }
        }
        if(!authorized && (snapshot.syncedAt != null || snapshot.accounts.isNotEmpty())) item {
            TextButton(onClick={forget=true},enabled=!controlsDisabled, modifier = Modifier.kattoFocusRing(CircleShape)) { Text("Apagar cópia bancária deste aparelho") }
        }
        feedback?.let { value ->
            item(key = "bank-feedback") {
                Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    if (controlsDisabled) KattoBusyLine(Modifier.fillMaxWidth())
                    BankFeedbackPanel(value)
                    if (snapshot.syncedAt != null && value.title != "Sincronizado") {
                        Text("Cópia no aparelho · ${lastBankSync(snapshot.syncedAt.orEmpty())}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if(selected != null) {
            item { TextButton(onClick={accountId=null}, modifier = Modifier.kattoFocusRing(CircleShape)) { Icon(kattoIconVector("back"),null);Spacer(Modifier.width(Space.sm));Text("Todas as contas") } }
            item { KattoPanel {
                Text(if(selected.type=="CREDIT") "Saldo do cartão informado pela instituição" else "Saldo informado pela instituição",style=MaterialTheme.typography.bodySmall)
                Text(bankMoney(selected.balanceMinor,selected.currency),style=MaterialTheme.typography.headlineMedium)
                if(selected.currency!="BRL") Text("Moeda da conta: ${selected.currency}",style=MaterialTheme.typography.bodySmall)
            } }
        } else {
            if(connections.isNotEmpty()) item { Heading("Instituições") }
            items(connections,key={it.id}) { value -> KattoPanel {
                Text(value.institutionName,style=MaterialTheme.typography.titleMedium)
                Text(bankStatus(value.status),style=MaterialTheme.typography.bodyMedium)
                if(authorized) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(Space.sm)) {
                    if(value.status!="DISCONNECT_PENDING") TextButton(onClick={connect(value.id)},enabled=!controlsDisabled, modifier = Modifier.kattoFocusRing(CircleShape)) { Text("Reconectar") }
                    TextButton(onClick={disconnect=value},enabled=!controlsDisabled, modifier = Modifier.kattoFocusRing(CircleShape)) { Text(if(value.status=="DISCONNECT_PENDING") "Tentar desconectar novamente" else "Desconectar") }
                }
            } }
            item { Heading("Contas bancárias") }
            if(snapshot.accounts.isEmpty()) item { Text(if(connections.isEmpty()) "Conecte uma instituição para consultar saldos e transações bancárias." else "A instituição ainda está preparando os dados. Toque em Atualizar após concluir a conexão.") }
            items(snapshot.accounts,key={it.id}) { value -> Surface(color=MaterialTheme.colorScheme.surfaceContainerLow,shape=ShapeTokens.surface,modifier=Modifier.kattoFocusRing().clickable{accountId=value.id}) {
                Column(Modifier.fillMaxWidth().padding(Space.md),verticalArrangement=Arrangement.spacedBy(Space.sm)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(Space.sm)) {
                        Icon(if(value.type=="CREDIT") kattoIconVector("card") else kattoIconVector("bank"),null)
                        Text(value.name,style=MaterialTheme.typography.titleMedium,modifier=Modifier.weight(1f))
                        Icon(kattoIconVector("right"),"Ver transações de ${value.name}")
                    }
                    Text(bankMoney(value.balanceMinor,value.currency),style=MaterialTheme.typography.titleLarge)
                    Text(if(value.type=="CREDIT") "Cartão de crédito · ${value.currency}" else "Conta bancária · ${value.currency}",style=MaterialTheme.typography.bodySmall)
                }
            } }
        }
        if (snapshot.accounts.isNotEmpty()) {
            item(key = "bank-review-tabs") {
                Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                    Heading("Transações bancárias")
                    KattoTabs(
                        BankReviewFilter.entries.map { it.label }, reviewFilter.ordinal,
                        { reviewFilter = BankReviewFilter.entries[it] }, KattoTabStyle.SEGMENT,
                    )
                    val count = reviewEntries.size
                    Text(if (count == 1) "1 lançamento" else "$count lançamentos", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (reviewEntries.isEmpty()) item(key = "bank-review-empty") {
                Text(when (reviewFilter) {
                    BankReviewFilter.ALL -> "Nenhuma transação disponível nesta cópia."
                    BankReviewFilter.PENDING -> "Nenhuma transação pendente no banco."
                    BankReviewFilter.REVIEW -> "Nenhuma categoria para revisar."
                })
            }
            items(reviewEntries, key = { it.id }) { entry ->
                Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = ShapeTokens.surface) {
                    EntryRow(entry, ledger, isPending = entry.bankStatus == "PENDING") { onEntry(entry) }
                }
            }
        }
        if (selected == null) {
            item { Text("Saldos informados pela instituição já incluem seu histórico bancário. Os registros manuais do Katto permanecem na sua organização financeira.",style=MaterialTheme.typography.bodySmall) }
            if (authorized) item { TextButton(onClick={revoke=true},enabled=!controlsDisabled, modifier = Modifier.kattoFocusRing(CircleShape)) { Text("Remover autorização deste aparelho") } }
        }
    }
    disconnect?.let { value -> AlertDialog(onDismissRequest={disconnect=null},title={KattoDialogMotionOwner();Text("Desconectar ${value.institutionName}?")},text={Text("A conexão será removida da Pluggy e sua cópia bancária será apagada deste aparelho. Seus lançamentos manuais continuam disponíveis.")},confirmButton={TextButton(onClick={disconnect=null;run { plugin.disconnect(value.id);loadCache();connections=plugin.connections();notice = BankFeedback("Instituição desconectada", "A cópia desta instituição foi removida do aparelho.", BankFeedbackTone.INFO) }}, modifier = Modifier.kattoFocusRing(CircleShape)){Text("Desconectar")}},dismissButton={TextButton(onClick={disconnect=null}, modifier = Modifier.kattoFocusRing(CircleShape)){Text("Voltar")}}) }
    if(forget) AlertDialog(onDismissRequest={forget=false},title={KattoDialogMotionOwner();Text("Apagar a cópia bancária?")},text={Text("As contas e transações bancárias salvas neste aparelho serão removidas. Seus lançamentos manuais continuam disponíveis.")},confirmButton={TextButton(onClick={forget=false;run { BankSync.configure(context,false);autoSync=false;plugin.clearLocal();loadCache();connections=emptyList();accountId=null;notice = BankFeedback("Cópia bancária removida", "Os lançamentos manuais continuam disponíveis.", BankFeedbackTone.INFO) }}, modifier = Modifier.kattoFocusRing(CircleShape)){Text("Apagar cópia")}},dismissButton={TextButton(onClick={forget=false}, modifier = Modifier.kattoFocusRing(CircleShape)){Text("Voltar")}})
    if(revoke) AlertDialog(onDismissRequest={revoke=false},title={KattoDialogMotionOwner();Text("Remover autorização do aparelho?")},text={Text("A cópia bancária e a autorização local serão removidas. Para usar Open Finance novamente, entre no Katto. As conexões bancárias continuam disponíveis na sua conta.")},confirmButton={TextButton(onClick={revoke=false;run { plugin.revokeDevice();loadCache();connections=emptyList();notice = BankFeedback("Autorização removida", "Entre novamente para usar Open Finance neste aparelho.", BankFeedbackTone.INFO) }}, modifier = Modifier.kattoFocusRing(CircleShape)){Text("Remover autorização")}},dismissButton={TextButton(onClick={revoke=false}, modifier = Modifier.kattoFocusRing(CircleShape)){Text("Voltar")}})
}

private fun partialSyncDetail(institutions: List<String>): String? {
    if (institutions.isEmpty()) return null
    val names = institutions.joinToString()
    return "Sem dados novos de $names. Os dados que já estavam no aparelho continuam disponíveis."
}

internal fun BankSnapshot.partialSyncDetail(): String? =
    partialSyncDetail(connections.filter { it.id in failedConnectionIds }.map { it.institutionName })

private fun SyncResult.feedback(successTitle: String): BankFeedback {
    val detail = partialSyncDetail(failedConnections.map { it.institutionName })
    return if (detail == null) {
        BankFeedback(successTitle, "$imported movimentos na cópia do aparelho.", BankFeedbackTone.SUCCESS)
    } else {
        BankFeedback("Sincronização parcial", detail, BankFeedbackTone.ATTENTION)
    }
}
