package funapp.ctrlcv.zhiyu.core.data.notification

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import funapp.ctrlcv.zhiyu.core.data.R
import funapp.ctrlcv.zhiyu.core.domain.model.Account
import funapp.ctrlcv.zhiyu.core.domain.model.MAX_AGGREGATED_PROVIDERS
import funapp.ctrlcv.zhiyu.core.domain.model.PersistentNotificationMode
import funapp.ctrlcv.zhiyu.core.domain.model.UsageInfo
import funapp.ctrlcv.zhiyu.core.domain.model.primaryMetric
import funapp.ctrlcv.zhiyu.core.domain.model.primaryMetricText

/** A rendered notification, independent of storage and posting side effects. */
data class PersistentUsageNotification(val tag: String?, val id: Int, val notification: Notification)

class PersistentUsageNotificationRenderer(private val context: Context) {
    fun render(
        accounts: List<Account>, snapshots: List<UsageInfo>, isRefreshing: Boolean,
        refreshIntent: PendingIntent, contentIntent: PendingIntent?,
        mode: PersistentNotificationMode = PersistentNotificationMode.AGGREGATED,
    ): List<PersistentUsageNotification> {
        if (accounts.isEmpty()) return emptyList()
        val byAccount = snapshots.associateBy { it.platform to it.accountId }
        fun info(account: Account) = byAccount[account.platform to account.id]
        if (mode == PersistentNotificationMode.AGGREGATED &&
            accounts.map { it.platform }.distinct().size <= MAX_AGGREGATED_PROVIDERS) {
            val title = "AI 用量 / 余额"
            val builder = base(title, updatedAt(accounts.mapNotNull(::info)), contentIntent)
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomBigContentView(expanded(title, accounts, byAccount))
                .setContentText(accounts.joinToString(" · ") { "${name(it, accounts)} ${info(it)?.primaryMetricText() ?: "--"}" })
            refreshAction(builder, isRefreshing, refreshIntent)
            return listOf(PersistentUsageNotification(null, SUMMARY_ID, builder.build()))
        }

        return accounts.map { account ->
            val usage = info(account)
            val metric = usage?.primaryMetric()
            val title = name(account, accounts)
            val key = "${account.platform.key}/${account.id}"
            val builder = base(title, updatedAt(listOfNotNull(usage)), contentIntent)
                .setContentText(listOfNotNull(metric?.text ?: "--", metric?.label).joinToString(" · "))
                .setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomBigContentView(notificationBalanceRow(context, title, metric, metric?.label))
                // Give each entry its own key rather than building an app-wide summary group.
                .setGroup("$GROUP_KEY.$key")
            if (isRefreshing) builder.setSubText("正在刷新…")
            else builder.addAction(NotificationCompat.Action.Builder(0, "刷新全部", refreshIntent)
                .setShowsUserInterface(false).build())
            PersistentUsageNotification("$TAG_PREFIX$key", SUMMARY_ID, builder.build())
        }
    }

    private fun base(title: String, updatedAt: Long?, contentIntent: PendingIntent?): NotificationCompat.Builder =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_balance_notification).setContentTitle(title)
            .setOngoing(true).setOnlyAlertOnce(true).setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setShowWhen(updatedAt != null)
            .apply {
                updatedAt?.let { setWhen(it) }
                contentIntent?.let { setContentIntent(it) }
            }

    private fun refreshAction(builder: NotificationCompat.Builder, refreshing: Boolean, intent: PendingIntent) {
        if (refreshing) builder.setContentText("正在刷新…").setProgress(0, 0, true)
        else builder.addAction(NotificationCompat.Action.Builder(0, "刷新", intent).setShowsUserInterface(false).build())
    }

    private fun updatedAt(snapshots: List<UsageInfo>): Long? = snapshots
        .filter { it.items.isNotEmpty() && it.updatedAt > 0 }.maxOfOrNull { it.updatedAt }

    private fun name(account: Account, accounts: List<Account>): String =
        if (accounts.count { it.platform == account.platform } > 1) "${account.platform.displayName} · ${account.displayName}"
        else account.platform.displayName

    private fun expanded(
        title: String, accounts: List<Account>, byAccount: Map<Pair<funapp.ctrlcv.zhiyu.core.domain.model.Platform, String?>, UsageInfo>,
    ): RemoteViews = RemoteViews(context.packageName, R.layout.notification_balance_expanded).apply {
        setTextViewText(R.id.notif_header, title)
        removeAllViews(R.id.notif_rows)
        accounts.forEach { account ->
            val metric = byAccount[account.platform to account.id]?.primaryMetric()
            addView(R.id.notif_rows, notificationBalanceRow(context, name(account, accounts), metric, metric?.label))
        }
    }

    companion object {
        const val SUMMARY_ID = 1001
        const val TAG_PREFIX = "zhiyu.persistent."
        const val GROUP_KEY = "zhiyu.persistent.usage"
        const val CHANNEL_ID = "balance_persistent"
    }
}
