package dev.katto.app

import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/** Best effort reads, never a promise that a bank or Android updates in real time. */
object BankSync {
    private const val WORK = "katto-bank-sync"
    private fun prefs(context: Context) = context.getSharedPreferences("bank-sync",Context.MODE_PRIVATE)
    fun enabled(context: Context) = prefs(context).getBoolean("enabled",true)
    fun configure(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("enabled",enabled).apply()
        if(enabled) schedule(context) else WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }
    fun schedule(context: Context) {
        if(!enabled(context)) return
        val request = PeriodicWorkRequestBuilder<BankSyncWorker>(1,TimeUnit.HOURS,15,TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK,ExistingPeriodicWorkPolicy.KEEP,request)
    }
}
class BankSyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context,parameters) {
    override suspend fun doWork(): Result {
        if(!BankSync.enabled(applicationContext)) return Result.success()
        val plugin = PluggyPlugin(applicationContext)
        return try {
            if (plugin.configured && plugin.sync().partial) Result.retry() else Result.success()
        } catch(cancelled: CancellationException) { throw cancelled }
        catch(error: OpenFinanceException) { if(error.status in setOf(401,403,404)) Result.success() else Result.retry() }
        catch(_: Exception) { Result.retry() }
        finally { plugin.close() }
    }
}
