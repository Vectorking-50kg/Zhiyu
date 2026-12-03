package funapp.ctrlcv.zhiyu.core.data.worker

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import funapp.ctrlcv.zhiyu.core.data.notification.BalanceNotificationManager
import funapp.ctrlcv.zhiyu.core.domain.model.UsageFailureKind
import funapp.ctrlcv.zhiyu.core.domain.model.UsageInfo
import funapp.ctrlcv.zhiyu.core.domain.model.toUsageFailure
import funapp.ctrlcv.zhiyu.core.domain.usecase.UsageRepository
import funapp.ctrlcv.zhiyu.core.storage.AccountStore
import funapp.ctrlcv.zhiyu.core.storage.RefreshPreferences
import funapp.ctrlcv.zhiyu.core.storage.BackgroundRefreshStore
import funapp.ctrlcv.zhiyu.core.storage.BackgroundRefreshOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.util.concurrent.TimeUnit

@HiltWorker
class RefreshWorker @AssistedInject constructor(
    @Assisted ctx: Context,
    @Assisted params: WorkerParameters,
    private val repository: UsageRepository,
    private val accountStore: AccountStore,
    private val balanceNotifier: BalanceNotificationManager,
    private val backgroundRefresh: BackgroundRefreshStore,
) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result = coroutineScope {
        val startedAt = System.currentTimeMillis()
        val automatic = inputData.getString("refresh_trigger") == "periodic"
        if (automatic) backgroundRefresh.started(startedAt)
        fun finish(outcome: BackgroundRefreshOutcome, updated: Int = 0, total: Int = 0, dataAt: Long? = null) {
            if (automatic) backgroundRefresh.finished(outcome, updated, total, dataAt, System.currentTimeMillis())
        }
        try {
            val accounts = accountStore.getAllAccounts().filter { it.monitoringEnabled }
            if (accounts.isEmpty()) {
                finish(BackgroundRefreshOutcome.SKIPPED)
                refreshNotification()
                return@coroutineScope Result.success()
            }

            val results = accounts.map { account ->
                async { repository.getUsage(account.platform, account.id) }
            }.awaitAll()

            val fresh = results.mapNotNull { it.getOrNull() }.filter {
                it.refreshFailure == null && !it.stale && it.items.isNotEmpty() && it.updatedAt >= startedAt
            }
            val outcome = when (fresh.size) {
                accounts.size -> BackgroundRefreshOutcome.SUCCESS
                0 -> BackgroundRefreshOutcome.FAILED
                else -> BackgroundRefreshOutcome.PARTIAL
            }
            finish(outcome, fresh.size, accounts.size, fresh.maxOfOrNull { it.updatedAt })
            refreshNotification()

            if (shouldRetryRefresh(results, runAttemptCount)) Result.retry() else Result.success()
        } catch (cancelled: CancellationException) {
            finish(BackgroundRefreshOutcome.INTERRUPTED)
            throw cancelled
        } catch (_: Exception) {
            finish(BackgroundRefreshOutcome.FAILED)
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }

    private fun refreshNotification() {
        // A notification-permission change must not turn successful quota retrieval into a retry.
        try { balanceNotifier.refresh() } catch (_: SecurityException) { }
    }

    companion object {
        private const val WORK_NAME = "usage_refresh"
        private const val IMMEDIATE_WORK_NAME = "usage_refresh_now"

        fun schedule(ctx: Context) {
            val preferences = RefreshPreferences(ctx)
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(preferences.intervalMinutes, TimeUnit.MINUTES)
                .setInputData(Data.Builder().putString("refresh_trigger", "periodic").build())
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()

            val result = WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                WORK_NAME,
                refreshWorkPolicy(preferences.scheduleRevision),
                request
            ).result
            result.addListener({
                runCatching { result.get() }.onSuccess { preferences.scheduleRevision = 1 }
            }, ContextCompat.getMainExecutor(ctx))
        }

        fun refreshNow(ctx: Context) {
            val request = androidx.work.OneTimeWorkRequestBuilder<RefreshWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(IMMEDIATE_WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }

        fun observeSchedule(ctx: Context) = WorkManager.getInstance(ctx).getWorkInfosForUniqueWorkFlow(WORK_NAME)
    }
}

/** Once per policy upgrade, discard the old unlimited retry chain; normal launches keep its clock. */
internal fun refreshWorkPolicy(revision: Int): ExistingPeriodicWorkPolicy =
    if (revision < 1) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.UPDATE

/** Retry transient outages, but leave login, permission and Retry-After handling to the next trigger. */
internal fun shouldRetryRefresh(results: List<kotlin.Result<UsageInfo>>, runAttemptCount: Int = 0): Boolean {
    var transientFailure = false
    results.forEach { result ->
        val failure = result.exceptionOrNull()?.toUsageFailure() ?: result.getOrNull()?.refreshFailure
        if (failure?.kind == UsageFailureKind.NETWORK || failure?.kind == UsageFailureKind.SERVER) transientFailure = true
    }
    // After two short retries, return to the selected periodic interval instead of backing off
    // exponentially for hours. Cached failure metadata remains available to the UI.
    return transientFailure && runAttemptCount < 2
}
