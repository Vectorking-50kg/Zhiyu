package funapp.ctrlcv.zhiyu.core.storage

import android.content.Context
import android.content.SharedPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RefreshPreferences internal constructor(private val prefs: SharedPreferences) {
    @Inject constructor(@ApplicationContext context: Context) : this(
        context.getSharedPreferences("refresh_preferences", Context.MODE_PRIVATE),
    )

    var scheduleRevision: Int
        get() = prefs.all["schedule_revision"] as? Int ?: 0
        set(value) { prefs.edit().putInt("schedule_revision", value).apply() }
    var intervalMinutes: Long
        get() = prefs.getLong("interval_minutes", 15L).takeIf { it in setOf(15L, 30L, 60L) } ?: 15L
        set(value) {
            require(value in setOf(15L, 30L, 60L))
            prefs.edit().putLong("interval_minutes", value).apply()
        }
}
