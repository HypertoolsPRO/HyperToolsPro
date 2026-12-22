package com.dsh.pillmaster

import com.hyperlyric.status.common.hook.HookBridge
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import java.lang.reflect.Method

/** Adapter from HyperBar's framework-neutral HookBridge to this module's classic bridge. */
internal object HyperBarHookBackend : HookBridge.HookBackend {
    override val frameworkInfo: String = "libxposed classic"

    private fun hook(method: Method, cb: XC_MethodHook): Boolean {
        return try {
            val handle = XposedBridge.hookMethod(method, cb)
            if (handle == null) false else {
                HookBridge.trackUnhook { handle.unhook() }
                true
            }
        } catch (t: Throwable) {
            HookBridge.logError("hook ${method.declaringClass.simpleName}.${method.name}", t)
            false
        }
    }

    override fun hookAfter(method: Method, callback: (Any?, List<Any?>) -> Unit): Boolean =
        hook(method, object : XC_MethodHook() {
            override fun afterHookedMethod(param: XC_MethodHook.MethodHookParam) {
                if (param.hasThrowable()) return
                try {
                    callback(param.thisObject, param.args?.toList() ?: emptyList())
                } catch (t: Throwable) {
                    HookBridge.logError("after ${method.name}", t)
                }
            }
        })

    override fun hookBeforeSkip(method: Method, shouldSkipOriginal: (Any?, List<Any?>) -> Boolean): Boolean =
        hook(method, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: XC_MethodHook.MethodHookParam) {
                try {
                    if (shouldSkipOriginal(param.thisObject, param.args?.toList() ?: emptyList())) {
                        param.result = null
                    }
                } catch (t: Throwable) {
                    HookBridge.logError("before ${method.name}", t)
                }
            }
        })

    override fun hookReplace(method: Method, replacement: (Any?, List<Any?>) -> Any?): Boolean =
        hook(method, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: XC_MethodHook.MethodHookParam) {
                try {
                    param.result = replacement(param.thisObject, param.args?.toList() ?: emptyList())
                } catch (t: Throwable) {
                    HookBridge.logError("replace ${method.name}", t)
                }
            }
        })

    override fun hookAround(
        method: Method,
        before: (Any?, List<Any?>) -> Any?,
        after: (Any?, List<Any?>, Any) -> Unit
    ): Boolean = hook(method, object : XC_MethodHook() {
        override fun beforeHookedMethod(param: XC_MethodHook.MethodHookParam) {
            try {
                val token = before(param.thisObject, param.args?.toList() ?: emptyList())
                if (token != null) param.setObjectExtra("hyperbar_around", token)
            } catch (t: Throwable) {
                HookBridge.logError("around-before ${method.name}", t)
            }
        }

        override fun afterHookedMethod(param: XC_MethodHook.MethodHookParam) {
            val token = param.getObjectExtra("hyperbar_around") ?: return
            param.setObjectExtra("hyperbar_around", null)
            try {
                after(param.thisObject, param.args?.toList() ?: emptyList(), token)
            } catch (t: Throwable) {
                HookBridge.logError("around-after ${method.name}", t)
            }
        }
    })

    override fun log(msg: String) {
        XposedBridge.log("[HyperBar] $msg")
    }

    override fun logError(msg: String, t: Throwable) {
        XposedBridge.log("[HyperBar] ERROR $msg: $t")
    }
}
