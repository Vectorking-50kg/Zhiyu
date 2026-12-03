package funapp.ctrlcv.zhiyu.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import funapp.ctrlcv.zhiyu.core.domain.model.Platform
import funapp.ctrlcv.zhiyu.core.ui.icons.AppIcon
import funapp.ctrlcv.zhiyu.core.ui.icons.AppIcons
import funapp.ctrlcv.zhiyu.core.ui.theme.LocalMonitorPalette

/** Shared window and toolbar for web, popup, and device-code login content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthPageLayout(
    platform: Platform,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val palette = LocalMonitorPalette.current
    Column(
        Modifier.fillMaxSize().background(palette.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        TopAppBar(
            title = { Text("登录 ${platform.displayName}") },
            navigationIcon = { IconButton(onClick = onBack) {
                AppIcon(AppIcons.ArrowBack, contentDescription = "返回")
            } },
            // The parent handles and consumes system bars, cutouts, and the keyboard once.
            windowInsets = WindowInsets(0),
        )
        content()
    }
}
