package funapp.ctrlcv.zhiyu.core.network.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.TimeUnit

class GitHubUpdateServiceTest {
    private lateinit var server: MockWebServer
    private lateinit var client: OkHttpClient
    private lateinit var service: GitHubUpdateService

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        client = OkHttpClient()
        service = GitHubUpdateService(client)
    }

    @After fun tearDown() { server.shutdown() }

    @Test fun `reads public stable release notes and exact universal apk without authorization`() = runBlocking {
        server.enqueue(MockResponse().setBody(releaseJson()))
        val release = service.fetchLatest(server.url("/releases/latest").toString())
        assertEquals("v0.1.7", release.tag)
        assertEquals("## 更新内容\n\n- 修复问题", release.notes)
        assertEquals("Zhiyu-0.1.7.apk", release.assetName)
        assertEquals(1234, release.size)
        assertEquals("a".repeat(64), release.sha256)
        assertEquals("https://github.com/Vectorking-50kg/Zhiyu/releases/tag/v0.1.7", release.pageUrl)
        val request = server.takeRequest()
        assertNull(request.getHeader("Authorization"))
        assertNull(request.getHeader("Cookie"))
        assertEquals("2022-11-28", request.getHeader("X-GitHub-Api-Version"))
        assertEquals("application/vnd.github+json", request.getHeader("Accept"))
    }

    @Test fun `nullable notes and digest from older releases remain usable`() {
        val release = GitHubRelease.parse(releaseJson().replace("\"digest\":\"sha256:${"a".repeat(64)}\"", "\"digest\":null")
            .replace("\"body\":\"## 更新内容\\n\\n- 修复问题\"", "\"body\":null"))
        assertEquals("", release.notes)
        assertNull(release.sha256)
    }

    @Test fun `ignores unrelated apk and source archives before selecting project apk`() {
        val json = releaseJson().replace("\"assets\":[", "\"assets\":[{\"name\":\"other.apk\",\"state\":\"uploaded\"},{\"name\":\"source.zip\",\"state\":\"uploaded\"},")
        assertEquals("Zhiyu-0.1.7.apk", GitHubRelease.parse(json).assetName)
    }

    @Test fun `draft and prerelease responses cannot become an update`() {
        listOf("draft", "prerelease").forEach { key ->
            assertThrows(IOException::class.java) { GitHubRelease.parse(releaseJson().replace("\"$key\":false", "\"$key\":true")) }
        }
    }

    @Test fun `missing or unfinished apk is an actionable error`() {
        val missing = assertThrows(IOException::class.java) {
            GitHubRelease.parse(releaseJson().replace("Zhiyu-0.1.7.apk", "different.apk"))
        }
        assertTrue(missing.message!!.contains("APK"))
        assertThrows(IOException::class.java) { GitHubRelease.parse(releaseJson().replace("uploaded", "starter")) }
    }

    @Test fun `download must use https and this repositories release path`() {
        listOf(
            "https://github.com/Vectorking-50kg/Zhiyu/releases/download/v0.1.7/Zhiyu-0.1.7.apk" to "http://github.com/Vectorking-50kg/Zhiyu/releases/download/v0.1.7/Zhiyu-0.1.7.apk",
            "https://github.com/" to "https://github.com.evil.example/",
            "releases/download/v0.1.7" to "releases/download/v0.1.6",
            "Vectorking-50kg/Zhiyu/releases/download" to "someone/another/releases/download",
            "https://github.com/" to "https://user:password@github.com/",
        ).forEach { (from, to) ->
            assertThrows(IOException::class.java) { GitHubRelease.parse(releaseJson().replace(from, to)) }
        }
    }

    @Test fun `bad digest size tag or json cannot show a trusted update`() {
        listOf(
            releaseJson().replace("sha256:${"a".repeat(64)}", "sha256:invalid"),
            releaseJson().replace("\"size\":1234", "\"size\":0"),
            releaseJson().replace("\"tag_name\":\"v0.1.7\"", "\"tag_name\":\"latest\""),
            "{}", "<html>Gateway error</html>",
        ).forEach { assertThrows(IOException::class.java) { GitHubRelease.parse(it) } }
    }

    @Test fun `no release rate limiting and service failures have useful messages`() = runBlocking {
        listOf(404 to "暂无", 403 to "限制", 429 to "限制", 503 to "503").forEach { (status, message) ->
            server.enqueue(MockResponse().setResponseCode(status))
            val error = runCatching { service.fetchLatest(server.url("/latest").toString()) }.exceptionOrNull()
            assertTrue(error is IOException)
            assertTrue(error!!.message!!.contains(message))
        }
    }

    @Test fun `cancelling the check cancels the underlying network request`() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val job = launch(Dispatchers.Default) { service.fetchLatest(server.url("/latest").toString()) }
        assertNotNull(withContext(Dispatchers.IO) { server.takeRequest(5, TimeUnit.SECONDS) })
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertTrue(client.dispatcher.runningCalls().all { it.isCanceled() })
    }

    private fun releaseJson() = """{
      "tag_name":"v0.1.7","draft":false,"prerelease":false,
      "published_at":"2026-11-28T12:00:00Z","body":"## 更新内容\n\n- 修复问题",
      "assets":[{"name":"Zhiyu-0.1.7.apk","state":"uploaded","size":1234,
        "digest":"sha256:${"a".repeat(64)}",
        "browser_download_url":"https://github.com/Vectorking-50kg/Zhiyu/releases/download/v0.1.7/Zhiyu-0.1.7.apk"}]
    }"""
}
