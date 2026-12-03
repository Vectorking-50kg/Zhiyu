package funapp.ctrlcv.zhiyu.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.google.gson.Gson
import funapp.ctrlcv.zhiyu.core.data.cache.UsageCache
import funapp.ctrlcv.zhiyu.core.data.notification.BalanceNotificationManager
import funapp.ctrlcv.zhiyu.core.data.notification.NotificationPreferences
import funapp.ctrlcv.zhiyu.core.data.notification.PersistentUsageNotificationRenderer
import funapp.ctrlcv.zhiyu.core.domain.model.Account
import funapp.ctrlcv.zhiyu.core.domain.model.PersistentNotificationMode
import funapp.ctrlcv.zhiyu.core.domain.model.Platform
import funapp.ctrlcv.zhiyu.core.network.api.UsageApiService
import funapp.ctrlcv.zhiyu.core.network.interceptor.SessionEventBus
import funapp.ctrlcv.zhiyu.core.storage.*
import funapp.ctrlcv.zhiyu.core.ui.theme.ZhiyuTheme
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class MonitorNotificationModeTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val models = ViewModelStore()
    private val files = mutableSetOf<String>()
    private lateinit var context: Context
    private lateinit var accounts: AccountStore
    private lateinit var preferences: NotificationPreferences
    private lateinit var notifier: BalanceNotificationManager
    private lateinit var vm: MonitorViewModel
    private var originalAccounts = emptySet<Pair<Platform, String>>()
    private var postedFixtures = false
    private val providers = Platform.displayOrder.take(5)

    @Before fun setUp() {
        val base = compose.activity.applicationContext
        originalAccounts = AccountStore(base).getAllAccounts().map { it.platform to it.id }.toSet()
        val prefix = "notification_mode_test_${UUID.randomUUID()}_"
        context = object : ContextWrapper(base) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
                val isolated = prefix + name
                files += isolated
                return base.getSharedPreferences(isolated, mode)
            }
        }
        accounts = AccountStore(context)
        providers.forEachIndexed { index, platform ->
            accounts.saveAccount(Account("mode-$index", platform, "测试账户", pinned = index < 4), durable = true)
        }
        val tokens = SecureTokenStore(context)
        val cache = UsageCache(context, Gson(), accounts)
        preferences = NotificationPreferences(context).apply { notificationsEnabled = false; persistentEnabled = true }
        notifier = BalanceNotificationManager(context, cache, preferences, accounts)
        compose.runOnUiThread {
            vm = MonitorViewModel(context, SavedStateHandle(), accounts, tokens, HomePlatformPreferences(context),
                preferences, notifier, RefreshPreferences(context), BackupManager(tokens, accounts),
                MonitorForegroundRefreshTest.RecordingRepository(), cache, UsageApiService(OkHttpClient(), Gson()), SessionEventBus())
            models.put("monitor", vm)
        }
        compose.waitUntil(5_000) { !vm.state.value.refreshing }
    }

    @After fun cleanUp() {
        compose.runOnUiThread { models.clear() }
        if (postedFixtures) notifier.cancel()
        files.forEach { compose.activity.applicationContext.deleteSharedPreferences(it) }
        assertEquals(originalAccounts, AccountStore(compose.activity.applicationContext).getAllAccounts()
            .map { it.platform to it.id }.toSet())
    }

    @Test fun fifthProviderIsRejectedAtTheSwitchAndAtSaveWithoutChangingExistingPins() {
        compose.runOnUiThread {
            vm.configure(providers.last(), "mode-4")
            vm.setDraftPinned(true)
            assertFalse(vm.state.value.editor!!.pinned)
            assertTrue(vm.state.value.formError!!.contains("最多添加 4 个"))
            // A caller bypassing the switch must still be stopped by the save boundary.
            vm.updateDraft { it.copy(pinned = true) }
            vm.saveEditor()
            assertFalse(vm.state.value.saving)
            assertNotNull(vm.state.value.formError)
            vm.updateDraft { it.copy(pinned = true) }
            vm.authorize()
            assertNotNull(vm.state.value.formError)
        }
        assertFalse(accounts.getAccounts(providers.last()).single().pinned!!)
        assertEquals(4, accounts.getAllAccounts().count { it.pinned == true })
    }

    @Test fun individualModeAllowsMorePinsAndAggregateSwitchRequiresReducingThemFirst() {
        compose.runOnUiThread {
            vm.setNotificationMode(PersistentNotificationMode.INDIVIDUAL)
            vm.configure(providers.last(), "mode-4")
            vm.setDraftPinned(true)
            vm.saveEditor()
        }
        compose.waitUntil(5_000) { vm.state.value.editor == null }
        assertEquals(5, accounts.getAllAccounts().count { it.pinned == true })
        compose.runOnUiThread { vm.setNotificationMode(PersistentNotificationMode.AGGREGATED) }
        assertEquals(PersistentNotificationMode.INDIVIDUAL, vm.state.value.notificationMode)
        assertNotNull(vm.state.value.notificationModeError)
        compose.runOnUiThread {
            vm.configure(providers.last(), "mode-4")
            vm.setDraftPinned(false)
            vm.saveEditor()
        }
        compose.waitUntil(5_000) { vm.state.value.editor == null }
        compose.runOnUiThread { vm.setNotificationMode(PersistentNotificationMode.AGGREGATED) }
        assertEquals(PersistentNotificationMode.AGGREGATED, vm.state.value.notificationMode)
        assertEquals(PersistentNotificationMode.AGGREGATED, NotificationPreferences(context).persistentMode)
        assertNull(vm.state.value.notificationModeError)
    }

    @Test fun legacySelectionsOverFourAreKeptAndMigratedToIndividualMode() {
        accounts.saveAccount(accounts.getAccounts(providers.last()).single().copy(pinned = true), durable = true)
        compose.runOnUiThread { vm.reload() }
        assertEquals(5, vm.state.value.accounts.count { it.pinned })
        assertEquals(PersistentNotificationMode.INDIVIDUAL, vm.state.value.notificationMode)
        assertEquals(PersistentNotificationMode.INDIVIDUAL, NotificationPreferences(context).persistentMode)
    }

    @Test fun refreshPanelHasNoExecutionLogAndNotificationPanelCanChangeModes() {
        compose.setContent { ZhiyuTheme { MonitorApp(vm, {}, { _, _ -> }) } }
        compose.runOnUiThread { vm.showPanel(PanelKind.REFRESH) }
        compose.onNodeWithText("约每 15 分钟").assertExists()
        listOf("自动刷新记录", "任务状态", "实际间隔", "上次执行", "执行结果", "下次计划").forEach {
            compose.onNodeWithText(it).assertDoesNotExist()
        }
        compose.runOnUiThread { vm.showPanel(PanelKind.NOTIFICATIONS) }
        compose.onNodeWithText("单独通知").performClick()
        assertEquals(PersistentNotificationMode.INDIVIDUAL, vm.state.value.notificationMode)
        compose.onNodeWithText("聚合通知").performClick()
        assertEquals(PersistentNotificationMode.AGGREGATED, vm.state.value.notificationMode)
    }

    @Test fun switchingModesCancelsThePreviousSummaryOrIndividualNotifications() {
        assumeTrue(Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        val system = context.getSystemService(NotificationManager::class.java)
        postedFixtures = true
        preferences.notificationsEnabled = true
        fun active() = system.activeNotifications.filter {
            (it.tag == null && it.id == PersistentUsageNotificationRenderer.SUMMARY_ID) ||
                it.tag?.startsWith(PersistentUsageNotificationRenderer.TAG_PREFIX) == true
        }
        compose.runOnUiThread { notifier.refresh() }
        compose.waitUntil(5_000) { active().size == 1 }
        assertNull(active().single().tag)
        compose.runOnUiThread { vm.setNotificationMode(PersistentNotificationMode.INDIVIDUAL) }
        compose.waitUntil(5_000) { active().size == 4 && active().none { it.tag == null } }
        compose.runOnUiThread { vm.setNotificationMode(PersistentNotificationMode.AGGREGATED) }
        compose.waitUntil(5_000) { active().size == 1 && active().single().tag == null }
    }
}
