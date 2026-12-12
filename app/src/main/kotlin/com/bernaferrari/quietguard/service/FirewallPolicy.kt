package com.bernaferrari.quietguard.service

/** appAllowed includes the current network, screen, roaming and Lockdown rules. */
internal object FirewallPolicy {
    inline fun allows(
        uid: Int,
        protocol: Int,
        known: Boolean,
        appAllowed: Boolean,
        lockdown: Boolean,
        filterUdp: Boolean,
        playStoreRelease: Boolean,
        self: Boolean,
        destinationAllowed: () -> Boolean?,
    ): Boolean {
        if (uid < 0) return false
        if (self) return true
        if (lockdown) {
            // An address exception can narrow, but never expand, the Lockdown allowlist.
            return known && appAllowed && destinationAllowed() != false
        }
        if (protocol == 17 && !filterUdp) return true
        if (UnknownUidPolicy.allowsUnknownUid(
                uid, known, playStoreRelease,
                supportedProtocol = protocol == 1 || protocol == 58 || protocol == 6 || protocol == 17,
            )
        ) return true
        return destinationAllowed() ?: appAllowed
    }
}
