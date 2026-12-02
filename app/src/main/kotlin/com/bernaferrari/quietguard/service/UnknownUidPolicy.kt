package com.bernaferrari.quietguard.service

internal object UnknownUidPolicy {
    fun allowsUnknownUid(
        uid: Int,
        knownUid: Boolean,
        playStoreRelease: Boolean,
        supportedProtocol: Boolean,
    ): Boolean =
        uid >= 0 &&
            (uid in 0 until 2000 || playStoreRelease) &&
            !knownUid &&
            supportedProtocol
}
