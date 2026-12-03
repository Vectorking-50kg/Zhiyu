package funapp.ctrlcv.zhiyu.core.data.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import funapp.ctrlcv.zhiyu.core.data.R
import funapp.ctrlcv.zhiyu.core.data.cache.UsageCache
import funapp.ctrlcv.zhiyu.core.domain.model.Platform
import funapp.ctrlcv.zhiyu.core.domain.model.UsageInfo
import funapp.ctrlcv.zhiyu.core.domain.model.Account
import funapp.ctrlcv.zhiyu.core.storage.AccountStore
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 维护状态栏常驻的「余额 / 用量」通知。
 *
 * 通知内容来自 [UsageCache]，由 RefreshWorker 在每次刷新后、以及 App 启动时调用 [refresh]
 * 重建。低优先级静默渠道 + setOngoing(true) 实现常驻且不可滑动清除。
 */
@Singleton
class BalanceNotificationManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val cache: UsageCache,
    private val prefs: NotificationPreferences,
    private val accountStore: AccountStore,
) {
    private val notificationManager = NotificationManagerCompat.from(context)

    @Volatile
    private var isRefreshing = false

    /**
     * 根据当前偏好与缓存重建常驻通知。
     * 总开关关闭、未选中任何平台、或无通知权限时取消通知。
     */
    fun refresh() {
        isRefreshing = false
        val pinned = pinnedAccounts()
        if (!prefs.notificationsEnabled || !prefs.persistentEnabled || pinned.isEmpty() || !notificationManager.areNotificationsEnabled()) {
            cancel()
            return
        }
        ensureChannel()
        val infos = pinned.mapNotNull { cache.get(it.platform, it.id) }
        publish(pinned, infos)
    }

    /** 立即将通知切换到「刷新中」状态并显示旋转动画，由 [NotificationRefreshReceiver] 调用。 */
    fun showRefreshing() {
        isRefreshing = true
        val pinned = pinnedAccounts()
        if (!prefs.notificationsEnabled || !prefs.persistentEnabled || pinned.isEmpty() || !notificationManager.areNotificationsEnabled()) return
        ensureChannel()
        val infos = pinned.mapNotNull { cache.get(it.platform, it.id) }
        publish(pinned, infos)
    }

    fun cancel() {
        notificationManager.cancel(NOTIFICATION_ID)
        context.getSystemService(NotificationManager::class.java).activeNotifications
            .filter { it.tag?.startsWith(PersistentUsageNotificationRenderer.TAG_PREFIX) == true }
            .forEach { notificationManager.cancel(it.tag, it.id) }
    }

    private fun pinnedAccounts(): List<Account> {
        val legacy = prefs.pinnedPlatforms()
        return accountStore.getAllAccounts().filter { it.pinned ?: (it.platform in legacy) }
    }

    private fun publish(pinned: List<Account>, infos: List<UsageInfo>) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            cancel()
            return
        }
        val rendered = PersistentUsageNotificationRenderer(context).render(
            pinned, infos, isRefreshing, refreshPendingIntent(), launchIntent(),
            prefs.modeFor(pinned.map { it.platform }))
        val desired = rendered.map { it.tag to it.id }.toSet()
        context.getSystemService(NotificationManager::class.java).activeNotifications
            .filter { (it.tag == null && it.id == NOTIFICATION_ID) ||
                it.tag?.startsWith(PersistentUsageNotificationRenderer.TAG_PREFIX) == true }
            .filter { (it.tag to it.id) !in desired }
            .forEach { notificationManager.cancel(it.tag, it.id) }
        try {
            for (entry in rendered) notificationManager.notify(entry.tag, entry.id, entry.notification)
        } catch (_: SecurityException) {
            // Permission can be revoked between the check and the batch of posts.
            cancel()
        }
    }

    private fun refreshPendingIntent(): PendingIntent {
        val intent = Intent(context, NotificationRefreshReceiver::class.java).apply {
            action = ACTION_REFRESH_NOTIFICATION
        }
        return PendingIntent.getBroadcast(
            context,
            1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun launchIntent(): PendingIntent? {
        val intent = context.packageManager
            .getLaunchIntentForPackage(context.packageName) ?: return null
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "常驻通知",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "在状态栏常驻显示所选平台的用量与余额"
            setShowBadge(false)
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "balance_persistent"
        const val ACTION_REFRESH_NOTIFICATION = "funapp.ctrlcv.zhiyu.ACTION_REFRESH_NOTIFICATION"
        private const val NOTIFICATION_ID = 1001

    }
}
