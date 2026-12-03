package funapp.ctrlcv.zhiyu.update

import android.content.Intent
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.test.platform.app.InstrumentationRegistry
import funapp.ctrlcv.zhiyu.BuildConfig
import funapp.ctrlcv.zhiyu.core.network.update.GitHubRelease
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException

class UpdateDownloaderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val downloader = UpdateDownloader(context)
    private val release = GitHubRelease("v0.1.7", "", "", "https://github.com/Vectorking-50kg/Zhiyu/releases/tag/v0.1.7",
        "Zhiyu-0.1.7.apk", "https://github.com/Vectorking-50kg/Zhiyu/releases/download/v0.1.7/Zhiyu-0.1.7.apk", 3, null)

    @Test fun installerUsesContentUriAndTemporaryReadPermission() {
        val record = UpdateDownload(1, "zhiyu-123.apk", release)
        val file = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "updates/${record.fileName}")
        file.parentFile!!.mkdirs()
        try {
            file.writeBytes(byteArrayOf(1, 2, 3))
            val intent = downloader.installerIntent(record)
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertEquals("content", intent.data?.scheme)
            assertEquals("${context.packageName}.updates", intent.data?.authority)
            assertEquals(UpdateDownloader.APK_MIME, intent.type)
            assertTrue(intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        } finally { file.delete() }
    }

    @Test fun aRemovedApkCannotOpenTheInstaller() {
        assertThrows(IOException::class.java) {
            downloader.installerIntent(UpdateDownload(1, "zhiyu-987654321.apk", release))
        }
    }

    @Test fun fileProviderCannotExposeOtherAppFiles() {
        val privateFile = File(context.filesDir, "account-data.json")
        assertThrows(IllegalArgumentException::class.java) {
            FileProvider.getUriForFile(context, "${context.packageName}.updates", privateFile)
        }
        val outside = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "outside-updates.apk")
        assertThrows(IllegalArgumentException::class.java) {
            FileProvider.getUriForFile(context, "${context.packageName}.updates", outside)
        }
    }

    @Test fun unexpectedStoredFileNamesCannotEscapeTheUpdateDirectory() {
        listOf("../account-data.json", "/data/data/secret.apk", "another.apk").forEach { name ->
            assertThrows(IllegalArgumentException::class.java) {
                downloader.installerIntent(UpdateDownload(1, name, release))
            }
        }
    }

    @Test fun incompleteOrAlteredDownloadsCannotReachTheInstaller() {
        val file = File(context.cacheDir, "update-verification.bin")
        try {
            file.writeBytes(byteArrayOf(1, 2))
            val incomplete = assertThrows(IOException::class.java) { downloader.verify(UpdateDownload(1, "zhiyu-123.apk", release), file) }
            assertTrue(incomplete.message!!.contains("不完整"))
            file.writeBytes(byteArrayOf(1, 2, 3))
            val changed = assertThrows(IOException::class.java) {
                downloader.verify(UpdateDownload(1, "zhiyu-123.apk", release.copy(sha256 = "a".repeat(64))), file)
            }
            assertTrue(changed.message!!.contains("校验失败"))
            val invalid = assertThrows(IOException::class.java) { downloader.verify(UpdateDownload(1, "zhiyu-123.apk", release), file) }
            assertTrue(invalid.message!!.contains("有效的安装包"))
        } finally { file.delete() }
    }

    @Test fun theInstalledApkCannotBeOfferedAsANewerVersion() {
        val file = File(context.applicationInfo.sourceDir)
        val sameVersion = release.copy(tag = "v${BuildConfig.VERSION_NAME.removeSuffix("-debug")}", size = file.length())
        val error = assertThrows(IOException::class.java) {
            downloader.verify(UpdateDownload(1, "zhiyu-123.apk", sameVersion), file)
        }
        assertTrue(error.message!!.contains("版本"))
    }
}
