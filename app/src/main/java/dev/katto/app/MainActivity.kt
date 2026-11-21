package dev.katto.app

import android.Manifest
import android.app.Application
import android.os.Build
import android.os.Bundle
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

sealed interface FinanceLoginStatus {
    data object Verifying : FinanceLoginStatus
    data object Authorized : FinanceLoginStatus
    data class Failed(val message: String) : FinanceLoginStatus
}

class FinanceReturnState(application: Application) : AndroidViewModel(application) {
    var count by mutableIntStateOf(0)
        private set
    var loginStatus by mutableStateOf<FinanceLoginStatus?>(null)
        private set

    fun receive(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        if (uri.scheme != "katto" || uri.encodedAuthority != "open-finance") return
        intent.data = null
        when (uri.encodedPath) {
            "/login" -> NativeLogin.callback(uri.toString())?.let(::exchange)
            "/complete" -> count++
        }
    }

    private fun exchange(callback: LoginCallback) {
        if (loginStatus == FinanceLoginStatus.Verifying) return
        loginStatus = FinanceLoginStatus.Verifying
        count++
        viewModelScope.launch {
            val plugin = PluggyPlugin(getApplication<Application>())
            try {
                loginStatus = if (plugin.finishLogin(callback)) FinanceLoginStatus.Authorized
                else FinanceLoginStatus.Failed("O retorno não corresponde à tentativa atual. Entre novamente com seu e-mail.")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                loginStatus = FinanceLoginStatus.Failed(bankFailure(error))
            } finally {
                plugin.close()
            }
        }
    }

    fun consume(status: FinanceLoginStatus) {
        if (loginStatus === status) loginStatus = null
    }
}

class MainActivity : ComponentActivity() {
    private val financeReturn by viewModels<FinanceReturnState>()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        financeReturn.receive(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        financeReturn.receive(intent)
        setContent { KattoTheme { KattoApp(financeReturn.count, financeReturn.loginStatus, financeReturn::consume) } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun KattoApp(financeReturn: Int = 0, loginStatus: FinanceLoginStatus? = null, onLoginStatusConsumed: (FinanceLoginStatus) -> Unit = {}) {
    val context = LocalContext.current
    val store = remember { FinanceStore(context) }
    val bankStore = remember { OpenFinanceStore(context) }
    val bankPlugin = remember { PluggyPlugin(context) }
    val bankRevision by OpenFinanceStore.changes.collectAsState()
    var bankSnapshot by remember { mutableStateOf(BankSnapshot()) }
    var bankOverrides by remember { mutableStateOf<Map<BankTransactionKey,String>>(emptyMap()) }
    var bankLinks by remember { mutableStateOf<Map<BankTransactionKey,String>>(emptyMap()) }
    var bankSyncing by remember { mutableStateOf(false) }
    var bankNotice by remember { mutableStateOf<String?>(null) }
    var bankResume by remember { mutableIntStateOf(0) }
    var loadedBankRevision by remember { mutableLongStateOf(-1L) }
    var ledgerRevision by remember { mutableLongStateOf(-1L) }
    var ledgerSnapshot by remember { mutableStateOf<Snapshot?>(null) }
    LaunchedEffect(bankRevision) {
        try {
            val loaded = withContext(Dispatchers.IO) { bankStore.pruneInvalidLinks(store.read());bankStore.ledgerState() }
            bankSnapshot=loaded.first;bankOverrides=loaded.second;bankLinks=loaded.third;loadedBankRevision=bankRevision
        } catch(cancelled: CancellationException) { throw cancelled }
        catch(_: Exception) { bankNotice="Não foi possível abrir o extrato bancário. Tente atualizar novamente." }
    }
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf<Snapshot?>(null) }
    LaunchedEffect(snapshot,bankSnapshot,bankOverrides,bankLinks,loadedBankRevision) {
        snapshot?.let { manual ->
            val revision=loadedBankRevision
            ledgerSnapshot=withContext(Dispatchers.IO) { BankLedgerIntegration.combine(manual,bankSnapshot,bankOverrides,bankLinks) }
            ledgerRevision=revision
        }
    }
    var page by rememberSaveable { mutableStateOf("Resumo") }
    var handledFinanceReturn by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(financeReturn) {
        if (financeReturn > 0 && financeReturn != handledFinanceReturn) page = "Open Finance"
        handledFinanceReturn = financeReturn
    }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var dialog by remember { mutableStateOf("") }
    var selectedEntry by remember { mutableStateOf<Entry?>(null) }
    var selectedCard by remember { mutableStateOf<Card?>(null) }
    var selectedGoal by remember { mutableStateOf<Goal?>(null) }
    var selectedInvestment by remember { mutableStateOf<Investment?>(null) }
    var categoryEdit by remember { mutableStateOf<Category?>(null) }
    var restoring by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    fun message(text: String) { scope.launch { snackbar.showSnackbar(text) } }
    fun refreshBanks() {
        if(bankSyncing) return
        if(!bankPlugin.configured) { page="Open Finance";return }
        bankSyncing=true;bankNotice=null
        scope.launch {
            try { val result=bankPlugin.sync(); bankNotice="Extrato bancário atualizado · ${result.imported} movimentos." }
            catch(cancelled: CancellationException) { throw cancelled }
            catch(e: Exception) { bankNotice=bankFailure(e) }
            finally { bankSyncing=false }
        }
    }
    LaunchedEffect(bankResume,loginStatus) {
        if(bankPlugin.configured && BankSync.enabled(context)) {
            BankSync.schedule(context)
            val synced=withContext(Dispatchers.IO) { bankPlugin.cached().syncedAt }
            val stale=synced==null || runCatching { java.time.Instant.parse(synced).isBefore(java.time.Instant.now().minusSeconds(300)) }.getOrDefault(true)
            if(stale) refreshBanks()
        }
    }
    DisposableEffect(Unit) { onDispose { bankPlugin.close();bankStore.close() } }
    fun mutate(action: () -> Unit) {
        scope.launch {
            busy = true
            try { snapshot = withContext(Dispatchers.IO) { action(); store.read().also { bankStore.pruneInvalidLinks(it) } } }
            catch(e: Exception) { snackbar.showSnackbar(e.message ?: "Não foi possível salvar. Tente novamente.") }
            finally { busy=false }
        }
    }
    LaunchedEffect(month) {
        try { snapshot = withContext(Dispatchers.IO) { store.generateMonth(month); store.read() } }
        catch(e: Exception) { snackbar.showSnackbar(e.message ?: "Não foi possível abrir seus dados.") }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if(uri != null) scope.launch {
            try { withContext(Dispatchers.IO) { val content=store.exportBackup(); context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) } ?: error("Não foi possível abrir o arquivo.") }; snackbar.showSnackbar("Backup salvo. Guarde o arquivo em um local privado.") }
            catch(e:Exception) { snackbar.showSnackbar(e.message ?: "Falha ao salvar backup.") }
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri != null) scope.launch {
            try { restoring = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while(true) { val count=input.read(buffer); if(count<0)break; total+=count; require(total<=FinanceStore.MAX_BACKUP_BYTES){"Backup maior que 10 MB."}; output.write(buffer,0,count) }
                val bytes = output.toByteArray()
                require(bytes.size <= FinanceStore.MAX_BACKUP_BYTES) { "Backup maior que 10 MB. Selecione outro arquivo." }
                bytes.toString(Charsets.UTF_8)
            } ?: error("Não foi possível abrir o arquivo.") } }
            catch(e: Exception) { snackbar.showSnackbar(e.message ?: "Falha ao ler backup.") }
        }
    }
    var notificationsEnabled by remember { mutableStateOf(Reminders.enabled(context)) }
    var notificationsAllowed by remember { mutableStateOf(context.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled()) }
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) { val observer=LifecycleEventObserver {_,event->if(event==Lifecycle.Event.ON_RESUME) {notificationsAllowed=context.getSystemService(android.app.NotificationManager::class.java).areNotificationsEnabled();bankResume++} }; lifecycle.addObserver(observer); onDispose{lifecycle.removeObserver(observer)} }
    val notification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        notificationsAllowed=allowed
        if(allowed) { Reminders.configure(context,true); notificationsEnabled=true; message("Avisos diários ativados.") } else message("Notificações desativadas. Você pode ativá-las nas configurações do Android.")
    }
    val tabs = listOf("Resumo", "Extrato", "Agenda", "Planejar")
    val navIcons = listOf(Icons.Outlined.SpaceDashboard, Icons.AutoMirrored.Outlined.ReceiptLong, Icons.Outlined.CalendarMonth, Icons.Outlined.Savings)
    BackHandler(page !in tabs) { page="Planejar" }
    Scaffold(
        topBar={ TopAppBar(title={Text(if(page=="Resumo") "Katto" else page)}, navigationIcon={ if(page !in tabs) IconButton(onClick={page="Planejar"}) { Icon(Icons.AutoMirrored.Outlined.ArrowBack,"Voltar para Planejar") } }, actions={
            IconButton(onClick={page="Dados e privacidade"}) { Icon(Icons.Outlined.Settings,"Dados e privacidade") }
        }) },
        bottomBar={ NavigationBar { tabs.forEachIndexed { i,t -> NavigationBarItem(selected=page==t, onClick={page=t}, icon={Icon(navIcons[i], null)}, label={Text(t)}, colors=NavigationBarItemDefaults.colors(indicatorColor=MaterialTheme.colorScheme.primary,selectedIconColor=MaterialTheme.colorScheme.onPrimary,selectedTextColor=MaterialTheme.colorScheme.onSurface,unselectedIconColor=MaterialTheme.colorScheme.onSurface,unselectedTextColor=MaterialTheme.colorScheme.onSurface)) } } },
        floatingActionButton={ if(page in listOf("Resumo","Extrato","Agenda")) FloatingActionButton(onClick={selectedEntry=null;dialog="entry"}) { Icon(Icons.Outlined.Add,"Novo lançamento") } },
        snackbarHost={SnackbarHost(snackbar)}
    ) { padding ->
        val s = snapshot
        if(s==null) Box(Modifier.padding(padding).fillMaxSize(),contentAlignment=androidx.compose.ui.Alignment.Center) { CircularProgressIndicator() }
        else Column(Modifier.padding(padding).fillMaxSize()) {
            val combined=ledgerSnapshot?.takeIf { ledgerRevision==bankRevision } ?: s
            if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if(page in listOf("Resumo","Extrato","Agenda","Cartões")) MonthSelector(month, { month=month.minusMonths(1) }, { month=month.plusMonths(1) })
            when(page) {
                "Resumo" -> Overview(combined,month,{page=it},{dialog="entry"},widgets=s.dashboard.order.filterNot { it in s.dashboard.hidden },onCustomize={dialog="dashboard"})
                "Extrato" -> Ledger(combined,month,bankSyncing,bankNotice,::refreshBanks) { selectedEntry=it; dialog=if(it.bankAccountId.isNotEmpty()) "bank-detail" else "detail" }
                "Agenda" -> CalendarScreen(s,month) { selectedEntry=it;dialog="detail" }
                "Planejar" -> Planner(s) { page=it }
                "Cartões" -> CardsScreen(s,month,onAdd={dialog="card"}, onPurchase={selectedCard=it;dialog="purchase"}, onPay={ c -> val invoiceMonth=month; mutate { store.saveCardPayment(c.id,invoiceMonth) } })
                "Recorrências", "Assinaturas" -> RecurringScreen(s,page=="Assinaturas",onAdd={dialog=if(page=="Assinaturas") "subscription" else "recurring"},onDelete={r->mutate{store.deleteRecurring(r.id)}})
                "Cofrinhos" -> GoalsScreen(s,onAdd={dialog="goal"},onDeposit={selectedGoal=it;dialog="deposit"})
                "Investimentos" -> InvestmentsScreen(s,onAdd={selectedInvestment=null;dialog="investment"},onEdit={selectedInvestment=it;dialog="investment"})
                "Categorias" -> CategoriesScreen(s,onAdd={categoryEdit=null;dialog="category"},onEdit={categoryEdit=it;dialog="category"},onMove={c,delta->mutate{store.moveCategory(c.id,delta)}})
                "Dados e privacidade" -> SettingsScreen(onBackup={export.launch("katto-backup-${LocalDate.now()}.json")},onRestore={import.launch(arrayOf("application/json","text/plain","application/octet-stream"))},notificationsEnabled=notificationsEnabled,notificationsAllowed=notificationsAllowed,onNotificationSettings={context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,context.packageName))},onDisableNotifications={Reminders.configure(context,false);notificationsEnabled=false;message("Avisos desativados.")},onNotifications={if(Build.VERSION.SDK_INT>=33) notification.launch(Manifest.permission.POST_NOTIFICATIONS) else {Reminders.configure(context,true);notificationsEnabled=true;message("Avisos diários ativados.")}},onOpenFinance={page="Open Finance"})
                "Open Finance" -> OpenFinanceScreen(loginStatus,onLoginStatusConsumed)
            }
        }
    }
    snapshot?.let { s ->
        when(dialog) {
            "dashboard" -> DashboardEditor(
                order=s.dashboard.order,
                hidden=s.dashboard.hidden,
                onMove={ id,direction -> mutate { val current=store.read().dashboard;store.saveDashboardLayout(current.moved(id,direction)) } },
                onToggle={ id -> mutate { val current=store.read().dashboard;store.saveDashboardLayout(current.toggled(id)) } },
                onClose={dialog=""}
            )
            "entry", "purchase" -> EntryForm(s,if(dialog=="purchase") selectedCard else null,{dialog=""}) {title,amount,kind,date,category,paid,card,count ->
                mutate { if(card!=null) store.saveEntries(Finance.installmentEntries(title,amount,count,LocalDate.parse(date),card,category)) else store.saveEntry(Entry(title=title,amount=amount,kind=kind,date=date,category=category,paid=paid)) };dialog=""
            }
            "card" -> CardForm({dialog=""}) { name,limit,closing,due,color -> mutate {store.saveCard(Card(name=name,limit=limit,closingDay=closing,dueDay=due,color=color))};dialog="" }
            "recurring", "subscription" -> RecurringForm(s,dialog=="subscription",{dialog=""}) { title,amount,kind,category,day ->
                val subscription=dialog=="subscription"; mutate{store.saveRecurring(Recurring(title=title,amount=amount,kind=kind,category=category,day=day,subscription=subscription));store.generateMonth(month)};dialog=""
            }
            "goal" -> GoalForm({dialog=""}) {name,target->mutate{store.saveGoal(Goal(name=name,target=target,saved=0))};dialog=""}
            "deposit" -> selectedGoal?.let { goal -> DepositForm(goal,{dialog=""}) { amount -> mutate{if(amount>0)store.addGoalFunds(goal.id,amount) else store.withdrawGoalFunds(goal.id,-amount)};dialog="" } }
            "investment" -> InvestmentForm(selectedInvestment,{dialog=""}) {name,contributed,current -> mutate{store.saveInvestment(Investment(id=selectedInvestment?.id ?: java.util.UUID.randomUUID().toString(),name=name,contributed=contributed,current=current))};dialog=""}
            "category" -> CategoryForm(categoryEdit,{dialog=""}) {name,color,icon,group->mutate{store.saveCategory(Category(id=categoryEdit?.id?:java.util.UUID.randomUUID().toString(),name=name,color=color,position=categoryEdit?.position?:s.categories.size,icon=icon,group=group))};dialog=""}
            "bank-detail" -> selectedEntry?.let { entry ->
                BankEntryDetail(entry,ledgerSnapshot ?: s,s,bankLinks.values.toSet(),{dialog=""}) { category,similar,manualId ->
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                val key=BankLedger.transactionKey(entry) ?: error("Movimentação inválida.")
                                if(manualId!=null) require(store.read().entries.any { it.id==manualId && BankLedgerIntegration.canLink(entry,it) }) { "O registro manual mudou. Abra o movimento novamente." }
                                bankStore.classify(key,category,similar,manualId)
                            }
                            dialog="";message("Classificação salva.")
                        } catch(e: Exception) { message(e.message ?: "Não foi possível classificar.") }
                    }
                }
            }
            "detail" -> selectedEntry?.let { entry -> EntryDetail(entry,s,{dialog=""},onPaid={mutate{store.saveEntry(entry.copy(paid=!entry.paid))};dialog=""},onDelete={mutate{store.deleteEntry(entry.id)};dialog=""},onUpdate={updated->mutate{store.saveEntry(updated)};dialog=""}) }
        }
    }
    restoring?.let { backup -> AlertDialog(onDismissRequest={restoring=null},title={Text("Restaurar este backup?")},text={Text("Os dados atuais serão substituídos pelos dados do arquivo. Salve um backup atual antes de continuar. O arquivo será validado antes da alteração.")},confirmButton={TextButton(onClick={mutate{store.importBackup(backup)};restoring=null}){Text("Substituir dados")}},dismissButton={TextButton(onClick={restoring=null}){Text("Cancelar")}}) }
}

@Composable fun MonthSelector(month: YearMonth,prev:()->Unit,next:()->Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal=Space.md),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
        IconButton(onClick=prev) {Icon(Icons.Outlined.ChevronLeft,"Mês anterior")}
        Text(month.format(DateTimeFormatter.ofPattern("MMMM 'de' yyyy",br)).replaceFirstChar{it.uppercase()},style=MaterialTheme.typography.titleMedium)
        IconButton(onClick=next) {Icon(Icons.Outlined.ChevronRight,"Próximo mês")}
    }
}
