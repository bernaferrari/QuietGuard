package com.bernaferrari.quietguard.platform

internal expect suspend fun encryptSocks5Credentials(username: String, password: String): String

internal expect suspend fun removeLegacySocks5Credentials()
