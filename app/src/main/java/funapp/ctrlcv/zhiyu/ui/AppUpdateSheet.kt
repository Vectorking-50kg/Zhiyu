package funapp.ctrlcv.zhiyu.ui

import android.content.Intent
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import funapp.ctrlcv.zhiyu.BuildConfig
import funapp.ctrlcv.zhiyu.core.network.update.GitHubRelease
import funapp.ctrlcv.zhiyu.core.ui.components.*
import funapp.ctrlcv.zhiyu.core.ui.icons.AppIcons
import funapp.ctrlcv.zhiyu.core.ui.theme.LocalMonitorPalette
import funapp.ctrlcv.zhiyu.update.AppUpdateState
import funapp.ctrlcv.zhiyu.update.AppUpdateViewModel
import funapp.ctrlcv.zhiyu.update.UpdatePhase
import java.time.Instant
import java.time.ZoneId

@Composable
fun AppUpdateHost(state: AppUpdateState, vm: AppUpdateViewModel) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var resumed by remember(owner) { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ -> resumed = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val authorization = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.packageManager.canRequestPackageInstalls()) vm.requestInstall()
        else vm.installError("未允许安装应用。点击“安装更新”后，可在系统设置中开启权限")
    }
    val installer = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // The installer owns the final confirmation; a cancelled install keeps the APK ready.
        vm.consumeInstallRequest()
    }
    LaunchedEffect(state.phase, state.installRequested, state.visible, resumed) {
        if (state.phase == UpdatePhase.READY && state.installRequested && state.visible && resumed) {
            vm.consumeInstallRequest()
            try {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    authorization.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        "package:${context.packageName}".toUri()))
                } else {
                    val intent = vm.installerIntent()
                    if (intent != null) installer.launch(intent)
                }
            } catch (_: Exception) {
                vm.installError("无法打开系统安装界面，请稍后重试，或从 GitHub 手动安装")
            }
        }
    }
    if (state.visible) {
        AppUpdateSheet(
            state = state,
            onDismiss = vm::dismiss,
            onCheck = vm::check,
            onDownload = vm::downloadAndInstall,
            onCancelDownload = vm::cancelDownload,
            onInstall = vm::requestInstall,
            onOpenGitHub = {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW,
                        (state.release?.pageUrl ?: GitHubRelease.RELEASES_URL).toUri()))
                } catch (_: Exception) {
                    vm.installError("无法打开浏览器，请稍后重试")
                }
            },
        )
    }
}

@Composable
internal fun AppUpdateSheet(
    state: AppUpdateState,
    onDismiss: () -> Unit,
    onCheck: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    onOpenGitHub: () -> Unit,
) {
    val c = LocalMonitorPalette.current
    val context = LocalContext.current
    val title = when (state.phase) {
        UpdatePhase.IDLE, UpdatePhase.CHECKING -> "检查更新"
        UpdatePhase.UP_TO_DATE -> "已是最新版本"
        UpdatePhase.ERROR -> "检查更新失败"
        UpdatePhase.DOWNLOADING -> "正在下载更新"
        UpdatePhase.VERIFYING -> "正在校验安装包"
        UpdatePhase.READY -> "更新已准备就绪"
        UpdatePhase.AVAILABLE -> "发现新版本"
    }
    MonitorSheet(title, "当前版本 v${BuildConfig.VERSION_NAME}", onDismiss) {
        val release = state.release
        when (state.phase) {
            UpdatePhase.IDLE, UpdatePhase.CHECKING -> {
                Row(Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = c.primary, strokeWidth = 2.dp)
                    UiText("正在从 GitHub 获取最新版本…", 13, 22, color = c.muted)
                }
            }
            UpdatePhase.UP_TO_DATE -> {
                UiText("你正在使用最新版本的知余。", 14, 24, modifier = Modifier.padding(vertical = 16.dp))
                UiButton("知道了", onDismiss)
            }
            UpdatePhase.ERROR -> {
                UpdateError(state.error ?: "暂时无法检查更新，请稍后重试")
                Spacer(Modifier.height(18.dp))
                UiButton("重新检查", onCheck, icon = AppIcons.Refresh)
                Spacer(Modifier.height(8.dp))
                UiButton("在 GitHub 查看", onOpenGitHub, secondary = true)
            }
            else -> if (release != null) {
                UiText("v${release.versionName}", 28, 40, 600, modifier = Modifier.padding(top = 4.dp))
                val publishedDate = remember(release.publishedAt) {
                    runCatching { Instant.parse(release.publishedAt).atZone(ZoneId.systemDefault()).toLocalDate().toString() }.getOrNull()
                }
                UiText(listOfNotNull(publishedDate,
                    Formatter.formatShortFileSize(context, release.size)).joinToString(" · "), 12, 21, color = c.muted)
                Spacer(Modifier.height(18.dp))
                ReleaseNotes(release.notes, Modifier.fillMaxWidth().heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()))
                Spacer(Modifier.height(20.dp))
                state.error?.let { UpdateError(it); Spacer(Modifier.height(14.dp)) }
                when (state.phase) {
                    UpdatePhase.DOWNLOADING -> {
                        UiText(if (state.waiting) "等待网络恢复…" else "正在下载 ${(state.progress * 100).toInt()}%", 13, 22, 500)
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth(),
                            color = c.primary, trackColor = c.track)
                        Spacer(Modifier.height(8.dp))
                        UiText("${Formatter.formatShortFileSize(context, state.bytes)} / ${Formatter.formatShortFileSize(context, state.total)}", 12, 20, color = c.muted)
                        Spacer(Modifier.height(16.dp))
                        UiButton("取消下载", onCancelDownload, secondary = true)
                        TextAction("下载会在后台继续", onDismiss, Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp))
                    }
                    UpdatePhase.VERIFYING -> {
                        LinearProgressIndicator(Modifier.fillMaxWidth(), color = c.primary, trackColor = c.track)
                        Spacer(Modifier.height(12.dp))
                        UiText("正在校验安装包完整性与签名…", 12, 22, color = c.muted)
                    }
                    UpdatePhase.READY -> {
                        UiButton("安装更新", onInstall, icon = AppIcons.FileDownload)
                        Spacer(Modifier.height(8.dp))
                        UiButton("稍后安装", onDismiss, secondary = true)
                    }
                    else -> {
                        UiButton(if (state.error == null) "下载并安装" else "重新下载", onDownload, icon = AppIcons.FileDownload)
                        Spacer(Modifier.height(8.dp))
                        UiButton("稍后再说", onDismiss, secondary = true)
                    }
                }
                TextAction("在 GitHub 查看", onOpenGitHub,
                    Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp), size = 12)
            }
        }
    }
}

@Composable
private fun UpdateError(message: String) {
    val c = LocalMonitorPalette.current
    UiText(message, 13, 22, color = c.red, modifier = Modifier.fillMaxWidth()
        .clip(RoundedCornerShape(12.dp)).background(c.redSoft).padding(14.dp)
        .semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
private fun ReleaseNotes(notes: String, modifier: Modifier = Modifier) {
    val lines = remember(notes) { notes.trim().ifEmpty { "此版本未提供更新说明。" }.lines() }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        lines.forEach { line ->
            val heading = line.matches(Regex("^#{1,6}\\s+.*"))
            val text = line.replace(Regex("^#{1,6}\\s+"), "")
                .replace(Regex("^\\s*[-*]\\s+"), "• ")
                .replace(Regex("\\[([^]]+)]\\([^)]+\\)"), "$1")
                .replace("**", "").replace("`", "")
            if (text.isBlank()) Spacer(Modifier.height(3.dp))
            else UiText(text, if (heading) 15 else 13, 23, if (heading) 600 else 400)
        }
    }
}

internal fun AppUpdateState.settingValue(): String = when (phase) {
    UpdatePhase.IDLE -> "v${BuildConfig.VERSION_NAME}"
    UpdatePhase.CHECKING -> "检查中…"
    UpdatePhase.UP_TO_DATE -> "已是最新"
    UpdatePhase.AVAILABLE -> release?.let { "v${it.versionName}" } ?: "发现新版本"
    UpdatePhase.DOWNLOADING -> "${(progress * 100).toInt()}%"
    UpdatePhase.VERIFYING -> "校验中…"
    UpdatePhase.READY -> "待安装"
    UpdatePhase.ERROR -> "点击重试"
}
