package dev.katto.app

/** Ponto de extensão. Nenhuma credencial Pluggy deve ser incorporada ao APK. */
interface OpenFinancePlugin {
    val name: String
    val configured: Boolean
    suspend fun createConnection(): ConnectionLaunch
    suspend fun sync(): SyncResult
    suspend fun disconnect(connectionId: String)
}

data class ConnectionLaunch(val url: String, val expiresAt: String)
data class SyncResult(val imported: Int, val skipped: Int, val cursor: String?)

/** Estado explícito, sem sincronização simulada ou alteração do banco. */
class PluggyPlugin : OpenFinancePlugin {
    override val name = "Pluggy"
    override val configured = false
    override suspend fun createConnection(): ConnectionLaunch = throw IllegalStateException(MESSAGE)
    override suspend fun sync(): SyncResult = throw IllegalStateException(MESSAGE)
    override suspend fun disconnect(connectionId: String): Unit = throw IllegalStateException(MESSAGE)
    companion object {
        const val MESSAGE = "Configure o backend autenticado da Pluggy para conectar uma instituição. Credenciais nunca ficam no aplicativo."
        const val CONSUMER_PORTAL = "https://meu.pluggy.ai"
    }
}
