package com.bernaferrari.quietguard.ui.screens

internal fun isLiteralAddress(value: String): Boolean {
    if (value.length !in 2..45) return false
    if (':' !in value) return isIpv4Literal(value)

    // A trailing dotted quad occupies two IPv6 groups.
    val groups = if ('.' in value) {
        val tail = value.substringAfterLast(':')
        if (!isIpv4Literal(tail)) return false
        value.dropLast(tail.length) + "0:0"
    } else value

    val sides = groups.split("::")
    if (sides.size > 2) return false
    val explicit = sides.filter { it.isNotEmpty() }.flatMap { it.split(':') }
    if (explicit.any { it.length !in 1..4 || !it.all(::isHexDigit) }) return false
    return if (sides.size == 2) explicit.size < 8 else explicit.size == 8
}

private fun isHexDigit(char: Char): Boolean =
    char in '0'..'9' || char in 'a'..'f' || char in 'A'..'F'

private fun isIpv4Literal(value: String): Boolean {
    val octets = value.split('.')
    return octets.size == 4 && octets.all { octet ->
        octet.length in 1..3 && octet.all { it in '0'..'9' } &&
            (octet.length == 1 || octet.first() != '0') && octet.toInt() <= 255
    }
}
