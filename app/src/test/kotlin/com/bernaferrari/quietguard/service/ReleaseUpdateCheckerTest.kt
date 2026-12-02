package com.bernaferrari.quietguard.service

import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseUpdateCheckerTest {
    @Test
    fun derivesReleasePageFromValidatedTag() {
        assertEquals(
            "https://github.com/bernaferrari/QuietGuard/releases/tag/v1.2.3",
            ReleaseUpdateChecker.releasePageUrl("v1.2.3"),
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonNumericReleaseTag() {
        ReleaseUpdateChecker.releasePageUrl("https://evil.example/release")
    }
}
