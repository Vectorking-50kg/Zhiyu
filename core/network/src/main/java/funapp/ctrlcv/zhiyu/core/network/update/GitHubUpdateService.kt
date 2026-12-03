package funapp.ctrlcv.zhiyu.core.network.update

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resumeWithException

@Singleton
class GitHubUpdateService @Inject constructor(client: OkHttpClient) {
    private val client = client.newBuilder().callTimeout(30, TimeUnit.SECONDS).build()

    suspend fun latestRelease(): GitHubRelease = fetchLatest(GitHubRelease.LATEST_API_URL)

    internal suspend fun fetchLatest(url: String): GitHubRelease = suspendCancellableCoroutine { continuation ->
        // Public releases need no account, OAuth credentials, or authorization header.
        val call = client.newCall(Request.Builder().url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "Zhiyu-Android-Updater")
            .build())
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }

            override fun onResponse(call: Call, response: Response) {
                val result = runCatching {
                    response.use {
                        when (it.code) {
                            200 -> GitHubRelease.parse(it.body?.string() ?: throw IOException("GitHub 返回了空的版本信息"))
                            404 -> throw IOException("GitHub 暂无可用的正式版本，请稍后重试")
                            403, 429 -> throw IOException("GitHub 暂时限制了请求，请稍后再试")
                            else -> throw IOException("GitHub 暂时不可用（${it.code}），请稍后重试")
                        }
                    }
                }
                if (continuation.isActive) continuation.resumeWith(result)
            }
        })
    }
}
