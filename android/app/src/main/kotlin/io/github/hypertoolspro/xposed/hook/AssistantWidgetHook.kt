package io.github.hypertoolspro.xposed.hook

import android.app.Application
import android.util.Log
import io.github.hypertoolspro.xposed.hook.assistant.AssistantWidgetFeature
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam

/**
 * Exposes the standard Android AppWidget picker inside HyperOS Smart Assistant
 * (the negative screen) for a narrowly selected package.
 *
 * The target picker implementation is owned by com.miui.personalassistant.
 */
object AssistantWidgetHook : BaseHook() {
    private const val TAG = "HyperTools[AssistantWidget]"
    private const val APP = "com.miui.personalassistant"

    override fun getTag() = TAG

    override fun onInit(module: XposedModule, param: PackageLoadedParam) {
        if (param.packageName != APP) return
        val loader = param.defaultClassLoader
        val applicationClass = loader.loadClass("$APP.PAApplication")
        val onCreate = applicationClass.getDeclaredMethod("onCreate")
        module.hook(onCreate).setId("ht_assistant_widget_startup").intercept { chain ->
            runCatching {
                AssistantWidgetFeature.install(module, loader, chain.thisObject as Application)
            }.onFailure {
                Log.w(TAG, "Personal Assistant widget hooks unavailable", it)
            }
            chain.proceed()
        }
    }
}
