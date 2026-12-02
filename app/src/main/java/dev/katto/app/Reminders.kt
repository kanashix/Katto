package dev.katto.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.TimeUnit

object Reminders {
    private const val WORK = "katto-due-reminders"
    internal const val CHANNEL = "due-dates"
    private fun preferences(context: Context) = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    fun enabled(context: Context): Boolean = preferences(context).getBoolean("enabled", false)
    fun configure(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean("enabled", enabled).apply()
        if (enabled) schedule(context) else cancel(context)
    }
    fun schedule(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Vencimentos", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Lembretes de despesas e faturas próximas do vencimento"
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        })
        val request = PeriodicWorkRequestBuilder<DueReminderWorker>(1, TimeUnit.DAYS, 6, TimeUnit.HOURS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }
    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
        NotificationManagerCompat.from(context).cancel(1001)
    }
}

internal fun hasDueReminder(
    store: FinanceStore,
    today: LocalDate,
    bankState: () -> OpenFinanceStore.LedgerState? = { null },
): Boolean {
    val horizon = today.plusDays(3)
    for (month in setOf(YearMonth.from(today), YearMonth.from(horizon))) {
        try {
            store.generateMonth(month)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IllegalArgumentException) {
            // A regra inválida ou a lacuna de recorrência não bloqueia compromissos existentes.
        }
    }
    val manual = store.read()
    val bank = bankState()
    val entries = if (bank == null) manual.entries else
        BankLedgerIntegration.combine(manual, bank.bank, bank.overrides, bank.links, bank.dismissed).entries
    return entries.any { it.kind == "expense" && it.cardId.isEmpty() && it.bankAccountId.isEmpty() &&
        !it.paid && !LocalDate.parse(it.date).isAfter(horizon) } ||
        Finance.outstandingBills(entries, horizon).isNotEmpty()
}

/** Execução flexível; Android pode adiar por bateria/Doze. Nunca promete horário exato. */
class DueReminderWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        if (!Reminders.enabled(applicationContext)) return@withContext Result.success()
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return@withContext Result.success()
        if (!NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) return@withContext Result.success()
        val today = LocalDate.now()
        try {
            val pending = FinanceStore(applicationContext).use { store ->
                hasDueReminder(store, today) {
                    try {
                        OpenFinanceStore(applicationContext).use { it.ledgerState() }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: android.database.sqlite.SQLiteException) {
                        null
                    }
                }
            }
            currentCoroutineContext().ensureActive()
            if (!Reminders.enabled(applicationContext)) return@withContext Result.success()
            if (pending) {
                val intent = applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName) ?: Intent()
                val action = PendingIntent.getActivity(applicationContext, 1001, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                val notification = NotificationCompat.Builder(applicationContext, Reminders.CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("Confira seus vencimentos")
                    .setContentText("Há compromissos vencidos ou próximos. Abra o calendário do Katto.")
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(NotificationCompat.Builder(applicationContext, Reminders.CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Katto").setContentText("Você tem um lembrete.").build())
                    .setContentIntent(action).setAutoCancel(true).build()
                NotificationManagerCompat.from(applicationContext).notify(1001, notification)
            } else NotificationManagerCompat.from(applicationContext).cancel(1001)
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Não registrar dados financeiros nem o conteúdo do banco em logs.
            Result.retry()
        }
    }
}
