package io.github.hypertoolspro.compose.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.hypertoolspro.core.service.AppService
import io.github.hypertoolspro.utils.toBitmap

internal data class InstalledApp(
    val packageName: String,
    val appName: String,
    val isSystem: Boolean,
)

internal class InstalledAppsRepository(private val context: Context) {
    private val appService = AppService()

    fun needsAppListPermission(): Boolean = runCatching {
        context.packageManager.getPermissionInfo(APP_LIST_PERMISSION, 0).packageName == MIUI_PERMISSION_MANAGER
    }.getOrDefault(false) && context.checkSelfPermission(APP_LIST_PERMISSION) != PackageManager.PERMISSION_GRANTED

    fun cachedApps(): List<InstalledApp> = synchronized(cacheLock) { appCache }

    /**
     * 旧版自动规则/屏幕缺口选择器需要完整清单；新应用适配页的默认仓库会排除
     * SystemUI 等少数包，且不把 FLAG_UPDATED_SYSTEM_APP 归为系统应用。
     * 这里保持旧选择器的口径：跳过 disabled 和自身，含无桌面图标应用。
     */
    fun loadAllForSelection(forceRefresh: Boolean = false): List<InstalledApp> =
        synchronized(selectionCacheLock) {
            if (!forceRefresh && selectionAppCache.isNotEmpty()) return@synchronized selectionAppCache
            selectionAppCache = try {
                context.packageManager.getInstalledApplications(0)
                    .asSequence()
                    .filter { it.enabled && it.packageName != context.packageName }
                    .mapNotNull { app ->
                        val packageName = app.packageName ?: return@mapNotNull null
                        val appName = runCatching {
                            context.packageManager.getApplicationLabel(app).toString()
                        }.getOrDefault(packageName)
                        InstalledApp(
                            packageName = packageName,
                            appName = appName,
                            isSystem = (app.flags and (
                                ApplicationInfo.FLAG_SYSTEM or
                                    ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
                                )) != 0,
                        )
                    }
                    .sortedBy { it.appName.lowercase() }
                    .toList()
            } catch (_: Throwable) {
                emptyList()
            }
            selectionAppCache
        }

    fun load(forceRefresh: Boolean = false): List<InstalledApp> = synchronized(cacheLock) {
        if (!forceRefresh && appCache.isNotEmpty()) return@synchronized appCache
        appCache = appService.getInstalledApps(
            packageManager = context.packageManager,
            selfPackageName = context.packageName,
            includeSystem = true,
        ).mapNotNull { item ->
            val packageName = item["packageName"] as? String ?: return@mapNotNull null
            if (packageName in EXCLUDED_PACKAGES) return@mapNotNull null
            InstalledApp(
                packageName = packageName,
                appName = item["appName"] as? String ?: packageName,
                isSystem = item["isSystem"] as? Boolean ?: false,
            )
        }
        appCache
    }

    fun cachedIcon(packageName: String): ImageBitmap? = synchronized(iconCache) {
        iconCache[packageName]
    }

    fun loadIcon(packageName: String): ImageBitmap? {
        synchronized(iconCache) {
            if (iconCache.containsKey(packageName)) return iconCache[packageName]
        }
        // PackageManager / drawable 解码不能占用缓存锁，否则主线程 cachedIcon 也会被阻塞。
        val bitmap = runCatching {
            context.packageManager.getApplicationIcon(packageName).toBitmap(96).asImageBitmap()
        }.getOrNull()
        synchronized(iconCache) {
            iconCache[packageName] = bitmap
            while (iconCache.size > 512) iconCache.remove(iconCache.keys.first())
        }
        return bitmap
    }

    private companion object {
        const val APP_LIST_PERMISSION = "com.android.permission.GET_INSTALLED_APPS"
        const val MIUI_PERMISSION_MANAGER = "com.lbe.security.miui"
        val EXCLUDED_PACKAGES = setOf("com.android.providers.downloads.ui", "com.android.systemui")
        val cacheLock = Any()
        val selectionCacheLock = Any()
        var appCache: List<InstalledApp> = emptyList()
        var selectionAppCache: List<InstalledApp> = emptyList()
        val iconCache = LinkedHashMap<String, ImageBitmap?>(512, 0.75f, true)
    }
}
