package com.athathin.plandeck

import android.app.Application
import android.content.Context
import android.text.format.DateFormat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.athathin.plandeck.data.Changed
import com.athathin.plandeck.data.NotPairedException
import com.athathin.plandeck.data.PlanApi
import com.athathin.plandeck.data.Repo
import com.athathin.plandeck.data.Text
import java.io.IOException
import java.util.concurrent.TimeUnit

class PlanDeckApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Text.use24Hour = DateFormat.is24HourFormat(this)
        Alarms.createChannel(this)
        Extras.install(this)
        // every change of the plan: the widgets, the reminders, and (when the phone changed something) sending it to the PC
        Changed.listener = { context ->
            Widgets.draw(context)
            Alarms.check(context)
            if (Repo.get(context).pendingCount.value > 0) Background.sendSoon(context)
        }
        Background.schedule(this)
    }
}

/** Keeping in step with the PC while the app is closed: every 15 minutes or so on Wi-Fi, and soon after a change on the phone. */
object Background {
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    fun schedule(context: Context) {
        // no network needed: the worker also makes the weekly backup (it simply skips the PC when it can't reach it)
        val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("sync", ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun sendSoon(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>().setConstraints(online)
            .setInitialDelay(2, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork("send", ExistingWorkPolicy.REPLACE, request)
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = Repo.get(applicationContext)
        Backups.weekly(applicationContext)
        val pc = repo.pc ?: return Result.success()
        val api = PlanApi(pc) { hosts -> repo.pc?.let { if (it.fingerprint == pc.fingerprint) repo.pc = it.copy(hosts = hosts) } }
        return try {
            repo.syncOnce(api)
            Result.success()
        } catch (e: NotPairedException) {
            Result.success()   // the app says so when it is opened
        } catch (e: IOException) {
            // away from home: the changes wait; a one-off send tries again later, the periodic sync just waits for its turn
            if (repo.pendingCount.value > 0 && runAttemptCount < 8) Result.retry() else Result.success()
        }
    }
}
