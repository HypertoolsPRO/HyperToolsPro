package io.github.hypertoolspro.compose.service

import android.app.AppOpsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import io.github.hypertoolspro.utils.DevelopmentEnvironmentInfoProvider
import io.github.hypertoolspro.utils.RootShell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class OnboardingStatus(
    val lsposedActive: Boolean,
    val rootGranted: Boolean,
    val appListGranted: Boolean,
    val overlayGranted: Boolean,
    val usageAccessGranted: Boolean,
    val protocolVersion: Int,
    val androidSdkVersion: Int,
) {
    val requirementsMet: Boolean
        get() = lsposedActive && rootGranted && appListGranted &&
            protocolVersion >= 3 && androidSdkVersion >= 35
}

internal class OnboardingService(private val context: Context) {
    suspend fun checkStatus(): OnboardingStatus = withContext(Dispatchers.IO) {
        OnboardingStatus(
            lsposedActive = DevelopmentEnvironmentInfoProvider.isModuleActive(context),
            rootGranted = runCatching { RootShell.run("id").exitCode == 0 }.getOrDefault(false),
            appListGranted = hasAppListPermission(),
            overlayGranted = Settings.canDrawOverlays(context),
            usageAccessGranted = hasUsageAccess(),
            protocolVersion = Settings.System.getInt(
                context.contentResolver,
                "notification_focus_protocol",
                0,
            ),
            androidSdkVersion = Build.VERSION.SDK_INT,
        )
    }

    private fun hasUsageAccess(): Boolean = try {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        ops.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        ) == AppOpsManager.MODE_ALLOWED
    } catch (_: Throwable) {
        false
    }

    fun hasAppListPermission(): Boolean {
        if (!supportsMiuiAppListPermission()) return true
        return ContextCompat.checkSelfPermission(context, APP_LIST_PERMISSION) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun supportsMiuiAppListPermission(): Boolean = runCatching {
        context.packageManager.getPermissionInfo(APP_LIST_PERMISSION, 0).packageName == MIUI_PERMISSION_MANAGER
    }.getOrDefault(false)

    fun enableEmbeddedFocusUnlock() {
        XposedScopeService.requestScope(
            context,
            listOf(SYSTEM_UI_PACKAGE, XMSF_PACKAGE),
        ).getOrThrow()
    }

    companion object {
        const val APP_LIST_PERMISSION = "com.android.permission.GET_INSTALLED_APPS"
        private const val MIUI_PERMISSION_MANAGER = "com.lbe.security.miui"
        private const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        private const val XMSF_PACKAGE = "com.xiaomi.xmsf"
    }
}
