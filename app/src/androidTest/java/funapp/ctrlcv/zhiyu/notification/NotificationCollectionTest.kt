package funapp.ctrlcv.zhiyu.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import funapp.ctrlcv.zhiyu.core.data.notification.NotificationRefreshReceiver
import funapp.ctrlcv.zhiyu.core.data.notification.PersistentUsageNotificationRenderer
import funapp.ctrlcv.zhiyu.core.domain.model.Account
import funapp.ctrlcv.zhiyu.core.domain.model.Platform
import funapp.ctrlcv.zhiyu.core.domain.model.PersistentNotificationMode
import funapp.ctrlcv.zhiyu.core.domain.model.UsageFailure
import funapp.ctrlcv.zhiyu.core.domain.model.UsageFailureKind
import funapp.ctrlcv.zhiyu.core.domain.model.UsageInfo
import funapp.ctrlcv.zhiyu.core.domain.model.UsageItem
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationCollectionTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val timestamp = System.currentTimeMillis() - 3_600_000L
    private fun fixture(count: Int) = Platform.displayOrder.take(count).mapIndexed { index, platform ->
        Account("notification-test-$index", platform, platform.displayName, pinned = true)
    }
    private fun snapshots(accounts: List<Account>) = accounts.map { account ->
        UsageInfo(account.platform, listOf(UsageItem("周限额", 35f)), accountId = account.id,
            updatedAt = timestamp, stale = true,
            refreshFailure = UsageFailure(UsageFailureKind.NETWORK))
    }
    private fun render(accounts: List<Account>, mode: PersistentNotificationMode = PersistentNotificationMode.AGGREGATED) = PersistentUsageNotificationRenderer(context).render(
        accounts, snapshots(accounts), false,
        PendingIntent.getBroadcast(context, 9903, Intent(context, NotificationRefreshReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE), null, mode,
    )

    @Test fun fivePinnedAccountsRemainIndividuallyAccessibleInsteadOfClippingOneTallView() {
        val accounts = fixture(5)
        val rendered = render(accounts)
        val children = rendered.filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
        assertEquals("Every pinned account needs a complete system notification entry", accounts.size, children.size)
        for (account in accounts) assertTrue(children.any { it.tag?.contains(account.id) == true })
        assertEquals(accounts.size, rendered.size)
        assertEquals(accounts.size, rendered.map { it.notification.group }.distinct().size)
    }

    @Test fun elevenAccountsAreNotLostWhenSystemGroupsHaveLimitedVisibleChildren() {
        val accounts = fixture(11)
        val rendered = render(accounts)
        val children = rendered.filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
        assertEquals(accounts.size, children.size)
        assertEquals(children.size, children.map { it.tag to it.id }.distinct().size)
        assertEquals(accounts.size, rendered.size)
        assertEquals(accounts.size, children.map { it.notification.group }.distinct().size)
    }

    @Test fun fourProvidersUseTheOriginalSingleNotificationWithFourColoredProgressRows() {
        val accounts = fixture(4)
        val rendered = render(accounts)
        assertEquals(1, rendered.size)
        assertNull(rendered.single().tag)
        instrumentation.runOnMainSync {
            val root = rendered.single().notification.bigContentView.apply(context, FrameLayout(context))
            val rows = root.findViewById<ViewGroup>(funapp.ctrlcv.zhiyu.core.data.R.id.notif_rows)
            assertEquals(4, rows.childCount)
            accounts.forEachIndexed { index, account ->
                val row = rows.getChildAt(index)
                assertEquals(account.platform.displayName,
                    row.findViewById<TextView>(funapp.ctrlcv.zhiyu.core.data.R.id.platform_name).text.toString())
                assertEquals(View.VISIBLE, row.findViewById<View>(funapp.ctrlcv.zhiyu.core.data.R.id.platform_bar).visibility)
            }
        }
    }

    @Test fun choosingIndividualModeWithOnlyTwoAccountsStillCreatesSeparateNotifications() {
        val rendered = render(fixture(2), PersistentNotificationMode.INDIVIDUAL)
        assertEquals(2, rendered.size)
        assertTrue(rendered.none { it.tag == null || it.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 })
    }

    @Test fun nativeGroupRowsKeepNumbersAndManualRefreshWhenTheSystemCollapsesChildren() {
        render(fixture(5)).filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }.forEach { entry ->
            val n = entry.notification
            assertTrue(n.extras.getCharSequence(Notification.EXTRA_TEXT).toString().startsWith("35%"))
            assertEquals(0, n.extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0))
            assertTrue(n.actions.any { it.title.toString() == "刷新全部" })
        }
    }

    @Test fun timestampsRemainTruthfulWithoutCacheOrRefreshFailureParagraphs() {
        instrumentation.runOnMainSync {
            for (entry in render(fixture(2))) {
                val n = entry.notification
                assertEquals(timestamp, n.`when`)
                val text = listOfNotNull(n.extras.getCharSequence(Notification.EXTRA_TITLE),
                    n.extras.getCharSequence(Notification.EXTRA_TEXT)).joinToString(" ")
                assertFalse(text.contains("缓存"))
                n.bigContentView?.apply(context, FrameLayout(context))?.let { root ->
                    val labels = mutableListOf<String>()
                    fun collect(v: View) {
                        if (v is TextView) labels += v.text.toString()
                        if (v is ViewGroup) for (i in 0 until v.childCount) collect(v.getChildAt(i))
                    }
                    collect(root)
                    assertFalse(labels.joinToString().contains("缓存"))
                    assertFalse(labels.joinToString().contains("网络连接失败"))
                }
            }
        }
    }

    @Test fun systemShadeReceivesIndependentEntriesWithoutAnAppWideSummary() {
        val manager = context.getSystemService(NotificationManager::class.java)
        val granted = Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        assumeTrue("Grant POST_NOTIFICATIONS before running the system-shade test", granted)
        val keepPreview = InstrumentationRegistry.getArguments().getString("keepNotificationPreview") == "true"
        val count = InstrumentationRegistry.getArguments().getString("notificationPreviewCount")?.toIntOrNull() ?: 5
        val channel = "notification_collection_preview"
        val mode = if (InstrumentationRegistry.getArguments().getString("notificationPreviewMode") == "aggregated")
            PersistentNotificationMode.AGGREGATED else PersistentNotificationMode.INDIVIDUAL
        val specs = render(fixture(count), mode)
        try {
            manager.activeNotifications.filter { it.tag?.startsWith("qa.persistent.") == true }.forEach { manager.cancel(it.tag, it.id) }
            manager.createNotificationChannel(NotificationChannel(channel, "通知展示验证", NotificationManager.IMPORTANCE_LOW))
            specs.forEachIndexed { index, entry ->
                val n = Notification.Builder.recoverBuilder(context, entry.notification)
                    .setChannelId(channel).setGroup(entry.notification.group?.let { "qa.$it" }).build()
                manager.notify("qa.persistent.$index", 9905 + index, n)
            }
            val deadline = SystemClock.uptimeMillis() + 5000
            while (manager.activeNotifications.count { it.tag?.startsWith("qa.persistent.") == true } < specs.size && SystemClock.uptimeMillis() < deadline) {
                SystemClock.sleep(25)
            }
            assertEquals(specs.size, manager.activeNotifications.count { it.tag?.startsWith("qa.persistent.") == true })
            if (mode == PersistentNotificationMode.INDIVIDUAL) {
                val posted = manager.activeNotifications.filter { it.tag?.startsWith("qa.persistent.") == true }
                assertEquals(posted.size, posted.map { it.groupKey }.distinct().size)
                assertTrue(posted.none { it.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0 })
            }
        } finally {
            if (!keepPreview) {
                manager.activeNotifications.filter { it.tag?.startsWith("qa.persistent.") == true }.forEach { manager.cancel(it.tag, it.id) }
                manager.deleteNotificationChannel(channel)
            }
        }
    }
}
