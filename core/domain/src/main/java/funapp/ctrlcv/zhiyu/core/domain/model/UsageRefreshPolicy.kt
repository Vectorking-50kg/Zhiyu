package funapp.ctrlcv.zhiyu.core.domain.model

/** Foreground catch-up follows the chosen interval and never bypasses an account's Retry-After. */
fun shouldRefreshUsage(
    accounts: List<Account>, snapshots: List<UsageInfo>, now: Long, intervalMinutes: Long,
    allowTransientRetry: Boolean = false,
): Boolean {
    val byAccount = snapshots.associateBy { it.platform to it.accountId }
    return accounts.filter { it.monitoringEnabled }.any { account ->
        val info = byAccount[account.platform to account.id]
        val failure = info?.refreshFailure
        when {
            (failure?.retryAt ?: 0) > now -> false
            failure?.requiresLogin == true -> false
            allowTransientRetry && failure?.kind in setOf(UsageFailureKind.NETWORK, UsageFailureKind.SERVER) -> true
            failure != null -> now - failure.occurredAt >= 60_000
            info == null || info.updatedAt <= 0 || info.items.isEmpty() -> true
            info.updatedAt > now -> true
            else -> now - info.updatedAt >= intervalMinutes.coerceAtLeast(15) * 60_000
        }
    }
}
