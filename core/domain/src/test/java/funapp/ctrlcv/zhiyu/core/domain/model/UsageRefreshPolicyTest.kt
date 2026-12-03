package funapp.ctrlcv.zhiyu.core.domain.model

import org.junit.Assert.*
import org.junit.Test

class UsageRefreshPolicyTest {
    private val now = 1_800_000_000_000L
    private val account = Account("one", Platform.CLAUDE, "One")
    private fun snapshot(ageMinutes: Long = 1) = UsageInfo(account.platform, listOf(UsageItem("周", 35f)),
        accountId = account.id, updatedAt = now - ageMinutes * 60_000)
    private fun due(usage: UsageInfo?, interval: Long = 15, enabled: Boolean = true) = shouldRefreshUsage(
        listOf(account.copy(monitoringEnabled = enabled)), listOfNotNull(usage), now, interval)

    @Test fun oldDataIsRefreshedWhenReturningToTheForeground() {
        assertTrue(due(snapshot(120)))
        assertTrue(due(snapshot(15)))
        assertFalse(due(snapshot(14)))
    }

    @Test fun chosenSixtyMinuteIntervalIsRespectedEvenIfTheCacheIsMarkedStale() {
        assertFalse(due(snapshot(35).copy(stale = true), interval = 60))
        assertTrue(due(snapshot(60), interval = 60))
    }

    @Test fun aFreshAccountDoesNotHideAnotherAccountsOverdueData() {
        val second = account.copy(id = "two")
        assertTrue(shouldRefreshUsage(listOf(account, second), listOf(snapshot(), snapshot(120).copy(accountId = "two")), now, 15))
    }

    @Test fun pausedAndMissingAccountsDoNotCauseUnnecessaryRequests() {
        assertFalse(due(snapshot(120), enabled = false))
        assertFalse(shouldRefreshUsage(emptyList(), emptyList(), now, 15))
        assertTrue(due(null))
    }

    @Test fun clockRollbackAndFirstFetchAreRecovered() {
        assertTrue(due(snapshot().copy(updatedAt = now + 60_000)))
        assertTrue(due(snapshot().copy(updatedAt = 0, items = emptyList())))
    }

    @Test fun authenticationAndServerRetryTimesAreNotBypassed() {
        assertFalse(due(snapshot(120).copy(refreshFailure = UsageFailure(UsageFailureKind.AUTH_REQUIRED))))
        assertFalse(due(snapshot(120).copy(refreshFailure = UsageFailure(UsageFailureKind.RATE_LIMITED, retryAt = now + 60_000))))
        assertTrue(due(snapshot(120).copy(refreshFailure = UsageFailure(UsageFailureKind.RATE_LIMITED,
            retryAt = now - 1, occurredAt = now - 60_000))))
    }

    @Test fun transientFailuresHaveAShortRetryGapInsteadOfARequestOnEveryResume() {
        assertFalse(due(snapshot().copy(refreshFailure = UsageFailure(UsageFailureKind.NETWORK, occurredAt = now - 1000))))
        assertTrue(due(snapshot().copy(refreshFailure = UsageFailure(UsageFailureKind.NETWORK, occurredAt = now - 60_000))))
    }

    @Test fun foregroundReentryCanRecoverFromARecentBackgroundNetworkRestriction() {
        val recentFailure = snapshot().copy(refreshFailure = UsageFailure(UsageFailureKind.NETWORK, occurredAt = now - 1000))
        assertTrue(shouldRefreshUsage(listOf(account), listOf(recentFailure), now, 15, allowTransientRetry = true))
        val limited = recentFailure.copy(refreshFailure = UsageFailure(UsageFailureKind.RATE_LIMITED, retryAt = now + 60_000))
        assertFalse(shouldRefreshUsage(listOf(account), listOf(limited), now, 15, allowTransientRetry = true))
    }
}
