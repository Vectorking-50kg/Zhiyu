package funapp.ctrlcv.zhiyu.core.storage

import org.junit.Assert.*
import org.junit.Test

class RefreshPreferencesTest {
    @Test fun updatingSchedulingPolicyPreservesTheUsersChosenInterval() {
        val prefs = MemoryPreferences(mapOf("interval_minutes" to 60L))
        val settings = RefreshPreferences(prefs)
        assertEquals(0, settings.scheduleRevision)
        settings.scheduleRevision = 1
        assertEquals(60L, settings.intervalMinutes)
        assertEquals(1, RefreshPreferences(prefs).scheduleRevision)
    }

    @Test fun changingTheIntervalDoesNotRestartSchedulingMigrationOnEveryLaunch() {
        val settings = RefreshPreferences(MemoryPreferences())
        settings.scheduleRevision = 1
        settings.intervalMinutes = 30
        assertEquals(1, settings.scheduleRevision)
        assertEquals(30L, settings.intervalMinutes)
    }
}
