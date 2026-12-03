package funapp.ctrlcv.zhiyu.core.storage

import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class BackgroundRefreshStoreTest {
    @Test fun emptyHistoryDoesNotInventASuccessfulBackgroundRun() {
        assertEquals(BackgroundRefreshSnapshot(), BackgroundRefreshStore(MemoryPreferences()).read())
    }

    @Test fun failedOrInterruptedAttemptsNeverAdvanceTheLastSuccessfulDataTime() {
        val prefs = MemoryPreferences()
        val store = BackgroundRefreshStore(prefs)
        store.started(1000)
        store.finished(BackgroundRefreshOutcome.SUCCESS, 5, 5, 2000, 2100)
        store.started(3000)
        assertEquals(BackgroundRefreshOutcome.RUNNING, store.read().outcome)
        assertEquals(2000L, store.read().dataUpdatedAt)
        store.finished(BackgroundRefreshOutcome.FAILED, 0, 5, null, 4000)
        assertEquals(2000L, store.read().dataUpdatedAt)
        store.started(5000)
        store.finished(BackgroundRefreshOutcome.INTERRUPTED, 0, 0, null, 6000)
        val reopened = BackgroundRefreshStore(prefs).read()
        assertEquals(5000L, reopened.startedAt)
        assertEquals(6000L, reopened.finishedAt)
        assertEquals(2000L, reopened.dataUpdatedAt)
        assertEquals(BackgroundRefreshOutcome.INTERRUPTED, reopened.outcome)
    }

    @Test fun partialRunsRetainTheNumberOfAccountsActuallyUpdated() {
        val store = BackgroundRefreshStore(MemoryPreferences())
        store.started(1000)
        store.finished(BackgroundRefreshOutcome.PARTIAL, 2, 5, 1500, 1800)
        assertEquals(2, store.read().updatedAccounts)
        assertEquals(5, store.read().totalAccounts)
        assertEquals(1500L, store.read().dataUpdatedAt)
    }

    @Test fun unknownOrCorruptFieldsRemainReadable() {
        val store = BackgroundRefreshStore(MemoryPreferences(mapOf("outcome" to "UNKNOWN", "started_at" to "bad")))
        assertEquals(BackgroundRefreshOutcome.NEVER, store.read().outcome)
        assertEquals(0L, store.read().startedAt)
    }

    @Test fun settingsObserveDurableChangesAndReleaseTheirListener() = runBlocking {
        val prefs = MemoryPreferences()
        val store = BackgroundRefreshStore(prefs)
        val updates = store.changes.produceIn(this)
        try {
            assertEquals(BackgroundRefreshOutcome.NEVER, withTimeout(1000) { updates.receive() }.outcome)
            store.started(1000)
            assertEquals(BackgroundRefreshOutcome.RUNNING, withTimeout(1000) { updates.receive() }.outcome)
            store.finished(BackgroundRefreshOutcome.SUCCESS, 1, 1, 1500, 1800)
            assertEquals(store.read(), withTimeout(1000) { updates.receive() })
        } finally { updates.cancel() }
        yield()
        assertEquals(0, prefs.listenerCount)
    }
}
