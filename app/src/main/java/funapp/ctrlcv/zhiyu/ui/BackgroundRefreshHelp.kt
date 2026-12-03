package funapp.ctrlcv.zhiyu.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import funapp.ctrlcv.zhiyu.core.ui.components.*
import funapp.ctrlcv.zhiyu.core.ui.theme.LocalMonitorPalette

@Composable
fun BackgroundRefreshHelp(state: MonitorState) {
    val context = LocalContext.current
    val palette = LocalMonitorPalette.current
    Spacer(Modifier.height(12.dp))
    UiText("后台同步不是精确定时，休眠、网络和系统电池管理可能推迟执行。", 11, 20, color = palette.muted)
    Spacer(Modifier.height(7.dp))
    UiText(when {
        state.systemPowerSaveMode -> "系统省电模式已开启，自动同步可能延后。"
        state.batteryOptimized -> "可在系统应用信息中，将知余的电池管理设为“不限制”。"
        else -> "系统电池优化已放开，后台任务仍由系统安排。"
    }, 11, 20, color = palette.muted)
    if (Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")) {
        Spacer(Modifier.height(5.dp))
        UiText("小米设备还建议开启知余的“后台自启动”。", 11, 20, color = palette.muted)
    }
    Spacer(Modifier.height(14.dp))
    UiButton("打开系统后台设置", {
        try {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)))
        } catch (_: ActivityNotFoundException) { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }, secondary = true)
}
