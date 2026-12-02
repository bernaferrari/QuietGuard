package com.bernaferrari.quietguard

import android.net.IpPrefix
import android.net.InetAddresses

internal fun ipPrefix(host: String, prefixLength: Int): IpPrefix =
    IpPrefix(InetAddresses.parseNumericAddress(host), prefixLength)
