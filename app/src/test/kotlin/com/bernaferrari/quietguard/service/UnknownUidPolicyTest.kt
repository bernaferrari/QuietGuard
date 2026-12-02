package com.bernaferrari.quietguard.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnknownUidPolicyTest {
    @Test
    fun playUnknownNegativeUidIsRejectedWhilePositiveInvisibleAppRemainsAllowed() {
        assertFalse(
            UnknownUidPolicy.allowsUnknownUid(
                uid = -1,
                knownUid = false,
                playStoreRelease = true,
                supportedProtocol = true,
            )
        )
        assertTrue(
            UnknownUidPolicy.allowsUnknownUid(
                uid = 12_345,
                knownUid = false,
                playStoreRelease = true,
                supportedProtocol = true,
            )
        )
    }

    @Test
    fun positiveInvisibleAppIsNotBlanketAllowedOutsidePlayUnlessSystemUid() {
        assertFalse(
            UnknownUidPolicy.allowsUnknownUid(
                uid = 12_345,
                knownUid = false,
                playStoreRelease = false,
                supportedProtocol = true,
            )
        )
        assertTrue(
            UnknownUidPolicy.allowsUnknownUid(
                uid = 1_000,
                knownUid = false,
                playStoreRelease = false,
                supportedProtocol = true,
            )
        )
    }
}
