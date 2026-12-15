package com.linklocal.app.bridge

import android.os.Build
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReactContextBaseJavaModule
import com.facebook.react.bridge.ReactMethod
import com.linklocal.app.network.NetworkUtils

/**
 * The bridge between JavaScript and Kotlin.
 *
 * JavaScript reaches this class as `NativeModules.LinkLocal` (the name comes from [getName]).
 * Every function marked with @ReactMethod can be called from JavaScript.
 * A function that returns data takes a [Promise] as its last parameter:
 * call promise.resolve(...) for success or promise.reject(...) for an error,
 * and JavaScript receives it as an awaited result or a thrown error.
 */
class LinkLocalModule(reactContext: ReactApplicationContext) :
    ReactContextBaseJavaModule(reactContext) {

  override fun getName(): String = NAME

  /** JS: `await LinkLocal.getDeviceInfo()` → { deviceName, ipAddress } */
  @ReactMethod
  fun getDeviceInfo(promise: Promise) {
    try {
      // Arguments.createMap() builds an object that arrives in JS as a plain JS object.
      val info = Arguments.createMap()
      info.putString("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}")
      info.putString("ipAddress", NetworkUtils.getLocalIpAddress()) // null if no Wi-Fi/hotspot
      promise.resolve(info)
    } catch (e: Exception) {
      promise.reject("E_DEVICE_INFO", "Could not read device info: ${e.message}", e)
    }
  }

  companion object {
    const val NAME = "LinkLocal"
  }
}
