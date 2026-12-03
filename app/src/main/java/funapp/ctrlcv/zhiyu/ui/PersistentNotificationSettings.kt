package funapp.ctrlcv.zhiyu.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import funapp.ctrlcv.zhiyu.core.domain.model.PersistentNotificationMode
import funapp.ctrlcv.zhiyu.core.ui.components.SectionCaption
import funapp.ctrlcv.zhiyu.core.ui.components.UiText
import funapp.ctrlcv.zhiyu.core.ui.theme.LocalMonitorPalette

internal const val PIN_LIMIT_MESSAGE = "聚合通知最多添加 4 个供应商，请先取消部分固定，或切换为单独通知。"

@Composable
fun PersistentNotificationSettings(state: MonitorState, onModeChange: (PersistentNotificationMode) -> Unit) {
    val palette = LocalMonitorPalette.current
    SectionCaption("状态栏通知")
    Spacer(Modifier.height(8.dp))
    RadioOption("聚合通知", state.notificationMode == PersistentNotificationMode.AGGREGATED) {
        onModeChange(PersistentNotificationMode.AGGREGATED)
    }
    RadioOption("单独通知", state.notificationMode == PersistentNotificationMode.INDIVIDUAL) {
        onModeChange(PersistentNotificationMode.INDIVIDUAL)
    }
    Spacer(Modifier.height(8.dp))
    UiText(if (state.notificationMode == PersistentNotificationMode.AGGREGATED)
        "合并显示，最多固定 4 个供应商。" else "每个账户各一条通知，数量不限。",
        12, 22, color = palette.muted)
    state.notificationModeError?.let {
        Spacer(Modifier.height(8.dp))
        UiText(it, 12, 22, color = palette.red)
    }
}
