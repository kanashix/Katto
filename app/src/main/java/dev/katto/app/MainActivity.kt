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
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.core.view.WindowCompat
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(false)
        }
        enableEdgeToEdge()
        financeReturn.receive(intent)
        setContent {
            KattoTheme {
                val lightBars = MaterialTheme.colorScheme.background.luminance() > 0.5f
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = lightBars
                        isAppearanceLightNavigationBars = lightBars
                    }
                }
                KattoApp(financeReturn.count, financeReturn.loginStatus, financeReturn::consume)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun KattoApp(financeReturn: Int = 0, loginStatus: FinanceLoginStatus? = null, onLoginStatusConsumed: (FinanceLoginStatus) -> Unit = {}) {
    val context = LocalContext.current
    val store = remember { FinanceStore(context) }
    val bankStore = remember { OpenFinanceStore(context) }
    val bankPlugin = remember { PluggyPlugin(context) }
    val bankRevision by OpenFinanceStore.changes.collectAsState()
    var bankState by remember { mutableStateOf<OpenFinanceStore.LedgerState?>(null) }
    var bankReadError by remember { mutableStateOf<String?>(null) }
    var bankPhase by remember { mutableStateOf<BankSyncPhase?>(null) }
    var bankSyncError by remember { mutableStateOf<String?>(null) }
    var bankResume by remember { mutableIntStateOf(0) }
    var loadedBankRevision by remember { mutableLongStateOf(-1L) }
    var ledgerRevision by remember { mutableLongStateOf(-1L) }
    var ledgerSnapshot by remember { mutableStateOf<Snapshot?>(null) }
    LaunchedEffect(bankRevision) {
        try {
            val loaded = withContext(Dispatchers.IO) { bankStore.pruneInvalidLinks(store.read());bankStore.ledgerState() }
            bankState=loaded;loadedBankRevision=bankRevision;bankReadError=null
        } catch(cancelled: CancellationException) { throw cancelled }
        catch(_: Exception) {
            bankReadError="Não foi possível abrir o extrato bancário. Tente atualizar novamente."
        }
    }
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf<Snapshot?>(null) }
    LaunchedEffect(snapshot,bankState,loadedBankRevision) {
        val state=bankState ?: return@LaunchedEffect
        snapshot?.let { manual ->
            val revision=loadedBankRevision
            ledgerSnapshot=withContext(Dispatchers.IO) { BankLedgerIntegration.combine(manual,state.bank,state.overrides,state.links,state.dismissed) }
            ledgerRevision=revision
        }
    }
    var page by rememberSaveable { mutableStateOf("Resumo") }
    var notificationsFrom by rememberSaveable { mutableStateOf("Resumo") }
    var handledFinanceReturn by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(financeReturn) {
        if (financeReturn > 0 && financeReturn != handledFinanceReturn) page = "Open Finance"
        handledFinanceReturn = financeReturn
    }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var projectionFilter by remember { mutableStateOf<ProjectionFilter?>(null) }
    var spendingCategory by remember { mutableStateOf<String?>(null) }
    var ofxReview by remember { mutableStateOf<OfxReview?>(null) }
    var ofxBusy by remember { mutableStateOf(false) }
    var ofxError by remember { mutableStateOf<String?>(null) }
    var dialog by remember { mutableStateOf("") }
    var dashboardBeforeEditing by remember { mutableStateOf<DashboardLayout?>(null) }
    var newCardSaved by remember { mutableStateOf(false) }
    var selectedEntry by remember { mutableStateOf<Entry?>(null) }
    var selectedSubscription by remember { mutableStateOf<Recurring?>(null) }
    var selectedCard by remember { mutableStateOf<Card?>(null) }
    var selectedGoal by remember { mutableStateOf<Goal?>(null) }
    var goalPlanned by remember { mutableStateOf(false) }
    var goalsTab by rememberSaveable { mutableStateOf(false) }
    var selectedInvestment by remember { mutableStateOf<Investment?>(null) }
    var categoryEdit by remember { mutableStateOf<Category?>(null) }
    var restoring by remember { mutableStateOf<String?>(null) }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(dialog) { formError=null }
    LaunchedEffect(restoring) { restoreError=null }
    var busy by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    fun message(text: String) { scope.launch { snackbar.showSnackbar(text) } }
    fun refreshBanks() {
        if (bankPhase != null) return
        if (!bankPlugin.configured) { page = "Open Finance"; return }
        bankPhase = BankSyncPhase.CONNECTIONS
        bankSyncError = null
        scope.launch {
            try {
                bankPlugin.sync { phase -> withContext(Dispatchers.Main) { bankPhase = phase } }
            } catch(cancelled: CancellationException) { throw cancelled }
            catch(e: Exception) { bankSyncError = bankFailure(e) }
            finally { bankPhase = null }
        }
    }
    LaunchedEffect(bankResume,loginStatus) {
        if(bankPlugin.configured && BankSync.enabled(context)) {
            BankSync.schedule(context)
            val lastAttempt = withContext(Dispatchers.IO) { bankPlugin.cached().let { it.syncAttemptedAt ?: it.syncedAt } }
            val stale=lastAttempt==null || runCatching { java.time.Instant.parse(lastAttempt).isBefore(java.time.Instant.now().minusSeconds(300)) }.getOrDefault(true)
            if(stale) refreshBanks()
        }
    }
    DisposableEffect(Unit) { onDispose { bankPlugin.close();bankStore.close() } }
    fun mutate(
        afterSuccess: () -> Unit = {},
        onFailure: ((String) -> Unit)? = null,
        errorMessage: (Exception) -> String = { it.message ?: "Não foi possível salvar. Tente novamente." },
        action: () -> Unit,
    ) {
        if(busy) return
        busy=true
        scope.launch {
            try {
                val committed = withContext(Dispatchers.IO) { commitThenRefresh(action) { store.read() } }
                // The write succeeded. A later cache/read failure must never invite retrying that write.
                afterSuccess()
                committed.value?.let { snapshot=it }
                if(committed.refreshError!=null) {
                    snackbar.showSnackbar("Alteração salva. Não foi possível atualizar a tela; reabra o aplicativo para recarregar os dados.")
                } else committed.value?.let { current ->
                    try { withContext(Dispatchers.IO) { bankStore.pruneInvalidLinks(current) } }
                    catch(cancelled: CancellationException) { throw cancelled }
                    catch(_: Exception) { message("Alteração salva. Não foi possível atualizar os vínculos bancários; tente atualizar o extrato.") }
                }
            } catch(cancelled: CancellationException) { throw cancelled }
            catch(e: Exception) {
                val failure = errorMessage(e)
                if(onFailure!=null) onFailure(failure) else snackbar.showSnackbar(failure)
            } finally { busy=false }
        }
    }
    fun saveForm(afterSuccess: () -> Unit = {}, action: () -> Unit) {
        val currentDialog=dialog
        formError=null
        mutate(afterSuccess={afterSuccess();if(dialog==currentDialog)dialog=""},onFailure={formError=it},action=action)
    }
    var loadAttempt by remember { mutableIntStateOf(0) }
    var loadError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(month, loadAttempt) {
        loadError = null
        try {
            val (loaded, recurrenceWarning) = withContext(Dispatchers.IO) {
                val warning = try {
                    store.generateMonth(month)
                    null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    error.message ?: "Não foi possível gerar as recorrências do mês."
                }
                store.read() to warning
            }
            snapshot = loaded
            recurrenceWarning?.let { snackbar.showSnackbar(it) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val message = error.message ?: "Não foi possível abrir seus dados."
            if (snapshot == null) loadError = message else snackbar.showSnackbar(message)
        }
    }
    var exportingBackup by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null && !exportingBackup) {
            exportingBackup = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        val content = store.exportBackup()
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(content) }
                            ?: error("Não foi possível abrir o arquivo.")
                    }
                    message("Backup salvo. Guarde o arquivo em um local privado.")
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    message(context.getString(backupErrorMessage(error, R.string.backup_export_failed)))
                } finally {
                    exportingBackup = false
                }
            }
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri != null) scope.launch {
            try { restoring = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { input ->
                readBackupInput(input)
            } ?: error("Não foi possível abrir o arquivo.") } }
            catch(cancelled: CancellationException) { throw cancelled }
            catch(e: Exception) { snackbar.showSnackbar(context.getString(backupErrorMessage(e, R.string.backup_read_failed))) }
        }
    }
    val ofxPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            ofxBusy = true
            ofxError = null
            try {
                val existing = ledgerSnapshot?.entries ?: snapshot?.entries.orEmpty()
                ofxReview = withContext(Dispatchers.IO) {
                    val rows = context.contentResolver.openInputStream(uri)?.use(OfxImport::read)
                        ?: error("Não foi possível abrir o extrato.")
                    val known = store.importedOfxIds()
                    val name = runCatching {
                        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                    }.getOrNull()?.take(160)?.ifBlank { "Arquivo OFX" } ?: "Arquivo OFX"
                    OfxReview(rows, known, possibleOfxDuplicates(rows, existing, known), name)
                }
                page = "Revisar OFX"
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { message(error.message ?: "Não foi possível ler o extrato OFX.") }
            finally { ofxBusy = false }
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
    fun backFromPage() {
        page = when (page) {
            "Notificações" -> notificationsFrom
            "category-rules" -> "Categorias"
            "Open Finance" -> "Dados e privacidade"
            "Revisar OFX" -> { ofxReview = null; "Dados e privacidade" }
            else -> "Planejar"
        }
    }
    val reviewState = ledgerSnapshot?.takeIf { ledgerRevision == bankRevision && bankReadError == null }
    val latestReviews = ledgerSnapshot?.duplicateReviews.orEmpty()
    val pendingDuplicates = latestReviews.count { !it.automatic }
    var duplicateFeedback by remember { mutableStateOf<OpenFinanceStore.DuplicateUndo?>(null) }
    BackHandler(page !in tabs) { if (page != "Revisar OFX" || !busy) backFromPage() }
    val canvasColor = MaterialTheme.colorScheme.background
    val activeTab = if (page in tabs) page else "Planejar"
    val selectTab: (String) -> Unit = { tab ->
        projectionFilter = null
        spendingCategory = null
        page = tab
    }
    val rail: @Composable () -> Unit = { KattoNavigationRail(tabs, activeTab, selectTab) }
    KattoAdaptiveFrame(rail.takeUnless { page == "Revisar OFX" }) { usesRail ->
    Scaffold(
        containerColor = canvasColor,
        topBar={ TopAppBar(title={Text(when(page) {
            "Resumo" -> "Katto"
            "category-rules" -> stringResource(R.string.manage_category_rules)
            else -> page
        })}, colors = TopAppBarDefaults.topAppBarColors(containerColor = canvasColor, scrolledContainerColor = canvasColor), navigationIcon={ if(page !in tabs) IconButton(enabled=page!="Revisar OFX" || !busy,onClick={backFromPage()}, modifier = Modifier.kattoFocusRing(CircleShape)) { Icon(kattoIconVector("back"),"Voltar") } }, actions={
            if (page != "Notificações") IconButton(onClick={notificationsFrom=page;page="Notificações"}, modifier = Modifier.kattoFocusRing(CircleShape)) {
                val description = if (pendingDuplicates > 0) "Notificações: $pendingDuplicates para revisar" else "Notificações"
                BadgedBox(badge={ if (pendingDuplicates > 0) Badge { Text(if (pendingDuplicates > 99) "99+" else pendingDuplicates.toString()) } }) {
                    Icon(kattoIconVector("bell"),description)
                }
            }
            if (page != "Dados e privacidade") IconButton(onClick={page="Dados e privacidade"}, modifier = Modifier.kattoFocusRing(CircleShape)) { Icon(kattoIconVector("settings"),"Dados e privacidade") }
        }) },
        bottomBar = {
            if (!usesRail && page != "Revisar OFX") KattoExpandableNavigation(tabs, activeTab, selectTab)
        },
        floatingActionButton = {
            if (page in listOf("Resumo", "Extrato", "Agenda")) {
                val interaction = remember { MutableInteractionSource() }
                FloatingActionButton(
                    onClick = { selectedEntry = null; dialog = "entry" },
                    modifier = Modifier.kattoPressScale(interaction).kattoFocusRing(),
                    interactionSource = interaction,
                ) { Icon(kattoIconVector("plus"), "Novo lançamento") }
            }
        },
        snackbarHost={SnackbarHost(snackbar)}
    ) { padding ->
        val s = snapshot
        if (s == null) {
            val error = loadError
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                if (error == null) KattoBusyRing()
                else Column(Modifier.fillMaxWidth().padding(Space.lg), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                    Text("Não foi possível abrir seus dados", style = MaterialTheme.typography.titleLarge)
                    Text(error, style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { loadAttempt++ }, modifier = Modifier.kattoFocusRing(CircleShape)) { Text("Tentar novamente") }
                }
            }
        } else Column(Modifier.padding(padding).fillMaxSize()) {
            val combined=ledgerSnapshot?.takeIf { ledgerRevision==bankRevision } ?: s
            if(busy && page != "Notificações") KattoBusyLine(Modifier.fillMaxWidth())
            if (page in listOf("Resumo", "Extrato", "Agenda", "Cartões")) {
                MonthSelector(
                    month = month,
                    prev = { projectionFilter=null;month = month.minusMonths(1) },
                    next = { projectionFilter=null;month = month.plusMonths(1) },
                    horizontalPadding = if (page == "Resumo") ScreenHorizontalPadding else Space.md,
                    tabularDigits = page == "Extrato",
                )
            }
            when(page) {
                "Agenda", "Notificações" -> Crossfade(
                    targetState = page,
                    animationSpec = if (LocalKattoMotionScale.current == 0f) snap() else MotionTokens.panel(),
                    label = "agenda-and-notifications",
                ) { activePage ->
                    if (activePage == "Agenda") {
                        CalendarScreen(combined, month, interactive = page == activePage) {
                            if (page == activePage) {
                                selectedEntry = s.entries.firstOrNull { local -> local.id == it.id } ?: it
                                dialog = if (it.bankAccountId.isNotEmpty()) "bank-detail" else "detail"
                            }
                        }
                    } else DuplicateNotifications(
                        reviews = latestReviews,
                        ready = reviewState != null,
                        error = bankReadError,
                        busy = busy || page != activePage,
                        feedback = duplicateFeedback,
                        onUndo = { decision ->
                            mutate(
                                afterSuccess = { duplicateFeedback = null; message("Decisão desfeita.") },
                                onFailure = { duplicateFeedback = null; message(it) },
                            ) { bankStore.undoDuplicate(store.read(), decision) }
                        },
                    ) { pair, duplicate ->
                        var feedback: OpenFinanceStore.DuplicateUndo? = null
                        mutate(afterSuccess = { duplicateFeedback = feedback }) {
                            feedback = bankStore.reviewDuplicate(store.read(), pair, duplicate)
                        }
                    }
                }
                "Resumo" -> {
                    val layout = if (dialog == "dashboard") dashboardBeforeEditing ?: s.dashboard else s.dashboard
                    Overview(combined,month,{projectionFilter=null;spendingCategory=null;page=it},{dialog="entry"},
                        widgets = layout.order,
                        hiddenWidgets = layout.hidden,
                        onCustomize = {
                            dashboardBeforeEditing = s.dashboard
                            dialog = "dashboard"
                        },
                        onProjectionEntries={spendingCategory=null;projectionFilter=it;page="Extrato"},
                        onCategoryEntries={projectionFilter=null;spendingCategory=it ?: ALL_SPENDING_CATEGORIES;page="Extrato"})
                }
                "Extrato" -> Ledger(
                    combined, month, bankPhase,
                    bankSyncError ?: bankReadError ?: bankState?.bank?.partialSyncDetail(),
                    bankSyncError == null && bankReadError == null &&
                        bankState?.bank?.failedConnectionIds?.isNotEmpty() == true,
                    bankState?.bank?.let(::confirmedBankDates).orEmpty(), ::refreshBanks,
                    projection=projectionFilter, onClearProjection={ projectionFilter=null },
                    onCards={ page="Cartões" },
                    spendingCategory=spendingCategory, onClearSpendingCategory={ spendingCategory=null },
                ) {
                    selectedEntry=s.entries.firstOrNull { entry -> entry.id == it.id } ?: it
                    dialog=if(it.bankAccountId.isNotEmpty()) "bank-detail" else "detail"
                }
                "Revisar OFX" -> {
                    val review = ofxReview
                    if (review == null) LaunchedEffect(Unit) { page = "Dados e privacidade" }
                    else OfxReviewScreen(review, s.categories, busy, ofxError) { entries ->
                        ofxError = null
                        var imported = 0
                        mutate(afterSuccess = {
                            ofxReview = null
                            projectionFilter = null
                            spendingCategory = null
                            month = YearMonth.from(LocalDate.parse(entries.maxOf(Entry::date)))
                            page = "Extrato"
                            message(if (imported == 1) "1 lançamento importado." else "$imported lançamentos importados.")
                        }, onFailure = { ofxError = it }) { imported = store.importOfx(entries) }
                    }
                }
                "Planejar" -> Planner { page=it }
                "Cartões" -> CardsScreen(combined,month,onAdd={newCardSaved=false;dialog="card"}, onCustomize={selectedCard=it;dialog="card-cover"}, onPurchase={selectedCard=it;dialog="purchase"}, onPay={ c, ofxId -> val invoiceMonth=month; mutate { store.saveCardPayment(c.id,invoiceMonth,ofxId=ofxId) } },onBankEntry={selectedEntry=it;dialog="bank-detail"},onInstallment={selectedEntry=it;dialog="detail"},onRemove={selectedCard=it;dialog="remove-card"})
                "Recorrências", "Assinaturas" -> RecurringScreen(combined,page=="Assinaturas",YearMonth.now(),onBankEntry={selectedEntry=it;dialog="bank-detail"},onAdd={dialog=if(page=="Assinaturas") "subscription" else "recurring"},onDelete={r->mutate{store.deleteRecurring(r.id)}},onChangePayment={selectedSubscription=it;dialog="subscription-payment"},
                    onUpcomingEntry={
                        val stored = if (it.bankAccountId.isNotEmpty()) it else s.entries.firstOrNull { entry -> entry.id == it.id }
                        if (stored != null) {
                            selectedEntry = stored
                            dialog = if (stored.bankAccountId.isNotEmpty()) "bank-detail" else "detail"
                        }
                    })
                "Cofrinhos" -> GoalsScreen(s,tab=goalsTab,onTab={goalsTab=it},onAdd={planned->selectedGoal=null;goalPlanned=planned;dialog="goal"},onDeposit={selectedGoal=it;dialog="deposit"},onEdit={selectedGoal=it;goalPlanned=it.targetDate.isNotEmpty();dialog="goal"})
                "Investimentos" -> InvestmentsScreen(s,onAdd={selectedInvestment=null;dialog="investment"},onEdit={selectedInvestment=it;dialog="investment"})
                "Categorias" -> CategoriesScreen(s,onAdd={categoryEdit=null;dialog="category"},onEdit={categoryEdit=it;dialog="category"},onMove={c,delta->mutate{store.moveCategory(c.id,delta)}},onRules={page="category-rules"})
                "category-rules" -> {
                    var retry by remember { mutableIntStateOf(0) }
                    var result by remember { mutableStateOf<Result<List<OpenFinanceStore.CategoryRuleSummary>>?>(null) }
                    LaunchedEffect(bankRevision, retry, s.categories) {
                        result = try {
                            Result.success(withContext(Dispatchers.IO) { bankStore.categoryRules(bankStore.read(), s.categories) })
                        } catch (cancelled: CancellationException) { throw cancelled }
                        catch (error: Exception) { Result.failure(error) }
                    }
                    val rules = result?.getOrNull()
                    val saved = stringResource(R.string.category_rule_saved)
                    val saveFailure = stringResource(R.string.category_rule_save_failed)
                    val deleted = stringResource(R.string.category_rule_deleted)
                    when {
                        rules != null -> CategoryRulesScreen(rules, s.categories,
                            onUpdate = { id, categoryId, onResult -> mutate(
                                afterSuccess = { onResult(null); message(saved) },
                                onFailure = { onResult(it) },
                                errorMessage = { saveFailure },
                            ) {
                                bankStore.updateCategoryRule(id, categoryId, store.read().categories)
                            } },
                            onDelete = { id -> mutate(afterSuccess = { message(deleted) }) {
                                bankStore.deleteCategoryRule(id)
                            } },
                            busy = busy,
                        )
                        result == null -> Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                            KattoBusyRing()
                        }
                        else -> Box(Modifier.padding(Space.lg)) {
                            EmptyState(stringResource(R.string.category_rules_load_error),
                                action = stringResource(R.string.category_rules_retry)) { retry++ }
                        }
                    }
                }
                "Dados e privacidade" -> SettingsScreen(onBackup={export.launch("katto-backup-${LocalDate.now()}.json")},exportingBackup=exportingBackup,onRestore={import.launch(arrayOf("application/json","text/plain","application/octet-stream"))},onImportOfx={ofxPicker.launch(arrayOf("*/*"))},importingOfx=ofxBusy,notificationsEnabled=notificationsEnabled,notificationsAllowed=notificationsAllowed,onNotificationSettings={context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,context.packageName))},onDisableNotifications={Reminders.configure(context,false);notificationsEnabled=false;message("Avisos desativados.")},onNotifications={if(Build.VERSION.SDK_INT>=33) notification.launch(Manifest.permission.POST_NOTIFICATIONS) else {Reminders.configure(context,true);notificationsEnabled=true;message("Avisos diários ativados.")}},onOpenFinance={page="Open Finance"})
                "Open Finance" -> OpenFinanceScreen(combined, loginStatus, onLoginStatusConsumed) {
                    selectedEntry = it
                    dialog = "bank-detail"
                }
            }
        }
    }
    }
    CompositionLocalProvider(LocalFormOperation provides FormOperation(busy,formError)) {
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
                saveForm{ if(card!=null) store.saveEntries(Finance.installmentEntries(title,amount,count,LocalDate.parse(date),card,category)) else store.saveEntry(Entry(title=title,amount=amount,kind=kind,date=date,category=category,paid=paid)) }
            }
            "card" -> CardForm(null, { dialog = "" }, saved = newCardSaved) { card ->
                formError = null
                mutate(afterSuccess = { newCardSaved = true }, onFailure = { formError = it }) {
                    store.saveCard(card)
                }
            }
            "remove-card" -> selectedCard?.let { card ->
                val hasHistory = s.entries.any { it.cardId == card.id }
                AlertDialog(
                    onDismissRequest = { if (!busy) dialog = "" },
                    title = { KattoDialogMotionOwner(); Text("Excluir ${card.name}?") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(Space.sm)) {
                            Text(if (hasHistory) "O cartão sairá da lista de ativos. Parcelas, faturas e pagamentos ficarão em cartões arquivados." else "O cartão será removido da sua lista.")
                            formError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        }
                    },
                    confirmButton = { KattoTextButton(enabled = !busy, onClick = { saveForm { store.removeCard(card.id) } }) { Text("Excluir cartão") } },
                    dismissButton = { KattoTextButton(enabled = !busy, onClick = { dialog = "" }) { Text("Cancelar") } },
                )
            }
            "card-cover" -> selectedCard?.let { initial ->
                CardForm(initial, { dialog = "" }) { card ->
                    saveForm { store.updateCardAppearance(card.id, card.name, card.color, card.texture) }
                }
            }
            "recurring", "subscription" -> RecurringForm(s,dialog=="subscription",{dialog=""}) { title,amount,kind,category,day,tag,firstDue,payment ->
                val subscription = dialog == "subscription"
                val start = firstDue?.let(YearMonth::from) ?: YearMonth.now()
                saveForm {
                    store.saveRecurring(Recurring(title=title, amount=amount, kind=kind, category=category,
                        day=day, subscription=subscription, tag=tag, startMonth=start.toString(), annual=firstDue!=null, payment=payment),
                        generateThrough = maxOf(month, YearMonth.now()))
                }
            }
            "subscription-payment" -> selectedSubscription?.let { rule ->
                SubscriptionPaymentForm(rule, onClose = { dialog = "" }) { payment ->
                    saveForm { store.updateSubscriptionPayment(rule.id, payment) }
                }
            }
            "goal" -> GoalForm(initial=selectedGoal,planned=goalPlanned,onClose={dialog=""},onDelete=selectedGoal?.let { goal -> { saveForm{store.deleteGoal(goal.id)} } }) {name,target,date->
                val editing=selectedGoal
                saveForm(afterSuccess={goalsTab=date.isNotEmpty()}){if(editing!=null)store.updateGoalPlan(editing.id,name,target,date) else store.saveGoal(Goal(name=name,target=target,saved=0,targetDate=date))}
            }
            "deposit" -> selectedGoal?.let { goal -> DepositForm(goal,{dialog=""}) { amount ->
                saveForm(afterSuccess = {
                    message(if (amount > 0) "${money(amount)} guardados em ${goal.name}." else "${money(-amount)} resgatados de ${goal.name}.")
                }) {
                    if (amount > 0) store.addGoalFunds(goal.id, amount) else store.withdrawGoalFunds(goal.id, -amount)
                }
            } }
            "investment" -> {
                val position = selectedInvestment
                InvestmentForm(
                    initial = position,
                    hasMovements = position != null && s.entries.any { it.assetId == "investment:${position.id}" },
                    onClose = { dialog = "" },
                    onArchiveChange = { archived ->
                        if (position != null) saveForm(afterSuccess = {
                            message(context.getString(if (archived) R.string.investment_archived_feedback else R.string.investment_reactivated_feedback))
                        }) { store.setInvestmentArchived(position.id, archived) }
                    },
                    onDelete = {
                        if (position != null) saveForm(afterSuccess = {
                            message(context.getString(R.string.investment_deleted_feedback))
                        }) { store.deleteInvestment(position.id) }
                    },
                ) { name, contributed, current ->
                    saveForm {
                        store.saveInvestment(position?.copy(name = name, contributed = contributed, current = current)
                            ?: Investment(name = name, contributed = contributed, current = current))
                    }
                }
            }
            "category" -> CategoryForm(categoryEdit,{dialog=""}) {name,color,icon,group->saveForm{store.saveCategory(Category(id=categoryEdit?.id?:java.util.UUID.randomUUID().toString(),name=name,color=color,position=categoryEdit?.position?:s.categories.size,icon=icon,group=group))}}
            "bank-detail" -> selectedEntry?.let { entry ->
                BankEntryDetail(entry,ledgerSnapshot ?: s,s,bankState?.links?.values?.toSet().orEmpty(),{dialog=""}) { category,similar,manualId ->
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) {
                                val key=BankLedger.transactionKey(entry) ?: error("Movimentação inválida.")
                                if (manualId != null) {
                                    val latest = store.read()
                                    val rules = latest.recurring.associateBy(Recurring::id)
                                    require(latest.entries.any { it.id == manualId && BankLedgerIntegration.canLink(entry, it, rules) }) {
                                        "O registro manual mudou. Abra o movimento novamente."
                                    }
                                }
                                if (manualId == null && entry.bankManualEntryId.isNotEmpty()) {
                                    bankStore.reviewDuplicate(store.read(),DuplicatePair(key,entry.bankManualEntryId),duplicate=false)
                                } else bankStore.classify(key,category,similar,manualId)
                            }
                            dialog="";message("Classificação salva.")
                        } catch(cancelled: CancellationException) { throw cancelled }
                        catch(e: Exception) { message(e.message ?: "Não foi possível classificar.") }
                    }
                }
            }
            "detail" -> selectedEntry?.let { entry -> EntryDetail(entry,s,{dialog=""},onPaid={saveForm{store.saveEntry(entry.copy(paid=!entry.paid))}},onDelete={saveForm{store.deleteEntry(entry.id)}},onUpdate={updated->saveForm{
                if (entry.cardId.isNotEmpty() && entry.kind == "expense") store.updateCardInstallment(entry.id, updated.title, updated.amount, updated.category)
                else store.saveEntry(updated)
            }}) }
        }
    }
    }
    restoring?.let { backup -> AlertDialog(
        shape = ShapeTokens.card,
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest={if(!busy)restoring=null},title={KattoDialogMotionOwner(); Text("Restaurar este backup?")},
        text={Column(verticalArrangement=Arrangement.spacedBy(Space.sm)) {
            Text("Os dados atuais serão substituídos pelos dados do arquivo. Salve um backup atual antes de continuar. O arquivo será validado antes da alteração.")
            restoreError?.let { FieldIssueText(it, style = MaterialTheme.typography.bodyMedium) }
            if(busy) KattoBusyLine(Modifier.fillMaxWidth())
        }},
        confirmButton={KattoTextButton(enabled=!busy,onClick={
            mutate(
                afterSuccess = { restoring = null; restoreError = null },
                onFailure = { restoreError = it },
                errorMessage = { context.getString(backupErrorMessage(it, R.string.backup_restore_failed)) },
            ) { store.importBackup(backup) }
        }){Text("Substituir dados")}},dismissButton={KattoTextButton(enabled=!busy,onClick={restoring=null}){Text("Cancelar")}}
    ) }

}

@Composable
private fun MonthSelector(month: YearMonth, prev: () -> Unit, next: () -> Unit, horizontalPadding: Dp, tabularDigits: Boolean) {
    val style = MaterialTheme.typography.titleMedium
    val formatter = remember { DateTimeFormatter.ofPattern("MMMM 'de' yyyy", br) }
    fun label(value: YearMonth) = value.format(formatter).replaceFirstChar { it.titlecase(br) }
    Row(Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
        IconButton(onClick=prev, modifier = Modifier.kattoFocusRing(CircleShape)) {Icon(kattoIconVector("left"),"Mês anterior")}
        Crossfade(
            targetState = month,
            modifier = Modifier.weight(1f).clearAndSetSemantics { text = AnnotatedString(label(month)) },
            animationSpec = if (LocalKattoMotionScale.current == 0f) snap() else MotionTokens.panel(),
            label = "Período selecionado",
        ) { visibleMonth ->
            Text(label(visibleMonth),
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                style = if (tabularDigits) style.withTabularDigits() else style)
        }
        IconButton(onClick=next, modifier = Modifier.kattoFocusRing(CircleShape)) {Icon(kattoIconVector("right"),"Próximo mês")}
    }
}
