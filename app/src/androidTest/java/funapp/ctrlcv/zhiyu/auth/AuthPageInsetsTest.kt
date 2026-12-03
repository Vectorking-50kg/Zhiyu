package funapp.ctrlcv.zhiyu.auth

import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import funapp.ctrlcv.zhiyu.core.domain.model.Platform
import funapp.ctrlcv.zhiyu.feature.auth.AuthPageLayout
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Uses the production login layout and a local-only WebView; no cookies or accounts are changed. */
class AuthPageInsetsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var platform by mutableStateOf(Platform.CHATGPT)
    private lateinit var browser: WebView

    private fun showLogin() {
        compose.runOnUiThread {
            compose.activity.enableEdgeToEdge()
            compose.activity.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        compose.setContent {
            MaterialTheme {
                AuthPageLayout(platform, {}) {
                    AndroidView(
                        factory = { context ->
                            WebView(context).also {
                                browser = it
                                it.settings.javaScriptEnabled = true
                                it.loadData("<html><head><meta name='viewport' content='width=device-width,initial-scale=1'></head><body><input id='email' type='email'></body></html>", "text/html", "UTF-8")
                            }
                        },
                        modifier = Modifier.weight(1f).fillMaxSize(),
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    @After fun cleanUp() {
        compose.runOnUiThread {
            if (::browser.isInitialized) {
                (compose.activity.getSystemService(InputMethodManager::class.java))
                    .hideSoftInputFromWindow(browser.windowToken, 0)
                browser.destroy()
            }
            compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    @Test fun everyLoginProviderKeepsItsToolbarAndWebContentOutsideSystemBars() {
        showLogin()
        Platform.displayOrder.filterNot { it.requiresApiKey }.forEach { provider ->
            compose.runOnIdle { platform = provider }
            assertWithinSafeArea()
        }
    }

    @Test fun landscapeLoginAlsoRespectsSideSystemBarsAndDisplayCutouts() {
        compose.runOnUiThread {
            compose.activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        compose.waitUntil(5_000) {
            compose.activity.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        }
        showLogin()
        assertWithinSafeArea()
    }

    @Test fun showingKeyboardShrinksTheWebPageAndKeepsTheToolbarInTheSafeArea() {
        showLogin()
        compose.waitUntil(5_000) { compose.runOnUiThread { browser.progress == 100 } }
        compose.runOnUiThread {
            browser.requestFocus()
            browser.evaluateJavascript("document.getElementById('email').focus()", null)
            compose.activity.getSystemService(InputMethodManager::class.java)
                .showSoftInput(browser, InputMethodManager.SHOW_IMPLICIT)
        }
        compose.waitUntil(5_000) {
            compose.runOnUiThread {
                ViewCompat.getRootWindowInsets(browser)?.isVisible(WindowInsetsCompat.Type.ime()) == true
            }
        }
        assertWithinSafeArea(includeKeyboard = true)
    }

    private fun assertWithinSafeArea(includeKeyboard: Boolean = false) {
        compose.waitForIdle()
        val title = compose.onNodeWithText("登录 ${platform.displayName}").fetchSemanticsNode().boundsInWindow
        val back = compose.onNodeWithContentDescription("返回").fetchSemanticsNode().boundsInWindow
        compose.runOnUiThread {
            val decor = compose.activity.window.decorView
            val types = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout() or
                (if (includeKeyboard) WindowInsetsCompat.Type.ime() else 0)
            val insets = requireNotNull(ViewCompat.getRootWindowInsets(decor)).getInsets(types)
            val safe = Rect(insets.left, insets.top, decor.width - insets.right, decor.height - insets.bottom)
            assertTrue("This test must have an actual status-bar inset", insets.top > 0)
            val xy = IntArray(2)
            browser.getLocationInWindow(xy)
            val web = Rect(xy[0], xy[1], xy[0] + browser.width, xy[1] + browser.height)
            listOf("title" to title, "back button" to back).forEach { (label, bounds) ->
                assertTrue("${platform.key} $label $bounds overlaps system UI; safe area $safe",
                    bounds.left >= safe.left - 1 && bounds.top >= safe.top - 1 &&
                        bounds.right <= safe.right + 1 && bounds.bottom <= safe.bottom + 1)
            }
            assertTrue("${platform.key} WebView $web overlaps system UI; safe area $safe", safe.contains(web))
            assertTrue("The embedded page must remain usable", web.height() > 0)
        }
    }
}
