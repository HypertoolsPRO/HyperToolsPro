package io.github.hypertoolspro.xposed.diagnostics

import android.os.Trace
import io.github.libxposed.api.XposedInterface.Chain
import io.github.libxposed.api.XposedInterface.ExceptionMode
import io.github.libxposed.api.XposedInterface.HookBuilder
import io.github.libxposed.api.XposedInterface.HookHandle
import io.github.libxposed.api.XposedInterface.Hooker
import io.github.libxposed.api.XposedModule
import io.github.hypertoolspro.xposed.ConfigManager
import io.github.hypertoolspro.xposed.HookFeatureGate
import java.lang.reflect.Executable
import java.util.HashMap

private data class InstalledHookKey(val owner: String, val executable: Executable)

/**
 * A hook handle that keeps the duplicate-install registry in sync. Dynamic features
 * (three-island, visibility, corner, etc.) unhook and later reinstall their hooks;
 * removing the registry entry on unhook makes that safe.
 */
private class ManagedHookHandle(
    private val delegate: HookHandle,
    private val key: InstalledHookKey,
) : HookHandle by delegate {
    override fun unhook() {
        delegate.unhook()
        synchronized(installedHooks) {
            if (installedHooks[key] === this) installedHooks.remove(key)
        }
    }

    override fun replaceHook(hooker: Hooker): HookHandle {
        val replacement = delegate.replaceHook(hooker)
        val wrapped = ManagedHookHandle(replacement, key)
        synchronized(installedHooks) {
            if (installedHooks[key] === this) installedHooks[key] = wrapped
        }
        return wrapped
    }
}

private val installedHooks = HashMap<InstalledHookKey, HookHandle>()

/** Same hook/priority/exception semantics; a single volatile check when capture is off. */
internal fun XposedModule.profiledHook(owner: String, executable: Executable): HookBuilder {
    val builder = hook(executable)
    val featureGate = HookFeatureGate.gateFor(owner)
    val label = "$owner:${executable.declaringClass.simpleName}.${executable.name}(${executable.parameterTypes.joinToString { it.simpleName }})"
    IslandPerformanceMonitor.register(label)
    return object : HookBuilder by builder {
        override fun setPriority(priority: Int): HookBuilder = apply { builder.setPriority(priority) }
        override fun setExceptionMode(mode: ExceptionMode): HookBuilder = apply { builder.setExceptionMode(mode) }
        override fun setId(id: String?): HookBuilder = apply { builder.setId(id) }
        override fun intercept(hooker: Hooker): HookHandle {
            val key = InstalledHookKey(owner, executable)
            synchronized(installedHooks) {
                // Instances are recreated when SystemUI reloads a plugin classloader and the
                // same feature attempts to install its hooks again. Never stack two copies of
                // the same owner on the same executable.
                installedHooks[key]?.let { return it }
                val handle = builder.intercept { chain ->
                    if (!ConfigManager.isIslandMasterEnabled() &&
                        owner != "IslandDispatcherHook" &&
                        owner != "WeatherBridgeHook"
                    ) {
                        return@intercept chain.proceed()
                    }
                    if (featureGate != null && !featureGate()) {
                        return@intercept chain.proceed()
                    }
                    val session = IslandPerformanceMonitor.currentSession
                        ?: return@intercept hooker.intercept(chain)
                    val timed = TimedChain(chain)
                    val tracing = Trace.isEnabled()
                    if (tracing) Trace.beginSection("HI:$label".take(127))
                    val start = System.nanoTime()
                    try {
                        hooker.intercept(timed)
                    } finally {
                        val end = System.nanoTime()
                        if (tracing) Trace.endSection()
                        // Diagnostics must never replace an original return value or exception.
                        runCatching {
                            IslandPerformanceMonitor.recordHook(session, label, start, end, timed.downstreamNanos)
                        }
                    }
                }
                return ManagedHookHandle(handle, key).also { installedHooks[key] = it }
            }
        }
    }
}

internal class TimedChain(
    private val original: Chain,
    private val clock: () -> Long = System::nanoTime,
) : Chain by original {
    var downstreamNanos = 0L
        private set

    private inline fun proceedTimed(block: () -> Any?): Any? {
        val start = clock()
        try {
            return block()
        } finally {
            downstreamNanos += clock() - start
        }
    }

    override fun proceed(): Any? = proceedTimed { original.proceed() }
    override fun proceed(args: Array<out Any?>): Any? = proceedTimed { original.proceed(args) }
    override fun proceedWith(thisObject: Any): Any? = proceedTimed { original.proceedWith(thisObject) }
    override fun proceedWith(thisObject: Any, args: Array<out Any?>): Any? =
        proceedTimed { original.proceedWith(thisObject, args) }
}
