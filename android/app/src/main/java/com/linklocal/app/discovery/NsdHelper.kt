package com.linklocal.app.discovery

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import java.net.Inet4Address
import java.net.InetAddress

/**
 * Finds LinkLocal hosts on the Wi-Fi network without typing an IP, using Android's
 * built-in Network Service Discovery (NSD, also known as mDNS / Bonjour).
 *
 *  Host:   register()        → announces "LinkLocal-K7P2QX" of type _linklocal._tcp on port 8888,
 *                              with the room ID and device name attached.
 *  Client: startDiscovery()  → Android reports each service it hears about (onServiceFound),
 *                              then we "resolve" it to get its IP, port and attributes.
 *
 * Android can resolve only one service at a time, so found services wait in a queue.
 */
class NsdHelper(context: Context, private val listener: Listener) {

  interface Listener {
    fun onHostFound(id: String, deviceName: String, ipAddress: String, port: Int, roomId: String)
    fun onHostLost(id: String)
    fun onDiscoveryError(message: String)
    fun onRegistrationError(message: String)
  }

  private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as NsdManager
  private val wifiManager =
      context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

  private var registrationListener: NsdManager.RegistrationListener? = null
  private var discoveryListener: NsdManager.DiscoveryListener? = null

  // Many phones drop multicast packets (which discovery uses) to save battery,
  // unless an app holds this lock while it searches.
  private var multicastLock: WifiManager.MulticastLock? = null

  private val resolveQueue = ArrayDeque<NsdServiceInfo>()
  private var resolving = false

  // ---------------------------------------------------------------- Host

  @Synchronized
  fun register(port: Int, roomId: String, deviceName: String) {
    unregister()
    val serviceInfo =
        NsdServiceInfo().apply {
          serviceName = "$NAME_PREFIX$roomId"
          serviceType = SERVICE_TYPE
          setPort(port)
          setAttribute(ATTR_ROOM_ID, roomId)
          setAttribute(ATTR_DEVICE_NAME, deviceName)
        }
    val newListener =
        object : NsdManager.RegistrationListener {
          override fun onServiceRegistered(info: NsdServiceInfo) {}

          override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
            listener.onRegistrationError(
                "Nearby devices can't find this host automatically (error $errorCode). " +
                    "They can still connect by typing the IP address.")
          }

          override fun onServiceUnregistered(info: NsdServiceInfo) {}

          override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) {}
        }
    registrationListener = newListener
    nsdManager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, newListener)
  }

  @Synchronized
  fun unregister() {
    registrationListener?.let { runCatching { nsdManager.unregisterService(it) } }
    registrationListener = null
  }

  // ---------------------------------------------------------------- Client

  @Synchronized
  fun startDiscovery() {
    stopDiscovery()
    multicastLock =
        wifiManager.createMulticastLock("linklocal-discovery").apply {
          setReferenceCounted(false)
          acquire()
        }

    val newListener =
        object : NsdManager.DiscoveryListener {
          override fun onDiscoveryStarted(serviceType: String) {}

          override fun onServiceFound(info: NsdServiceInfo) {
            if (info.serviceType.contains(SERVICE_TYPE_NAME)) enqueueResolve(info)
          }

          override fun onServiceLost(info: NsdServiceInfo) {
            listener.onHostLost(info.serviceName)
          }

          override fun onDiscoveryStopped(serviceType: String) {}

          override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            synchronized(this@NsdHelper) {
              discoveryListener = null
              releaseMulticastLock()
            }
            listener.onDiscoveryError("Could not search for hosts (error $errorCode).")
          }

          override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
    discoveryListener = newListener
    nsdManager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, newListener)
  }

  @Synchronized
  fun stopDiscovery() {
    discoveryListener?.let { runCatching { nsdManager.stopServiceDiscovery(it) } }
    discoveryListener = null
    resolveQueue.clear()
    releaseMulticastLock()
  }

  /** Called when the app closes: stop announcing and searching. */
  fun release() {
    unregister()
    stopDiscovery()
  }

  // ---------------------------------------------------------------- Resolving

  @Synchronized
  private fun enqueueResolve(info: NsdServiceInfo) {
    resolveQueue.addLast(info)
    if (!resolving) resolveNext()
  }

  @Synchronized
  private fun resolveNext() {
    val next = if (discoveryListener != null) resolveQueue.removeFirstOrNull() else null
    if (next == null) {
      resolving = false
      return
    }
    resolving = true
    @Suppress("DEPRECATION") // still works on all versions; the replacement needs Android 14+
    nsdManager.resolveService(
        next,
        object : NsdManager.ResolveListener {
          override fun onServiceResolved(info: NsdServiceInfo) {
            reportHost(info)
            resolveNext()
          }

          override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
            resolveNext() // skip it; it will be found again on the next search
          }
        })
  }

  private fun reportHost(info: NsdServiceInfo) {
    val ipAddress = ipv4Of(info)?.hostAddress ?: return
    val attributes = info.attributes
    // Prefer the attributes; fall back to the room ID inside the service name.
    val roomId =
        attributes[ATTR_ROOM_ID]?.let { String(it) }
            ?: ROOM_IN_NAME.find(info.serviceName)?.groupValues?.get(1)
            ?: return
    val deviceName = attributes[ATTR_DEVICE_NAME]?.let { String(it) } ?: info.serviceName
    listener.onHostFound(info.serviceName, deviceName, ipAddress, info.port, roomId)
  }

  private fun ipv4Of(info: NsdServiceInfo): InetAddress? =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        info.hostAddresses.firstOrNull { it is Inet4Address }
      } else {
        @Suppress("DEPRECATION") info.host
      }

  private fun releaseMulticastLock() {
    multicastLock?.let { if (it.isHeld) it.release() }
    multicastLock = null
  }

  companion object {
    private const val SERVICE_TYPE_NAME = "_linklocal"
    private const val SERVICE_TYPE = "_linklocal._tcp"
    private const val NAME_PREFIX = "LinkLocal-"
    private const val ATTR_ROOM_ID = "roomId"
    private const val ATTR_DEVICE_NAME = "name"
    private val ROOM_IN_NAME = Regex("LinkLocal-([A-Z0-9]{6})")
  }
}
