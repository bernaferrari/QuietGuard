package com.bernaferrari.quietguard.platform

// The demo has no proxy. Never store real credentials in browser preferences.
internal actual suspend fun encryptSocks5Credentials(username: String, password: String): String = ""

internal actual suspend fun removeLegacySocks5Credentials() = Unit
