package funapp.ctrlcv.zhiyu.core.storage

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

enum class BackgroundRefreshOutcome { NEVER, RUNNING, SUCCESS, PARTIAL, FAILED, SKIPPED, INTERRUPTED }

/** Execution metadata only; no provider identity, credentials, response bodies or exception text. */
data class BackgroundRefreshSnapshot(
    val startedAt: Long = 0,
    val finishedAt: Long = 0,
    val dataUpdatedAt: Long = 0,
    val outcome: BackgroundRefreshOutcome = BackgroundRefreshOutcome.NEVER,
    val updatedAccounts: Int = 0,
    val totalAccounts: Int = 0,
)

@Singleton
class BackgroundRefreshStore internal constructor(private val prefs: SharedPreferences) {
    @Inject constructor(@ApplicationContext context: Context) : this(
        context.getSharedPreferences("background_refresh_runs", Context.MODE_PRIVATE),
    )

    fun read(): BackgroundRefreshSnapshot {
        val values = prefs.all
        return BackgroundRefreshSnapshot(
            startedAt = values["started_at"] as? Long ?: 0,
            finishedAt = values["finished_at"] as? Long ?: 0,
            dataUpdatedAt = values["data_updated_at"] as? Long ?: 0,
            outcome = BackgroundRefreshOutcome.entries.firstOrNull { it.name == values["outcome"] }
                ?: BackgroundRefreshOutcome.NEVER,
            updatedAccounts = values["updated_accounts"] as? Int ?: 0,
            totalAccounts = values["total_accounts"] as? Int ?: 0,
        )
    }

    fun started(at: Long) {
        prefs.edit().putLong("started_at", at).putString("outcome", BackgroundRefreshOutcome.RUNNING.name)
            .putInt("updated_accounts", 0).putInt("total_accounts", 0).commit()
    }

    fun finished(outcome: BackgroundRefreshOutcome, updated: Int, total: Int, dataUpdatedAt: Long?, at: Long) {
        prefs.edit().putLong("finished_at", at).putString("outcome", outcome.name)
            .putInt("updated_accounts", updated).putInt("total_accounts", total)
            .apply { dataUpdatedAt?.takeIf { it > 0 }?.let { putLong("data_updated_at", it) } }.commit()
    }

    val changes = callbackFlow {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(read()) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        trySend(read())
        awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }.buffer(Channel.CONFLATED).distinctUntilChanged()
}
