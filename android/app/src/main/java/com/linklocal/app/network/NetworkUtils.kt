package com.linklocal.app.network

import java.net.Inet4Address
import java.net.NetworkInterface

/** Small helpers for reading this phone's network details. */
object NetworkUtils {

  /**
   * Returns this phone's IPv4 address on the local network (for example "192.168.1.24"),
   * or null if the phone is not on Wi-Fi and is not running a hotspot.
   *
   * We look at the network interfaces directly instead of asking WifiManager, because
   * WifiManager has no address when this phone is itself the hotspot.
   */
  fun getLocalIpAddress(): String? {
    val candidates = mutableListOf<Pair<String, String>>() // (interface name, ip)

    for (networkInterface in NetworkInterface.getNetworkInterfaces()) {
      if (!networkInterface.isUp || networkInterface.isLoopback) continue

      for (address in networkInterface.inetAddresses) {
        // Skip IPv6 and anything that isn't a private LAN address (e.g. mobile data).
        if (address is Inet4Address && address.isSiteLocalAddress) {
          candidates.add(networkInterface.name to address.hostAddress!!)
        }
      }
    }

    // Prefer Wi-Fi ("wlan0") or hotspot ("ap0", "swlan0") interfaces.
    val wifiOrHotspot = candidates.firstOrNull { (name, _) ->
      name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan")
    }
    return (wifiOrHotspot ?: candidates.firstOrNull())?.second
  }
}
