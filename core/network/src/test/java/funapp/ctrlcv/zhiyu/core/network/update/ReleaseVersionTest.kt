package funapp.ctrlcv.zhiyu.core.network.update

import org.junit.Assert.*
import org.junit.Test

class ReleaseVersionTest {
    @Test fun `compares numeric versions rather than strings`() {
        assertTrue(ReleaseVersion.isNewer("v0.1.10", "0.1.9"))
        assertFalse(ReleaseVersion.isNewer("v0.1.9", "0.1.10"))
        assertTrue(ReleaseVersion.isNewer("v1.0.0", "0.99.99"))
        assertFalse(ReleaseVersion.isNewer("v0.1.6", "0.1.6"))
        assertFalse(ReleaseVersion.isNewer("v0.1.5", "0.1.6"))
    }

    @Test fun `build variant and metadata do not make the same release newer`() {
        assertFalse(ReleaseVersion.isNewer("v0.1.6", "0.1.6-debug"))
        assertFalse(ReleaseVersion.isNewer("v0.1.6", "0.1.6-demo"))
        assertFalse(ReleaseVersion.isNewer("v0.1.6+build.3", "0.1.6+build.2"))
        assertTrue(ReleaseVersion.isNewer("v0.1.7", "0.1.6-debug"))
    }

    @Test fun `stable releases follow semver prerelease precedence`() {
        val ordered = listOf("1.0.0-alpha", "1.0.0-alpha.1", "1.0.0-alpha.beta", "1.0.0-beta", "1.0.0-beta.2", "1.0.0-beta.11", "1.0.0-rc.1", "1.0.0")
        ordered.zipWithNext().forEach { (old, new) -> assertTrue("$new > $old", ReleaseVersion.isNewer(new, old)) }
    }

    @Test fun `malformed versions cannot be mistaken for newer releases`() {
        listOf("", "latest", "1.a.3", "v.1", "-1.2.3", "1.2.3-", "1.2.3.4.5").forEach {
            assertNull(ReleaseVersion.parse(it))
            assertFalse(ReleaseVersion.isNewer(it, "0.1.6"))
            assertFalse(ReleaseVersion.isNewer("0.1.7", it))
        }
    }

    @Test fun `large version numbers cannot overflow and missing trailing zeros compare equally`() {
        assertTrue(ReleaseVersion.isNewer("v99999999999999999999.0.0", "1.0.0"))
        assertEquals(0, ReleaseVersion.parse("v1.2")!!.compareTo(ReleaseVersion.parse("1.2.0")!!))
    }
}
