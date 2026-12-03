package funapp.ctrlcv.zhiyu.core.network.update

import com.google.gson.JsonParser
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import java.math.BigInteger

/** Numeric version components, with SemVer prerelease ordering and optional v prefix. */
class ReleaseVersion private constructor(
    private val numbers: List<BigInteger>,
    private val prerelease: List<String>?,
) : Comparable<ReleaseVersion> {
    override fun compareTo(other: ReleaseVersion): Int {
        for (index in 0 until maxOf(numbers.size, other.numbers.size)) {
            val comparison = numbers.getOrElse(index) { BigInteger.ZERO }
                .compareTo(other.numbers.getOrElse(index) { BigInteger.ZERO })
            if (comparison != 0) return comparison
        }
        val a = prerelease ?: return if (other.prerelease == null) 0 else 1
        val b = other.prerelease ?: return -1
        for (index in 0 until minOf(a.size, b.size)) {
            val left = a[index].toBigIntegerOrNull()
            val right = b[index].toBigIntegerOrNull()
            val comparison = when {
                left != null && right != null -> left.compareTo(right)
                left != null -> -1
                right != null -> 1
                else -> a[index].compareTo(b[index])
            }
            if (comparison != 0) return comparison
        }
        return a.size.compareTo(b.size)
    }

    companion object {
        private val pattern = Regex("^[vV]?(\\d+(?:\\.\\d+){1,3})(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?(?:\\+[0-9A-Za-z.-]+)?$")

        fun parse(value: String): ReleaseVersion? {
            val match = pattern.matchEntire(value.trim()) ?: return null
            return ReleaseVersion(
                match.groupValues[1].split('.').map { it.toBigInteger() },
                match.groupValues[2].takeIf(String::isNotEmpty)?.split('.'),
            )
        }

        fun isNewer(tag: String, installed: String): Boolean {
            val latest = parse(tag) ?: return false
            // Debug/demo suffixes identify a build variant, not a prerelease channel.
            val current = parse(installed.removeSuffix("-debug").removeSuffix("-demo")) ?: return false
            return latest > current
        }
    }
}

data class GitHubRelease(
    val tag: String,
    val notes: String,
    val publishedAt: String,
    val pageUrl: String,
    val assetName: String,
    val downloadUrl: String,
    val size: Long,
    val sha256: String?,
) {
    val versionName: String get() = tag.removePrefix("v").removePrefix("V")

    companion object {
        const val REPOSITORY = "Vectorking-50kg/Zhiyu"
        const val RELEASES_URL = "https://github.com/$REPOSITORY/releases"
        const val LATEST_API_URL = "https://api.github.com/repos/$REPOSITORY/releases/latest"

        /** Read JSON explicitly so release builds do not depend on reflective model names. */
        fun parse(json: String): GitHubRelease {
            try {
                val root = JsonParser.parseString(json).asJsonObject
                if (root["draft"]?.asBoolean == true || root["prerelease"]?.asBoolean == true) {
                    throw IOException("GitHub 暂无可用的正式版本")
                }
                val tag = root["tag_name"].asString
                requireNotNull(ReleaseVersion.parse(tag))
                // The release workflow publishes one universal APK with this exact name.
                val name = "Zhiyu-${tag.removePrefix("v").removePrefix("V")}.apk"
                val asset = root.getAsJsonArray("assets").firstOrNull { item ->
                    item.asJsonObject["name"]?.asString == name &&
                        item.asJsonObject["state"]?.asString == "uploaded"
                }?.asJsonObject ?: throw IOException("该版本尚未提供适用的 APK，请稍后重试")
                val url = asset["browser_download_url"].asString
                val parsedUrl = requireNotNull(url.toHttpUrlOrNull())
                require(parsedUrl.isHttps && parsedUrl.host == "github.com")
                require(parsedUrl.username.isEmpty() && parsedUrl.password.isEmpty())
                require(parsedUrl.pathSegments == listOf(
                    "Vectorking-50kg", "Zhiyu", "releases", "download", tag, name,
                ))
                val size = asset["size"].asLong.also { require(it > 0) }
                val digest = asset["digest"]?.takeUnless { it.isJsonNull }?.asString
                val sha256 = digest?.let {
                    require(it.matches(Regex("sha256:[0-9a-fA-F]{64}")))
                    it.substringAfter(':').lowercase()
                }
                return GitHubRelease(
                    tag = tag,
                    notes = root["body"]?.takeUnless { it.isJsonNull }?.asString.orEmpty(),
                    publishedAt = root["published_at"]?.takeUnless { it.isJsonNull }?.asString.orEmpty(),
                    pageUrl = "https://github.com/$REPOSITORY/releases/tag/${parsedUrl.encodedPathSegments[4]}",
                    assetName = name,
                    downloadUrl = url,
                    size = size,
                    sha256 = sha256,
                )
            } catch (error: IOException) {
                throw error
            } catch (error: Exception) {
                throw IOException("GitHub 返回的版本信息不完整，请稍后重试", error)
            }
        }
    }
}
