package com.bernaferrari.quietguard.platform

private var memoryCredentials = "" to ""

actual suspend fun writeSocks5Credentials(username: String, password: String) {
    memoryCredentials = username to password
}
