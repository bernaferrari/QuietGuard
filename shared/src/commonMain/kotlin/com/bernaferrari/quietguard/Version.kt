package com.bernaferrari.quietguard

class Version(version: String) : Comparable<Version> {
    private val normalized: String
    private val release: List<Int>
    private val prerelease: String?

    init {
        normalized = version.trim().removePrefix("v")
        val parts = normalized.split('-', limit = 2)
        val stable = parts[0]
        prerelease = parts.getOrNull(1)?.takeIf { it.isNotEmpty() }
        require(stable.isNotEmpty() && stable.split('.').all { it.isNotEmpty() && it.all(Char::isDigit) }) {
            "Invalid version: $version"
        }
        require(parts.size == 1 || prerelease != null) { "Invalid version: $version" }
        release = stable.split('.').map { it.toInt() }
    }

    override fun compareTo(other: Version): Int {
        val length = maxOf(release.size, other.release.size)
        for (i in 0 until length) {
            val lhs = release.getOrNull(i) ?: 0
            val rhs = other.release.getOrNull(i) ?: 0
            if (lhs < rhs) return -1
            if (lhs > rhs) return 1
        }
        return comparePrerelease(other)
    }

    private fun comparePrerelease(other: Version): Int =
        when {
            prerelease == null && other.prerelease == null -> 0
            prerelease == null -> 1
            other.prerelease == null -> -1
            else -> comparePrereleaseIdentifiers(prerelease, other.prerelease)
        }

    private fun comparePrereleaseIdentifiers(lhs: String, rhs: String): Int {
        val left = lhs.split('.')
        val right = rhs.split('.')
        for (i in 0 until maxOf(left.size, right.size)) {
            val a = left.getOrNull(i) ?: return -1
            val b = right.getOrNull(i) ?: return 1
            val numericA = a.toIntOrNull()
            val numericB = b.toIntOrNull()
            val compared =
                when {
                    numericA != null && numericB != null -> numericA.compareTo(numericB)
                    numericA != null -> -1
                    numericB != null -> 1
                    else -> a.compareTo(b)
                }
            if (compared != 0) return compared
        }
        return 0
    }

    override fun toString(): String = normalized
}
