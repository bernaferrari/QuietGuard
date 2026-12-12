package com.bernaferrari.quietguard.service

/** Key for a UID-specific destination rule. Non-TCP/UDP traffic has no port. */
internal class IpRuleKey(
    val version: Int,
    val protocol: Int,
    destinationPort: Int,
    val uid: Int,
) {
    val destinationPort: Int = if (protocol == 6 || protocol == 17) destinationPort else 0

    override fun equals(other: Any?): Boolean =
        other is IpRuleKey &&
            version == other.version &&
            protocol == other.protocol &&
            destinationPort == other.destinationPort &&
            uid == other.uid

    override fun hashCode(): Int {
        var result = version
        result = 31 * result + protocol
        result = 31 * result + destinationPort
        return 31 * result + uid
    }

    override fun toString(): String = "v$version p$protocol port=$destinationPort uid=$uid"
}
