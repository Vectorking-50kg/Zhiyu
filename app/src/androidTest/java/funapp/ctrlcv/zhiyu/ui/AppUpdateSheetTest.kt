package funapp.ctrlcv.zhiyu.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import funapp.ctrlcv.zhiyu.core.network.update.GitHubRelease
import funapp.ctrlcv.zhiyu.core.ui.theme.ZhiyuTheme
import funapp.ctrlcv.zhiyu.update.AppUpdateState
import funapp.ctrlcv.zhiyu.update.UpdatePhase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AppUpdateSheetTest {
    @get:Rule val compose = createComposeRule()
    private val release = GitHubRelease("v0.1.7", "## 更新内容\n\n- 支持检查更新\n- 修复问题", "2026-11-28T12:00:00Z",
        "https://github.com/Vectorking-50kg/Zhiyu/releases/tag/v0.1.7", "Zhiyu-0.1.7.apk",
        "https://github.com/Vectorking-50kg/Zhiyu/releases/download/v0.1.7/Zhiyu-0.1.7.apk", 3_300_000, null)

    @Test fun availableReleaseShowsNotesAndDownloadsOnlyWhenChosen() {
        var downloads = 0
        show(AppUpdateState(UpdatePhase.AVAILABLE, release = release), onDownload = { downloads++ })
        compose.onNodeWithText("发现新版本").assertIsDisplayed()
        compose.onNodeWithText("v0.1.7").assertIsDisplayed()
        compose.onNodeWithText("• 支持检查更新").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, downloads) }
        compose.onNodeWithText("下载并安装").performClick()
        compose.runOnIdle { assertEquals(1, downloads) }
    }

    @Test fun latestVersionClosesWithoutStartingADownload() {
        var dismissed = 0
        show(AppUpdateState(UpdatePhase.UP_TO_DATE), onDismiss = { dismissed++ })
        compose.onNodeWithText("已是最新版本").assertIsDisplayed()
        compose.onNodeWithText("知道了").performClick()
        compose.runOnIdle { assertEquals(1, dismissed) }
    }

    @Test fun checkFailureKeepsRetryAndGitHubFallbackAvailable() {
        var retries = 0
        var browser = 0
        show(AppUpdateState(UpdatePhase.ERROR, error = "无法连接 GitHub，请检查网络后重试"),
            onCheck = { retries++ }, onOpenGitHub = { browser++ })
        compose.onNodeWithText("无法连接 GitHub，请检查网络后重试").assertIsDisplayed()
        compose.onNodeWithText("重新检查").performClick()
        compose.onNodeWithText("在 GitHub 查看").performClick()
        compose.runOnIdle { assertEquals(1, retries); assertEquals(1, browser) }
    }

    @Test fun downloadShowsProgressAndCanBeCancelled() {
        var cancelled = 0
        show(AppUpdateState(UpdatePhase.DOWNLOADING, release = release, bytes = 1_650_000, total = 3_300_000),
            onCancelDownload = { cancelled++ })
        compose.onNodeWithText("正在下载 50%").assertIsDisplayed()
        compose.onNodeWithText("取消下载").performClick()
        compose.runOnIdle { assertEquals(1, cancelled) }
    }

    @Test fun downloadFailureRetainsReleaseNotesAndCanRetry() {
        var downloads = 0
        show(AppUpdateState(UpdatePhase.AVAILABLE, release = release, error = "安装包校验失败，请重新下载"),
            onDownload = { downloads++ })
        compose.onNodeWithText("安装包校验失败，请重新下载").assertIsDisplayed()
        compose.onNodeWithText("• 支持检查更新").assertIsDisplayed()
        compose.onNodeWithText("重新下载").performClick()
        compose.runOnIdle { assertEquals(1, downloads) }
    }

    @Test fun readyApkCanBeInstalledAgainAfterPermissionOrInstallerCancellation() {
        var installs = 0
        show(AppUpdateState(UpdatePhase.READY, release = release, error = "未允许安装应用"), onInstall = { installs++ })
        compose.onNodeWithText("安装更新").performClick()
        compose.runOnIdle { assertEquals(1, installs) }
    }

    private fun show(state: AppUpdateState, onDismiss: () -> Unit = {}, onCheck: () -> Unit = {},
        onDownload: () -> Unit = {}, onCancelDownload: () -> Unit = {}, onInstall: () -> Unit = {},
        onOpenGitHub: () -> Unit = {}) {
        compose.setContent {
            ZhiyuTheme {
                AppUpdateSheet(state, onDismiss, onCheck, onDownload, onCancelDownload, onInstall, onOpenGitHub)
            }
        }
    }
}
