package com.linklocal.app.bridge

import com.facebook.react.BaseReactPackage
import com.facebook.react.bridge.NativeModule
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.module.model.ReactModuleInfo
import com.facebook.react.module.model.ReactModuleInfoProvider
import com.facebook.react.uimanager.ViewManager
import com.linklocal.app.video.VideoViewManager

/**
 * Tells React Native which native modules this app provides.
 * It is registered once in MainApplication. React Native creates the module
 * the first time JavaScript uses it (lazy loading).
 */
class LinkLocalPackage : BaseReactPackage() {

  /** Native UI components: the video view. */
  override fun createViewManagers(
      reactContext: ReactApplicationContext
  ): List<ViewManager<in Nothing, in Nothing>> = listOf(VideoViewManager())

  /** Called by React Native with a module name; we return our module when the name matches. */
  override fun getModule(name: String, reactContext: ReactApplicationContext): NativeModule? =
      if (name == LinkLocalModule.NAME) LinkLocalModule(reactContext) else null

  /** Describes our module so React Native knows it exists before creating it. */
  override fun getReactModuleInfoProvider() = ReactModuleInfoProvider {
    mapOf(
        LinkLocalModule.NAME to
            ReactModuleInfo(
                name = LinkLocalModule.NAME,
                className = LinkLocalModule::class.java.name,
                canOverrideExistingModule = false,
                needsEagerInit = false,
                isCxxModule = false,
                isTurboModule = false, // a classic module; React Native's interop layer runs it
            ))
  }
}
