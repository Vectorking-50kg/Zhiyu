package funapp.ctrlcv.zhiyu.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import funapp.ctrlcv.zhiyu.BuildConfig
import funapp.ctrlcv.zhiyu.core.network.update.GitHubRelease
import funapp.ctrlcv.zhiyu.core.network.update.ReleaseVersion
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class UpdateDownload(val id: Long, val fileName: String, val release: GitHubRelease)

sealed interface DownloadStatus {
    data class Progress(val bytes: Long, val total: Long, val waiting: Boolean) : DownloadStatus
    data class Complete(val file: File) : DownloadStatus
}

/** DownloadManager owns the transfer; preferences let a new process reattach to it. */
@Singleton
class UpdateDownloader @Inject constructor(@ApplicationContext private val context: Context) {
    private val downloads = context.getSystemService(DownloadManager::class.java)
    private val preferences = context.getSharedPreferences("app_update", Context.MODE_PRIVATE)

    fun restore(): UpdateDownload? {
        val id = preferences.getLong("download_id", -1)
        if (id < 0) return null
        return try {
            val release = GitHubRelease(
                tag = requireNotNull(preferences.getString("tag", null)),
                notes = preferences.getString("notes", "").orEmpty(),
                publishedAt = preferences.getString("published_at", "").orEmpty(),
                pageUrl = requireNotNull(preferences.getString("page_url", null)),
                assetName = requireNotNull(preferences.getString("asset_name", null)),
                downloadUrl = requireNotNull(preferences.getString("download_url", null)),
                size = preferences.getLong("size", 0),
                sha256 = preferences.getString("sha256", null),
            )
            val record = UpdateDownload(id, requireNotNull(preferences.getString("file_name", null)), release)
            if (!ReleaseVersion.isNewer(release.tag, BuildConfig.VERSION_NAME)) {
                discard(record)
                null
            } else record
        } catch (_: Exception) {
            runCatching { downloads.remove(id) }
            preferences.edit().clear().apply()
            null
        }
    }

    fun enqueue(release: GitHubRelease): UpdateDownload {
        restore()?.let(::discard)
        val directory = updateDirectory()
        directory.mkdirs()
        // Names come from this app, never directly from an API or a Content-Disposition header.
        directory.listFiles()?.forEach { it.delete() }
        val fileName = "zhiyu-${System.currentTimeMillis()}.apk"
        val request = DownloadManager.Request(release.downloadUrl.toUri())
            .setTitle("知余 v${release.versionName}")
            .setDescription("正在下载更新安装包")
            .setMimeType(APK_MIME)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
            .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "updates/$fileName")
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
        val id = downloads.enqueue(request)
        val saved = preferences.edit()
            .putLong("download_id", id).putString("file_name", fileName)
            .putString("tag", release.tag).putString("notes", release.notes)
            .putString("published_at", release.publishedAt).putString("page_url", release.pageUrl)
            .putString("asset_name", release.assetName).putString("download_url", release.downloadUrl)
            .putLong("size", release.size).putString("sha256", release.sha256).commit()
        if (!saved) {
            downloads.remove(id)
            throw IOException("无法保存下载任务，请检查存储空间后重试")
        }
        return UpdateDownload(id, fileName, release)
    }

    fun status(record: UpdateDownload): DownloadStatus {
        downloads.query(DownloadManager.Query().setFilterById(record.id)).use { cursor ->
            if (cursor == null || !cursor.moveToFirst()) throw IOException("下载任务已被移除，请重新下载")
            fun number(column: String) = cursor.getLong(cursor.getColumnIndexOrThrow(column))
            return when (number(DownloadManager.COLUMN_STATUS).toInt()) {
                DownloadManager.STATUS_SUCCESSFUL -> DownloadStatus.Complete(file(record))
                DownloadManager.STATUS_FAILED -> throw IOException(when (number(DownloadManager.COLUMN_REASON).toInt()) {
                    DownloadManager.ERROR_INSUFFICIENT_SPACE -> "存储空间不足，请清理空间后重新下载"
                    DownloadManager.ERROR_DEVICE_NOT_FOUND -> "下载存储空间不可用，请稍后重试"
                    else -> "安装包下载失败，请检查网络后重新下载"
                })
                else -> DownloadStatus.Progress(
                    bytes = number(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR).coerceAtLeast(0),
                    total = number(DownloadManager.COLUMN_TOTAL_SIZE_BYTES).takeIf { it > 0 } ?: record.release.size,
                    waiting = number(DownloadManager.COLUMN_STATUS).toInt() == DownloadManager.STATUS_PAUSED,
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    fun verify(record: UpdateDownload, file: File) {
        if (!file.isFile || file.length() != record.release.size) throw IOException("安装包不完整，请重新下载")
        record.release.sha256?.let { expected ->
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val length = input.read(buffer)
                    if (length < 0) break
                    digest.update(buffer, 0, length)
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(expected, ignoreCase = true)) throw IOException("安装包校验失败，请重新下载")
        }
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val archive = context.packageManager.getPackageArchiveInfo(file.absolutePath, flags)
            ?: throw IOException("下载的文件不是有效的安装包，请重新下载")
        val installed = context.packageManager.getPackageInfo(context.packageName, flags)
        if (archive.packageName != context.packageName) {
            throw IOException("安装包与当前应用的包名不同，无法覆盖安装。请使用 GitHub 正式版后再更新")
        }
        if (PackageInfoCompat.getLongVersionCode(archive) <= PackageInfoCompat.getLongVersionCode(installed) ||
            ReleaseVersion.parse(archive.versionName.orEmpty())?.compareTo(ReleaseVersion.parse(record.release.tag)!!) != 0) {
            throw IOException("安装包版本与更新信息不符，请重新检查更新")
        }
        fun signatures(info: PackageInfo, history: Boolean) = if (Build.VERSION.SDK_INT >= 28) {
            val signing = info.signingInfo ?: throw IOException("无法验证安装包签名")
            if (history && !signing.hasMultipleSigners()) signing.signingCertificateHistory else signing.apkContentsSigners
        } else info.signatures
        val currentSigners = signatures(installed, false)?.toSet().orEmpty()
        val candidateSigners = signatures(archive, true)?.toSet().orEmpty()
        if (currentSigners.isEmpty() || !candidateSigners.containsAll(currentSigners) ||
            (currentSigners.size > 1 && currentSigners != candidateSigners)) {
            throw IOException("安装包签名与当前应用不一致，无法覆盖安装")
        }
    }

    fun installerIntent(record: UpdateDownload): Intent {
        val apk = file(record)
        if (!apk.isFile || apk.length() != record.release.size) throw IOException("安装包已不可用，请重新下载")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, APK_MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    fun discard(record: UpdateDownload) {
        downloads.remove(record.id)
        file(record).delete()
        preferences.edit().clear().apply()
    }

    private fun updateDirectory() = File(
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: throw IOException("下载存储空间不可用，请稍后重试"), "updates",
    )

    private fun file(record: UpdateDownload): File {
        require(record.fileName.matches(Regex("zhiyu-\\d+\\.apk")))
        return File(updateDirectory(), record.fileName)
    }

    companion object {
        const val APK_MIME = "application/vnd.android.package-archive"
    }
}
