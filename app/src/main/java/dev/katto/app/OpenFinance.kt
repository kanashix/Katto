package dev.katto.app

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.nio.charset.CodingErrorAction
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate

/** Bank records have their own cache; they never become manual Entries implicitly. */
data class BankConnection(val id: String, val institutionName: String, val status: String, val executionStatus: String?, val errorCode: String?, val lastUpdatedAt: String?, val dataUpdatedAt: String? = null)
data class BankAccount(val id: String, val connectionId: String, val name: String, val type: String, val subtype: String?, val currency: String, val balanceMinor: Long)
data class BankTransaction(val id: String, val accountId: String, val description: String, val amountMinor: Long, val direction: String, val status: String, val currency: String, val occurredOn: String, val updatedAt: String, val categoryId: String? = null, val category: String? = null, val operationType: String? = null, val installments: BankInstallment? = null)
data class BankSnapshot(
    val connections: List<BankConnection> = emptyList(),
    val accounts: List<BankAccount> = emptyList(),
    val transactions: List<BankTransaction> = emptyList(),
    val syncedAt: String? = null,
    val failedConnectionIds: Set<String> = emptySet(),
    val syncAttemptedAt: String? = null,
)

internal fun confirmedBankDates(snapshot: BankSnapshot): Map<String, String> {
    val accountConnections = snapshot.accounts.mapTo(HashSet(), BankAccount::connectionId)
    val connections = snapshot.connections.filter { it.id in accountConnections && it.status != "DISCONNECT_PENDING" }
    val repeatedNames = connections.groupingBy(BankConnection::institutionName).eachCount()
    val sequence = HashMap<String, Int>()
    return buildMap {
        connections.forEach { connection ->
            val name = connection.institutionName
            val number = (sequence[name] ?: 0) + 1
            sequence[name] = number
            connection.dataUpdatedAt?.let { time ->
                put(if (repeatedNames.getValue(name) > 1) "$name ($number)" else name, time)
            }
        }
    }
}

data class DeviceSession(val accessToken: String, val deviceId: String, val expiresAt: String) {
    override fun toString() = "DeviceSession(deviceId=$deviceId, expiresAt=$expiresAt)"
}
data class PendingConnection(val id: String, val expiresAt: String)
data class PendingLogin(val id: String, val state: String, val verifier: String, val expiresAt: String) {
    override fun toString() = "PendingLogin(id=$id, expiresAt=$expiresAt)"
}
data class LoginLaunch(val id: String, val url: String, val expiresAt: String) {
    override fun toString() = "LoginLaunch(id=$id, expiresAt=$expiresAt)"
}
data class LoginCallback(val request: String, val state: String, val code: String) {
    override fun toString() = "LoginCallback(request=$request)"
}
data class LoginProof(val verifier: String, val challenge: String, val state: String) {
    override fun toString() = "LoginProof(redacted)"
}
object NativeLogin {
    private val token = Regex("[A-Za-z0-9_-]{43}")
    fun proof(): LoginProof {
        fun random() = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val base64 = Base64.getUrlEncoder().withoutPadding()
        val verifier = base64.encodeToString(random())
        return LoginProof(verifier,base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))),base64.encodeToString(random()))
    }
    fun opaque(value: String): String = value.also { require(token.matches(it)) }
    private fun query(uri: URI): Map<String,String> {
        val parts = (uri.rawQuery ?: throw IllegalArgumentException()).split('&').map { part ->
            val pair = part.split('=',limit=2);require(pair.size == 2)
            URLDecoder.decode(pair[0],"UTF-8") to URLDecoder.decode(pair[1],"UTF-8")
        }
        require(parts.map { it.first }.distinct().size == parts.size)
        return parts.toMap()
    }
    fun callback(value: String): LoginCallback? = runCatching {
        require(value.length <= 1024)
        val uri = URI(value)
        require(uri.scheme == "katto" && uri.rawAuthority == "open-finance" && uri.rawPath == "/login" && uri.fragment == null)
        val q = query(uri);require(q.keys == setOf("request","state","code"))
        LoginCallback(BankJson.id(q.getValue("request")),opaque(q.getValue("state")),opaque(q.getValue("code")))
    }.getOrNull()
    fun validUrl(value: String, id: String, state: String): Boolean = runCatching {
        val uri = URI(value)
        require(uri.scheme == "https" && uri.host == PluggyPlugin.HOST && uri.port in setOf(-1,443) && uri.userInfo == null && uri.rawPath == "/login/email" && uri.fragment == null)
        val q = query(uri)
        q.keys == setOf("request","state") && q["request"] == id && q["state"] == state
    }.getOrDefault(false)
    fun matches(callback: LoginCallback,pending: PendingLogin): Boolean = callback.request == pending.id && MessageDigest.isEqual(callback.state.toByteArray(Charsets.US_ASCII),pending.state.toByteArray(Charsets.US_ASCII))
}
data class ConnectionLaunch(val id: String, val url: String, val expiresAt: String) {
    override fun toString() = "ConnectionLaunch(id=$id, expiresAt=$expiresAt)"
}
data class ConnectionState(val id: String, val state: String, val connectionId: String?)
enum class BankSyncPhase(val label: String) {
    CONNECTIONS("Consultando instituições…"),
    TRANSACTIONS("Buscando lançamentos…"),
    SAVING("Salvando a cópia no aparelho…"),
}

data class BankSyncFailure(val connectionId: String, val institutionName: String)

data class SyncResult(
    val imported: Int,
    val skipped: Int = 0,
    val cursor: String? = null,
    val failedConnections: List<BankSyncFailure> = emptyList(),
) {
    val partial: Boolean get() = failedConnections.isNotEmpty()
}
data class BankPage(val transactions: List<BankTransaction>, val nextCursor: String?)

interface DeviceSessionStore {
    fun read(): DeviceSession?
    fun save(session: DeviceSession)
    fun clearGrant()
    fun pending(): PendingConnection?
    fun savePending(pending: PendingConnection?)
    fun pendingLogin(): PendingLogin?
    fun savePendingLogin(pending: PendingLogin?)
}

interface OpenFinancePlugin {
    val name: String
    val configured: Boolean
    suspend fun createConnection(connectionId: String? = null): ConnectionLaunch
    suspend fun sync(): SyncResult
    suspend fun disconnect(connectionId: String)
}

class OpenFinanceException(val status: Int, message: String) : Exception(message)

interface OpenFinanceTransport {
    fun request(method: String, path: String, body: JSONObject?, token: String?, snapshotVersion: String? = null): JSONObject
}

/** Fixed TLS origin. Redirects and unbounded upstream responses are refused. */
class HttpsOpenFinanceTransport : OpenFinanceTransport {
    override fun request(method: String, path: String, body: JSONObject?, token: String?, snapshotVersion: String?): JSONObject {
        require(method in setOf("GET", "POST", "DELETE"))
        require(path.startsWith("/api/") && !path.contains('\\') && !path.contains('#') && !path.contains("://"))
        val url = URI(PluggyPlugin.ORIGIN + path)
        require(url.scheme == "https" && url.host == PluggyPlugin.HOST && url.userInfo == null && url.port == -1)
        val connection = url.toURL().openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        connection.requestMethod = method
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("Cache-Control", "no-store")
        if (snapshotVersion != null) connection.setRequestProperty("X-Katto-Snapshot", BankJson.timestamp(snapshotVersion))
        if (token != null) {
            require(token.matches(Regex("[A-Za-z0-9_-]{32,512}")))
            connection.setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            if (body != null) {
                val data = body.toString().toByteArray(Charsets.UTF_8)
                require(data.size <= 4096)
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setFixedLengthStreamingMode(data.size)
                connection.outputStream.use { it.write(data) }
            }
            val status = connection.responseCode
            if (status !in 200..299) throw OpenFinanceException(status, when(status) {
                401 -> "Entre com seu e-mail para autorizar este aparelho."
                403 -> "Esta conexão não está autorizada para este aparelho."
                404 -> "Esta conexão não está mais disponível. Atualize a lista."
                409 -> "A tentativa mudou ou ainda não pode ser concluída. Aguarde e tente novamente."
                410 -> "A autorização temporária expirou. Inicie uma nova tentativa."
                429 -> "Muitas tentativas. Aguarde um pouco e tente novamente."
                502, 503, 504 -> "O serviço está temporariamente indisponível. Tente novamente."
                else -> "Não foi possível concluir a operação. Tente novamente."
            })
            val declared = connection.contentLengthLong
            if (declared > MAX_RESPONSE_BYTES) throw OpenFinanceException(502, "A resposta bancária excedeu o limite. Tente novamente.")
            if (status == 204) return JSONObject()
            val bytes = connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while(true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_RESPONSE_BYTES) throw OpenFinanceException(502, "A resposta bancária excedeu o limite. Tente novamente.")
                    out.write(buffer, 0, count)
                }
                out.toByteArray()
            }
            val text = Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(bytes)).toString()
            return JSONObject(text)
        } finally { connection.disconnect() }
    }
    companion object { private const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024 }
}

/** Strict DTO decoding prevents float truncation, currency conversion and date shifts. */
object BankJson {
    const val MAX_MONEY = Finance.MAX_AMOUNT
    const val MAX_CONNECTIONS = 100
    const val MAX_ACCOUNTS = 100
    const val MAX_TRANSACTIONS = 50_000
    private val labelSeparators = Regex("[\\t\\r\\n]+")

    fun text(o: JSONObject, key: String, max: Int = 160): String =
        readText(o, key, max, allowLabelSeparators = false)

    private fun label(o: JSONObject, key: String, max: Int): String =
        readText(o, key, max, allowLabelSeparators = true).replace(labelSeparators, " ")

    private fun readText(o: JSONObject, key: String, max: Int, allowLabelSeparators: Boolean): String =
        (o.opt(key) as? String)?.also { value ->
            require(value.isNotBlank() && value.length <= max && value.none { character ->
                (character.code < 32 || character.code == 127) &&
                    !(allowLabelSeparators && character in "\t\r\n")
            }) { "Resposta bancária inválida." }
        } ?: throw IllegalArgumentException("Resposta bancária inválida.")
    fun optional(o: JSONObject, key: String, max: Int = 160): String? = if (!o.has(key) || o.isNull(key)) null else text(o,key,max)
    fun id(value: String): String = value.also { require(it.matches(Regex("[A-Za-z0-9_-]{1,160}"))) { "Identificador bancário inválido." } }
    fun timestamp(value: String): String = value.also { Instant.parse(it) }
    fun date(value: String): String = value.also { require(it.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}"))); LocalDate.parse(it) }
    fun currency(value: String): String = value.also { require(it.matches(Regex("[A-Z]{3}"))) }
    fun minor(o: JSONObject, key: String, positive: Boolean = false): Long {
        val v = o.opt(key)
        require(v is Number && v.toString().matches(Regex("-?[0-9]+"))) { "Valor bancário inválido." }
        return v.toString().toLong().also { require(it in (if(positive) 0 else -MAX_MONEY)..MAX_MONEY) { "Valor bancário inválido." } }
    }
    fun array(o: JSONObject, key: String, max: Int): List<JSONObject> {
        val array = o.getJSONArray(key)
        require(array.length() <= max) { "A quantidade de dados excedeu o limite de sincronização." }
        return (0 until array.length()).map { array.getJSONObject(it) }
    }
    fun connection(o: JSONObject) = BankConnection(id(text(o,"id")),text(o,"institutionName",160),text(o,"status",80),optional(o,"executionStatus",80),optional(o,"errorCode",100),optional(o,"lastUpdatedAt",80)?.let(::timestamp),optional(o,"dataUpdatedAt",80)?.let(::timestamp))
    fun account(o: JSONObject) = BankAccount(id(text(o,"id")),id(text(o,"connectionId")),label(o,"name",240),text(o,"type",20).also { require(it in setOf("BANK","CREDIT")) },optional(o,"subtype",80),currency(text(o,"currency",3)),minor(o,"balanceMinor"))
    fun transaction(o: JSONObject) = BankTransaction(id(text(o,"id")),id(text(o,"accountId")),label(o,"description",1024),minor(o,"amountMinor",true),text(o,"direction",10).also { require(it in setOf("DEBIT","CREDIT")) },text(o,"status",10).also { require(it in setOf("PENDING","POSTED")) },currency(text(o,"currency",3)),date(text(o,"occurredOn",10)),timestamp(text(o,"updatedAt",80)),optional(o,"categoryId",9)?.takeIf { it.matches(Regex("[0-9]{8,9}")) },optional(o,"category",120),optional(o,"operationType",80),o.optJSONObject("installments")?.let(::installments))
    private fun installments(o: JSONObject): BankInstallment {
        val total = (o.opt("total") as? Int)?.takeIf { it in 2..360 }
        val number = (o.opt("number") as? Int)?.takeIf { total != null && it in 1..total }
        val purchase = (o.opt("purchaseDate") as? String)?.let { runCatching { date(it) }.getOrNull() }
        val month = (o.opt("billMonth") as? String)?.takeIf { it.matches(Regex("[0-9]{4}-(0[1-9]|1[0-2])")) }
        return BankInstallment(number, total, purchase, month)
    }
    fun session(o: JSONObject) = DeviceSession(text(o,"accessToken",512).also { require(it.matches(Regex("[A-Za-z0-9_-]{32,512}"))) },id(text(o,"deviceId")),timestamp(text(o,"expiresAt",80)))
    fun connectionJson(v: BankConnection) = JSONObject().put("id",v.id).put("institutionName",v.institutionName).put("status",v.status).put("executionStatus",v.executionStatus ?: JSONObject.NULL).put("errorCode",v.errorCode ?: JSONObject.NULL).put("lastUpdatedAt",v.lastUpdatedAt ?: JSONObject.NULL).put("dataUpdatedAt",v.dataUpdatedAt ?: JSONObject.NULL)
    fun accountJson(v: BankAccount) = JSONObject().put("id",v.id).put("connectionId",v.connectionId).put("name",v.name).put("type",v.type).put("subtype",v.subtype ?: JSONObject.NULL).put("currency",v.currency).put("balanceMinor",v.balanceMinor)
    fun transactionJson(v: BankTransaction) = JSONObject().put("id",v.id).put("accountId",v.accountId).put("description",v.description).put("amountMinor",v.amountMinor).put("direction",v.direction).put("status",v.status).put("currency",v.currency).put("occurredOn",v.occurredOn).put("updatedAt",v.updatedAt).put("categoryId",v.categoryId ?: JSONObject.NULL).put("category",v.category ?: JSONObject.NULL).put("operationType",v.operationType ?: JSONObject.NULL)
        .put("installments",v.installments?.let {
            JSONObject().put("number",it.number).put("total",it.total).put("purchaseDate",it.purchaseDate).put("billMonth",it.billMonth)
        })
    fun validate(snapshot: BankSnapshot) {
        require(snapshot.connections.size <= MAX_CONNECTIONS && snapshot.accounts.size <= MAX_ACCOUNTS && snapshot.transactions.size <= MAX_TRANSACTIONS)
        require(snapshot.connections.distinctBy { it.id }.size == snapshot.connections.size)
        require(snapshot.accounts.distinctBy { it.id }.size == snapshot.accounts.size)
        require(snapshot.transactions.distinctBy { it.accountId to it.id }.size == snapshot.transactions.size)
        val connections = snapshot.connections.map { connection(connectionJson(it)).id }.toSet()
        val accounts = snapshot.accounts.map { account(accountJson(it)) }.associateBy { it.id }
        require(accounts.values.all { it.connectionId in connections })
        snapshot.transactions.forEach { transaction(transactionJson(it)); require(accounts.containsKey(it.accountId)) }
        snapshot.syncedAt?.let(::timestamp)
        snapshot.syncAttemptedAt?.let(::timestamp)
        val activeConnectionIds = snapshot.connections.filter { it.status != "DISCONNECT_PENDING" }.mapTo(HashSet()) { it.id }
        require(activeConnectionIds.containsAll(snapshot.failedConnectionIds))
    }
}

/** API capability belongs to the authorized installation, never to APK configuration. */
class PluggyPlugin(
    private val sessions: DeviceSessionStore,
    private val cache: OpenFinanceStore,
    private val transport: OpenFinanceTransport = HttpsOpenFinanceTransport(),
) : OpenFinancePlugin {
    constructor(context: Context) : this(EncryptedDeviceSessions(context), OpenFinanceStore(context))
    override val name = "Pluggy"
    override val configured get() = synchronized(authorizationLock) { sessions.read()?.let { runCatching { Instant.parse(it.expiresAt).isAfter(Instant.now()) }.getOrDefault(false) } == true }
    fun cached() = cache.read()
    fun pending() = synchronized(authorizationLock) { sessions.pending() }
    fun hasPendingLogin() = synchronized(authorizationLock) {
        sessions.pendingLogin()?.let { Instant.parse(it.expiresAt).isAfter(Instant.now()) } ?: false
    }
    suspend fun cancelLogin(id: String? = null): Unit = withContext(Dispatchers.IO) {
        synchronized(authorizationLock) {
            if (id == null || sessions.pendingLogin()?.id == id) invalidateLogin()
        }
    }

    private fun invalidateLogin() {
        sessions.savePendingLogin(null)
        ++authorizationGeneration
    }

    private fun session(): DeviceSession = synchronized(authorizationLock) {
        val current = sessions.read()
        if(current == null || !Instant.parse(current.expiresAt).isAfter(Instant.now())) {
            sessions.clearGrant()
            throw OpenFinanceException(401,"Autorize este aparelho para conectar uma instituição.")
        }
        current
    }
    private fun changed(): Nothing = throw OpenFinanceException(409,"A autorização do aparelho mudou. Tente novamente.")
    private fun <T> change(expected: DeviceSession, allowCleared: Boolean = false, action: () -> T): T = synchronized(authorizationLock) {
        val current = sessions.read()
        if(current?.accessToken != expected.accessToken && !(allowCleared && current == null)) changed()
        action()
    }
    private fun request(
        method: String,
        path: String,
        body: JSONObject? = null,
        expected: DeviceSession? = null,
        allowExpired: Boolean = false,
        snapshotVersion: String? = null,
    ): JSONObject {
        val session = if(expected == null) session() else change(expected) {
            if(!allowExpired && !Instant.parse(expected.expiresAt).isAfter(Instant.now())) {
                sessions.clearGrant()
                throw OpenFinanceException(401,"Autorize este aparelho para conectar uma instituição.")
            }
            expected
        }
        try { return transport.request(method, path, body, session.accessToken, snapshotVersion) }
        catch (error: OpenFinanceException) {
            if(error.status == 401) synchronized(authorizationLock) { if(sessions.read()?.accessToken == session.accessToken) sessions.clearGrant() }
            throw error
        }
    }
    internal suspend fun pair(code: String, deviceName: String) = withContext(Dispatchers.IO) {
        require(code.trim().length in 16..256) { "Informe o código de autorização do aparelho." }
        val generation = synchronized(authorizationLock) { sessions.savePendingLogin(null);++authorizationGeneration }
        val result = transport.request("POST","/api/devices/pair",JSONObject().put("code",code.trim()).put("deviceName",deviceName.take(80)),null)
        currentCoroutineContext().ensureActive()
        val session = BankJson.session(result)
        require(Instant.parse(session.expiresAt).isAfter(Instant.now()))
        synchronized(authorizationLock) {
            if (generation != authorizationGeneration) {
                changed()
            }
            // A newly authorized owner never sees a previous owner's local cache.
            cache.clear()
            sessions.save(session)
        }
    }
    suspend fun beginLogin(deviceName: String): LoginLaunch = withContext(Dispatchers.IO) {
        val proof = NativeLogin.proof()
        val generation = synchronized(authorizationLock) { sessions.savePendingLogin(null);++authorizationGeneration }
        val response = try {
            transport.request("POST","/api/auth/login-sessions",JSONObject().put("codeChallenge",proof.challenge).put("state",proof.state).put("deviceName",deviceName.take(80)),null)
        } catch (error: OpenFinanceException) {
            if (error.status == 503) throw OpenFinanceException(503,"O login por e-mail está indisponível. Tente novamente mais tarde. Seus lançamentos manuais continuam disponíveis.")
            throw error
        }
        currentCoroutineContext().ensureActive()
        val launch = LoginLaunch(BankJson.id(BankJson.text(response,"id")),BankJson.text(response,"url",2048),BankJson.timestamp(BankJson.text(response,"expiresAt",80)))
        require(NativeLogin.validUrl(launch.url,launch.id,proof.state) && Instant.parse(launch.expiresAt).isAfter(Instant.now())) { "Não foi possível preparar o login. Tente novamente." }
        synchronized(authorizationLock) {
            if (generation != authorizationGeneration) {
                changed()
            }
            sessions.savePendingLogin(PendingLogin(launch.id,proof.state,proof.verifier,launch.expiresAt))
        }
        launch
    }
    suspend fun finishLogin(callback: LoginCallback): Boolean = withContext(Dispatchers.IO) {
        val (pending, generation) = synchronized(authorizationLock) {
            val current = sessions.pendingLogin() ?: return@withContext false
            if (!NativeLogin.matches(callback, current) || exchangingLogin == current) return@withContext false
            if (!Instant.parse(current.expiresAt).isAfter(Instant.now())) {
                sessions.savePendingLogin(null)
                throw OpenFinanceException(410, "A tentativa de login expirou. Entre novamente com seu e-mail.")
            }
            exchangingLogin = current
            current to ++authorizationGeneration
        }
        try {
            val response = transport.request("POST", "/api/auth/login-sessions/exchange",
                JSONObject().put("id", pending.id).put("code", callback.code).put("codeVerifier", pending.verifier), null)
            currentCoroutineContext().ensureActive()
            val grant = BankJson.session(response)
            require(Instant.parse(grant.expiresAt).isAfter(Instant.now()))
            val coroutine = currentCoroutineContext()
            synchronized(authorizationLock) {
                coroutine.ensureActive()
                if (generation != authorizationGeneration || sessions.pendingLogin() != pending) {
                    changed()
                }
                cache.clear()
                sessions.save(grant)
            }
            true
        } catch (error: OpenFinanceException) {
            if (error.status in setOf(401, 409, 410)) synchronized(authorizationLock) {
                if (generation == authorizationGeneration && sessions.pendingLogin() == pending) sessions.savePendingLogin(null)
            }
            throw error
        } finally {
            synchronized(authorizationLock) { if (exchangingLogin == pending) exchangingLogin = null }
        }
    }
    suspend fun connections(): List<BankConnection> = withContext(Dispatchers.IO) {
        BankJson.array(request("GET","/api/open-finance/connections"),"connections",BankJson.MAX_CONNECTIONS).map(BankJson::connection)
    }
    override suspend fun createConnection(connectionId: String?): ConnectionLaunch = withContext(Dispatchers.IO) {
        val expected = session()
        val generation = synchronized(authorizationLock) { ++connectionGeneration }
        val body = JSONObject()
        if(connectionId != null) body.put("connectionId",BankJson.id(connectionId))
        val o = request("POST","/api/open-finance/connect-sessions",body,expected)
        currentCoroutineContext().ensureActive()
        val launch = ConnectionLaunch(BankJson.id(BankJson.text(o,"id")),BankJson.text(o,"url",2048),BankJson.timestamp(BankJson.text(o,"expiresAt",80)))
        require(validLaunchUrl(launch.url) && Instant.parse(launch.expiresAt).isAfter(Instant.now())) { "A sessão de conexão não é válida. Tente novamente." }
        change(expected) {
            if(generation != connectionGeneration) changed()
            sessions.savePending(PendingConnection(launch.id,launch.expiresAt))
        }
        launch
    }
    suspend fun connectionState(): ConnectionState? = withContext(Dispatchers.IO) {
        val expected = session()
        val pending = change(expected) { sessions.pending() } ?: return@withContext null
        if(!Instant.parse(pending.expiresAt).isAfter(Instant.now())) {
            currentCoroutineContext().ensureActive()
            change(expected) { if(sessions.pending()?.id == pending.id) sessions.savePending(null) }
            return@withContext ConnectionState(pending.id,"expired",null)
        }
        val o = request("GET","/api/open-finance/connect-sessions/${BankJson.id(pending.id)}",expected=expected)
        currentCoroutineContext().ensureActive()
        val id = BankJson.id(BankJson.text(o,"id")); require(id == pending.id)
        val state = BankJson.text(o,"state",20).also { require(it in setOf("pending","completed","cancelled","expired")) }
        val connection = BankJson.optional(o,"connectionId")?.let(BankJson::id)
        if(state != "pending") change(expected) { if(sessions.pending()?.id == pending.id) sessions.savePending(null) }
        ConnectionState(id,state,connection)
    }
    override suspend fun sync(): SyncResult = sync { }

    suspend fun sync(onPhase: suspend (BankSyncPhase) -> Unit): SyncResult = withContext(Dispatchers.IO) { syncMutex.withLock {
        val expected = session()
        onPhase(BankSyncPhase.CONNECTIONS)
        val connections = BankJson.array(request("GET","/api/open-finance/connections",expected=expected),"connections",BankJson.MAX_CONNECTIONS).map(BankJson::connection)
        require(connections.distinctBy { it.id }.size == connections.size)
        val previous = change(expected) { cache.read() }
        val previousConnections = previous.connections.associateBy { it.id }
        val previousAccounts = previous.accounts.groupBy { it.connectionId }
        val previousTransactions = previous.transactions.groupBy { it.accountId }
        val activeIds = connections.filter { it.status != "DISCONNECT_PENDING" }.mapTo(HashSet()) { it.id }
        val activeCachedAccounts = previous.accounts.filter { it.connectionId in activeIds }
        // Keep room for the verified copies of institutions that have yet to be refreshed.
        val reservedAccountIds = activeCachedAccounts.mapTo(HashSet()) { it.id }
        var transactionCount = activeCachedAccounts.sumOf { previousTransactions[it.id].orEmpty().size }

        onPhase(BankSyncPhase.TRANSACTIONS)
        val accounts = ArrayList<BankAccount>()
        val transactions = ArrayList<BankTransaction>()
        val failures = ArrayList<BankSyncFailure>()
        var firstFailure: Exception? = null
        var refreshed = 0
        var imported = 0
        val verifiedConnections = connections.map { connection ->
            if (connection.status == "DISCONNECT_PENDING") return@map connection.copy(dataUpdatedAt = null)
            currentCoroutineContext().ensureActive()
            val cachedAccounts = previousAccounts[connection.id].orEmpty()
            val cachedTransactions = cachedAccounts.flatMap { previousTransactions[it.id].orEmpty() }
            cachedAccounts.forEach { reservedAccountIds.remove(it.id) }
            transactionCount -= cachedTransactions.size
            val copy = try {
                fetchConnection(connection, expected, BankJson.MAX_ACCOUNTS - reservedAccountIds.size,
                    BankJson.MAX_TRANSACTIONS - transactionCount).also {
                    require(it.accounts.none { account -> account.id in reservedAccountIds }) {
                        "Uma conta bancária apareceu em mais de uma conexão."
                    }
                    refreshed++
                    imported += it.transactions.size
                }
            } catch (error: Exception) {
                if (error is CancellationException || error is OpenFinanceException && error.status == 401) throw error
                if (error !is OpenFinanceException && error !is IOException && error !is JSONException &&
                    error !is IllegalArgumentException && error !is DateTimeException
                ) throw error
                currentCoroutineContext().ensureActive()
                change(expected) { }
                if (firstFailure == null) firstFailure = error
                failures += BankSyncFailure(connection.id, connection.institutionName)
                ConnectionCopy(cachedAccounts, cachedTransactions, previousConnections[connection.id]?.dataUpdatedAt)
            }
            copy.accounts.forEach { reservedAccountIds.add(it.id) }
            transactionCount += copy.transactions.size
            accounts += copy.accounts
            transactions += copy.transactions
            connection.copy(dataUpdatedAt = copy.dataUpdatedAt)
        }
        val noDataRefreshed = refreshed == 0 && firstFailure != null
        // An authoritative disconnect still removes its local data when another bank is offline.
        val disconnected = previous.connections.any { it.status != "DISCONNECT_PENDING" && it.id !in activeIds }
        if (noDataRefreshed && !disconnected) throw requireNotNull(firstFailure)

        currentCoroutineContext().ensureActive()
        onPhase(BankSyncPhase.SAVING)
        currentCoroutineContext().ensureActive()
        val attemptedAt = Instant.now().toString()
        val snapshot = BankSnapshot(
            verifiedConnections, accounts, transactions,
            syncedAt = if (failures.isEmpty()) attemptedAt else previous.syncedAt,
            failedConnectionIds = failures.mapTo(LinkedHashSet()) { it.connectionId },
            syncAttemptedAt = attemptedAt,
        )
        change(expected) { cache.replace(snapshot) }
        if (noDataRefreshed) throw requireNotNull(firstFailure)
        SyncResult(imported, failedConnections = failures)
    } }

    private data class ConnectionCopy(
        val accounts: List<BankAccount>,
        val transactions: List<BankTransaction>,
        val dataUpdatedAt: String?,
    )

    private suspend fun fetchConnection(
        connection: BankConnection,
        expected: DeviceSession,
        maxAccounts: Int,
        maxTransactions: Int,
    ): ConnectionCopy {
        val accountsPath = "/api/open-finance/connections/${connection.id}/accounts"
        val accountResponse = request("GET", accountsPath, expected = expected)
        val snapshotVersion = BankJson.timestamp(BankJson.text(accountResponse, "snapshotVersion", 80))
        val accounts = BankJson.array(accountResponse, "accounts", maxAccounts).map(BankJson::account)
        require(accounts.all { it.connectionId == connection.id }) { "Conta bancária não corresponde à conexão." }
        require(accounts.distinctBy { it.id }.size == accounts.size) { "A conexão retornou contas repetidas." }
        val transactions = LinkedHashMap<Pair<String, String>, BankTransaction>()
        for (account in accounts) {
            var cursor: String? = null
            val seen = HashSet<String>()
            var pages = 0
            do {
                currentCoroutineContext().ensureActive()
                require(++pages <= 100) { "O histórico é muito grande para uma tentativa. A cópia anterior foi preservada." }
                val suffix = cursor?.let { "?cursor=" + URLEncoder.encode(it, "UTF-8") } ?: ""
                val page = request("GET", "$accountsPath/${account.id}/transactions$suffix",
                    expected = expected, snapshotVersion = snapshotVersion)
                val records = BankJson.array(page, "transactions", 1000).map(BankJson::transaction)
                require(records.all { it.accountId == account.id }) { "Lançamento bancário não corresponde à conta." }
                records.forEach { item ->
                    val key = item.accountId to item.id
                    val previous = transactions.put(key, item)
                    require(previous == null || previous == item) { "O histórico mudou durante a atualização. Tente novamente." }
                }
                require(transactions.size <= maxTransactions) { "O histórico excedeu o limite desta sincronização." }
                cursor = BankJson.optional(page, "nextCursor", 2048)
                if (cursor != null) require(seen.add(cursor)) { "A paginação bancária não avançou. Tente novamente." }
            } while (cursor != null)
        }
        return ConnectionCopy(accounts, transactions.values.toList(), snapshotVersion.takeIf { accounts.isNotEmpty() })
    }
    override suspend fun disconnect(connectionId: String) = withContext(Dispatchers.IO) { syncMutex.withLock {
        val expected = session()
        val id = BankJson.id(connectionId)
        request("DELETE","/api/open-finance/connections/$id",expected=expected)
        currentCoroutineContext().ensureActive()
        change(expected) { cache.removeConnection(id) }
    } }
    suspend fun revokeDevice() = withContext(Dispatchers.IO) {
        val expected = synchronized(authorizationLock) {
            invalidateLogin()
            sessions.read() ?: run {
                ++connectionGeneration
                sessions.clearGrant()
                cache.clear()
                return@withContext
            }
        }
        try { request("DELETE","/api/devices/current",expected=expected,allowExpired=true) }
        catch(error: OpenFinanceException) { if(error.status != 401) throw error }
        currentCoroutineContext().ensureActive()
        change(expected,allowCleared=true) { sessions.clearGrant();cache.clear() }
    }
    suspend fun clearLocal() = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        synchronized(authorizationLock) {
            invalidateLogin()
            ++connectionGeneration
            sessions.clearGrant();cache.clear()
        }
    }
    fun close() = cache.close()
    companion object {
        // Shared by screen instances so stale HTTP responses cannot replace a
        // newly paired identity or republish its predecessor's local snapshot.
        private val authorizationLock = Any()
        private val syncMutex = Mutex()
        private var authorizationGeneration = 0L
        private var exchangingLogin: PendingLogin? = null
        private var connectionGeneration = 0L
        const val HOST = "katto-pluggy-webhooks.katto-pluggy-cloud.workers.dev"
        const val ORIGIN = "https://$HOST"
        const val CONSUMER_PORTAL = "https://meu.pluggy.ai"
        fun validLaunchUrl(value: String): Boolean = runCatching {
            val url = URI(value)
            url.scheme == "https" && url.host == HOST && url.port in setOf(-1,443) && url.userInfo == null && url.rawPath == "/open-finance/connect" && url.rawQuery == null && url.rawFragment?.matches(Regex("ticket=[A-Za-z0-9_-]{43}")) == true
        }.getOrDefault(false)
    }
}
