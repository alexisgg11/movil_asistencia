package com.example.movil_final.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppReleaseTest {
    @Test
    fun comparesBuildNumbersWhenProvided() {
        assertTrue(release("1.2", 5).isNewerThan("1.2", 4))
        assertFalse(release("1.3", 4).isNewerThan("1.2", 4))
        assertFalse(release("1.1", 3).isNewerThan("1.2", 4))
    }

    @Test
    fun comparesNumericVersionsWhenTheReleaseHasNoBuildNumber() {
        assertTrue(release("1.10").isNewerThan("1.9", 9))
        assertTrue(release("1.2.1").isNewerThan("1.2", 4))
        assertFalse(release("1.2.0").isNewerThan("1.2", 4))
        assertFalse(release("1.1").isNewerThan("1.2", 4))
    }

    private fun release(version: String, build: Long? = null) =
        AppRelease(version, build, "https://example.test/update.apk", 1024, null)
}
