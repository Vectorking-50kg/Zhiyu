package funapp.ctrlcv.zhiyu.ui

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.google.gson.Gson
import funapp.ctrlcv.zhiyu.core.data.cache.UsageCache
import funapp.ctrlcv.zhiyu.core.data.notification.BalanceNotificationManager
import funapp.ctrlcv.zhiyu.core.data.notification.NotificationPreferences
import funapp.ctrlcv.zhiyu.core.domain.model.Account
import funapp.ctrlcv.zhiyu.core.domain.model.Platform
import funapp.ctrlcv.zhiyu.core.domain.model.UsageInfo
import funapp.ctrlcv.zhiyu.core.domain.model.UsageItem
import funapp.ctrlcv.zhiyu.core.domain.usecase.UsageRepository
import funapp.ctrlcv.zhiyu.core.network.api.UsageApiService
import funapp.ctrlcv.zhiyu.core.network.interceptor.SessionEventBus
import funapp.ctrlcv.zhiyu.core.storage.*
import funapp.ctrlcv.zhiyu.core.ui.theme.ZhiyuTheme
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

class MonitorForegroundRefreshTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val models = ViewModelStore()
    private val files = mutableSetOf<String>()
    private lateinit var context: Context
    private lateinit var vm: MonitorViewModel
    private var originalAccounts = emptySet<Pair<Platform, String>>()
    private val repository = RecordingRepository()

    @Before fun setUp() {
        val base = compose.activity.applicationContext
        originalAccounts = AccountStore(base).getAllAccounts().map { it.platform to it.id }.toSet()
        val prefix = "foreground_test_${UUID.randomUUID()}_"
        context = object : ContextWrapper(base) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences {
                val isolated = prefix + name
                files += isolated
                return base.getSharedPreferences(isolated, mode)
            }
        }
        val accounts = AccountStore(context).apply { saveAccount(Account("foreground", Platform.CLAUDE, "测试账户"), durable = true) }
        val tokens = SecureTokenStore(context)
        val cache = UsageCache(context, Gson(), accounts)
        val notifications = NotificationPreferences(context).apply { notificationsEnabled = false }
        compose.runOnUiThread {
            vm = MonitorViewModel(context, SavedStateHandle(), accounts, tokens, HomePlatformPreferences(context),
                notifications, BalanceNotificationManager(context, cache, notifications, accounts),
                RefreshPreferences(context), BackupManager(tokens, accounts), repository, cache,
                UsageApiService(OkHttpClient(), Gson()), SessionEventBus())
            models.put("monitor", vm)
        }
        compose.setContent { ZhiyuTheme { MonitorApp(vm, {}, { _, _ -> }) } }
        compose.waitUntil(5_000) { !vm.state.value.refreshing }
    }

    @After fun cleanUp() {
        compose.runOnUiThread { models.clear() }
        files.forEach { compose.activity.applicationContext.deleteSharedPreferences(it) }
        assertEquals(originalAccounts, AccountStore(compose.activity.applicationContext).getAllAccounts()
            .map { it.platform to it.id }.toSet())
    }

    @Test fun returningToAWarmAppRefreshesOverdueDataInsteadOfOnlyRereadingCache() {
        val before = repository.requests.get()
        val old = System.currentTimeMillis() - 2 * 60 * 60 * 1000L
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        repository.cached = repository.cached.copy(updatedAt = old, stale = true)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitUntil(2_000) { repository.requests.get() > before }
        compose.waitUntil(2_000) { !vm.state.value.refreshing }
        assertTrue(vm.state.value.accounts.single().usage!!.updatedAt > old)
    }

    @Test fun returningWithRecentDataDoesNotRepeatedlyFetchEveryAccount() {
        val before = repository.requests.get()
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
        assertEquals(before, repository.requests.get())
    }

    internal class RecordingRepository : UsageRepository {
        val requests = AtomicInteger()
        @Volatile var cached = UsageInfo(Platform.CLAUDE, listOf(UsageItem("周限额", 35f)),
            accountId = "foreground", updatedAt = System.currentTimeMillis())
        override suspend fun getAllUsage(): List<UsageInfo> {
            requests.incrementAndGet()
            cached = cached.copy(updatedAt = System.currentTimeMillis(), stale = false)
            return listOf(cached)
        }
        override fun getCachedUsage() = listOf(cached)
        override suspend fun getUsage(platform: Platform, accountId: String) = Result.success(cached)
        override suspend fun getClaudeUsage(accountId: String) = Result.success(cached)
        override suspend fun getChatGptUsage(accountId: String) = Result.success(cached)
        override suspend fun getCursorUsage(accountId: String) = Result.success(cached)
        override suspend fun getZenUsage(accountId: String) = Result.success(cached)
        override suspend fun getOpenCodeGoUsage(accountId: String) = Result.success(cached)
        override suspend fun getMiniMaxUsage(accountId: String) = Result.success(cached)
        override suspend fun getAiHubMixUsage(accountId: String) = Result.success(cached)
        override suspend fun getDeepSeekUsage(accountId: String) = Result.success(cached)
        override suspend fun invalidateCache(platform: Platform, accountId: String) = Unit
        override suspend fun updateAccount(platform: Platform, accountId: String, validatedUsage: UsageInfo?, commit: () -> Unit) = commit()
        override suspend fun updateAccounts(accounts: Collection<Pair<Platform, String>>, commit: () -> Unit) = commit()
    }
}
