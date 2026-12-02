package com.bernaferrari.quietguard.service

/** Owns at most one tunnel resource and closes superseded resources exactly once. */
internal class TunnelOwner<T : Any>(private val close: (T) -> Unit) {
    @Volatile
    var current: T? = null
        private set

    @Synchronized
    fun replace(establish: () -> T): T {
        val old = current
        val next = establish()
        current = next
        old?.let(close)
        return next
    }

    @Synchronized
    fun release() {
        val old = current
        current = null
        old?.let(close)
    }
}
