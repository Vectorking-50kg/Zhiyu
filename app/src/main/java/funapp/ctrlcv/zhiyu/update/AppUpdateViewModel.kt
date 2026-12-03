package funapp.ctrlcv.zhiyu.update

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import funapp.ctrlcv.zhiyu.BuildConfig
import funapp.ctrlcv.zhiyu.core.network.update.GitHubRelease
import funapp.ctrlcv.zhiyu.core.network.update.GitHubUpdateService
import funapp.ctrlcv.zhiyu.core.network.update.ReleaseVersion
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

enum class UpdatePhase { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, VERIFYING, READY, ERROR }

data class AppUpdateState(
    val phase: UpdatePhase = UpdatePhase.IDLE,
    val visible: Boolean = false,
    val release: GitHubRelease? = null,
    val bytes: Long = 0,
    val total: Long = 0,
    val waiting: Boolean = false,
    val error: String? = null,
    val installRequested: Boolean = false,
) {
    val progress: Float get() = if (total > 0) (bytes.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f
}

@HiltViewModel
class AppUpdateViewModel @Inject constructor(
    private val service: GitHubUpdateService,
    private val downloader: UpdateDownloader,
) : ViewModel() {
    private val mutableState = MutableStateFlow(AppUpdateState())
    val state = mutableState.asStateFlow()
    private var work: Job? = null
    private var download: UpdateDownload? = null
    private var initialized = false

    init {
        work = viewModelScope.launch {
            download = withContext(Dispatchers.IO) { downloader.restore() }
            initialized = true
            val pending = download
            if (pending != null) {
                mutableState.update { it.copy(phase = UpdatePhase.DOWNLOADING, release = pending.release) }
                followDownload(pending)
            } else if (mutableState.value.visible) {
                fetchLatest()
            }
        }
    }

    fun open() {
        mutableState.update { it.copy(visible = true) }
        if (initialized && work?.isActive != true && mutableState.value.phase !in setOf(
                UpdatePhase.DOWNLOADING, UpdatePhase.VERIFYING, UpdatePhase.READY,
            )) check()
    }

    fun dismiss() {
        mutableState.update { it.copy(visible = false, installRequested = false) }
    }

    fun check() {
        if (work?.isActive == true) return
        work = viewModelScope.launch { fetchLatest() }
    }

    private suspend fun fetchLatest() {
        mutableState.update { AppUpdateState(phase = UpdatePhase.CHECKING, visible = it.visible) }
        try {
            val release = service.latestRelease()
            mutableState.update { it.copy(
                phase = if (ReleaseVersion.isNewer(release.tag, BuildConfig.VERSION_NAME)) UpdatePhase.AVAILABLE else UpdatePhase.UP_TO_DATE,
                release = release,
            ) }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            mutableState.update { it.copy(phase = UpdatePhase.ERROR, error = checkError(error)) }
        }
    }

    fun downloadAndInstall() {
        if (work?.isActive == true) return
        val release = mutableState.value.release ?: return
        work = viewModelScope.launch {
            mutableState.update { it.copy(phase = UpdatePhase.DOWNLOADING, bytes = 0, total = release.size,
                error = null, waiting = false, installRequested = true) }
            try {
                val record = withContext(Dispatchers.IO) { downloader.enqueue(release) }
                download = record
                followDownload(record)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                downloadFailed(error)
            }
        }
    }

    private suspend fun followDownload(record: UpdateDownload) {
        try {
            while (true) {
                when (val status = withContext(Dispatchers.IO) { downloader.status(record) }) {
                    is DownloadStatus.Progress -> mutableState.update { it.copy(bytes = status.bytes, total = status.total, waiting = status.waiting) }
                    is DownloadStatus.Complete -> {
                        mutableState.update { it.copy(phase = UpdatePhase.VERIFYING, bytes = record.release.size, total = record.release.size) }
                        withContext(Dispatchers.IO) { downloader.verify(record, status.file) }
                        mutableState.update { it.copy(phase = UpdatePhase.READY, error = null) }
                        return
                    }
                }
                delay(500)
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            withContext(Dispatchers.IO) { runCatching { downloader.discard(record) } }
            download = null
            downloadFailed(error)
        }
    }

    private fun downloadFailed(error: Exception) {
        mutableState.update { it.copy(phase = UpdatePhase.AVAILABLE, installRequested = false,
            error = (error as? IOException)?.message?.takeIf(String::isNotBlank)
                ?: "无法下载更新，请检查网络和存储空间后重试") }
    }

    fun cancelDownload() {
        val previous = work
        work = viewModelScope.launch {
            previous?.cancelAndJoin()
            val record = download ?: withContext(Dispatchers.IO) { downloader.restore() }
            download = null
            if (record != null) withContext(Dispatchers.IO) { runCatching { downloader.discard(record) } }
            mutableState.update { it.copy(phase = UpdatePhase.AVAILABLE, bytes = 0, error = null, installRequested = false) }
        }
    }

    fun requestInstall() { mutableState.update { it.copy(installRequested = true, error = null) } }
    fun consumeInstallRequest() { mutableState.update { it.copy(installRequested = false) } }
    fun installError(message: String) { mutableState.update { it.copy(error = message, installRequested = false) } }
    fun installerIntent(): Intent? = try {
        downloader.installerIntent(checkNotNull(download))
    } catch (_: Exception) {
        downloadFailed(IOException("安装包已不可用，请重新下载"))
        null
    }

    private fun checkError(error: Exception): String = when {
        error is IOException && error.message?.startsWith("GitHub") == true -> error.message!!
        error is IOException && error.message?.startsWith("该版本") == true -> error.message!!
        else -> "无法连接 GitHub，请检查网络后重试"
    }
}
