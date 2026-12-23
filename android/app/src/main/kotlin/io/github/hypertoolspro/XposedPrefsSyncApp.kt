package io.github.hypertoolspro

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.os.ParcelFileDescriptor
import android.util.Log
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.service.KeepIslandService
import io.github.hypertoolspro.data.IslandMaster
import io.github.hypertoolspro.data.RemotePrefsRouting
import io.github.hypertoolspro.pet.CatDenSettings
import io.github.hypertoolspro.pet.PetIslandNotification
import io.github.hypertoolspro.pet.PetModelStore
import io.github.hypertoolspro.pet.PetSceneRuntime
import io.github.hypertoolspro.pet.PetWidgetProvider
import com.dsh.pillmaster.ModuleText
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * 自定义 Application，负责将 Compose 端写入的兼容 SharedPreferences 镜像同步到
 * LSPosed 的 RemotePreferences，使 Hook 进程能读到最新配置。
 *
 * 架构参考 example/App.kt + example/MainActivity.kt：
 *   - App 端通过 [XposedServiceHelper] 获取 [XposedService]
 * RemotePreferences 在 hook 进程打开时会经 Binder 初始化整组数据，单组过大会触发
 * TransactionTooLarge/DeadObject。这里将配置拆为 core + shards，避免任何单个 prefs 组过大。
 */
class XposedPrefsSyncApp : Application(), XposedServiceHelper.OnServiceListener {

    private val configPrefs: SharedPreferences by lazy {
        getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
    }

    @Volatile
    private var xposedService: XposedService? = null

    /** Only the UI/configuration process may write RemotePreferences. */
    private var mainProcess = false

    private val syncLock = Any()
    private val syncExecutor = Executors.newSingleThreadScheduledExecutor()
    private val pendingKeys = linkedSetOf<String>()
    private var fullSyncPending = false
    private var syncScheduled = false
    private var syncRetries = 0

    private val islandMasterStorageKey = "${RemotePrefsRouting.KEY_PREFIX}${IslandMaster.PREF_KEY}"

    private val configPrefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        enqueueSync(key)
        if (Application.getProcessName() != packageName) return@OnSharedPreferenceChangeListener
        when {
            key == null -> PetIslandNotification.refresh(this)
            key == islandMasterStorageKey -> {
                if (!configPrefs.getBoolean(key, IslandMaster.DEFAULT)) {
                    PetIslandNotification.refresh(this)
                } else {
                    // SystemUI reloads after the master switch changes; repost the pet once it is back.
                    syncExecutor.schedule(
                        { PetIslandNotification.refresh(this) },
                        1500L,
                        TimeUnit.MILLISECONDS,
                    )
                }
            }
            key in petNotificationKeys -> PetIslandNotification.refresh(this)
        }
        if (key != null && key in petSceneKeys) {
            syncExecutor.schedule(
                { PetSceneRuntime.requestRecompute(this) },
                100L,
                TimeUnit.MILLISECONDS,
            )
        }
        if (key != null && key in petWidgetKeys) {
            PetWidgetProvider.requestUpdate(this)
        }
        if (key != null &&
            (key == "$KEEP_ISLAND_STORAGE_PREFIX" || key.startsWith("${KEEP_ISLAND_STORAGE_PREFIX}_"))
        ) {
            // KeepIslandService.refresh() is also called by the settings page
            // immediately, before this app has finished writing RemotePreferences.
            // Refresh once more after the pending write batch.
            syncExecutor.schedule(
                { KeepIslandService.refresh(this) },
                600L,
                TimeUnit.MILLISECONDS,
            )
        }
    }

    private val petNotificationKeys = setOf(
        CatDenSettings.MODEL_ID, CatDenSettings.SHOW_ON_ISLAND, CatDenSettings.DISPLAY_MODE,
        CatDenSettings.EXPANDABLE, CatDenSettings.HIDE_ON_LOCKSCREEN,
        CatDenSettings.SHOW_NOTIFICATION_CENTER,
        CatDenSettings.QUIET, "pref_locale",
        CatDenSettings.FIXED_WIDTH_ENABLED,
        IslandMaster.PREF_KEY,
    ).mapTo(hashSetOf()) { "${RemotePrefsRouting.KEY_PREFIX}$it" }

    private val petSceneKeys = setOf(
        CatDenSettings.MODEL_ID,
        CatDenSettings.SCENES,
        CatDenSettings.RANDOM_SWITCH_MODEL,
        CatDenSettings.DISPLAY_MODE,
        CatDenSettings.SHOW_ON_ISLAND,
    ).mapTo(hashSetOf()) { "${RemotePrefsRouting.KEY_PREFIX}$it" }

    private val petWidgetKeys = setOf(
        CatDenSettings.WIDGET_HOME_ENABLED,
        CatDenSettings.WIDGET_ASSISTANT_ENABLED,
        CatDenSettings.WIDGET_ACTIVE,
        "pref_locale",
    ).mapTo(hashSetOf()) { "${RemotePrefsRouting.KEY_PREFIX}$it" }

    override fun onCreate() {
        super.onCreate()
        mainProcess = Application.getProcessName() == packageName
        AppText.init(this)
        ModuleText.setLocalizer { source -> AppText.tr(source) }
        if (mainProcess) {
            val petPrefs = FlutterPrefsRepository(this)
            if (!petPrefs.getBoolean(CatDenSettings.RESTORE_KEEP_MODE_V1, false)) {
                // Undo the previous forced "separate only" mode and bring the
                // original always-on-island pet display back once.
                petPrefs.putString(CatDenSettings.DISPLAY_MODE, CatDenSettings.KEEP)
                petPrefs.putBoolean(CatDenSettings.SHOW_ON_ISLAND, true)
                petPrefs.putBoolean(IslandMaster.PREF_KEY, true)
                petPrefs.putBoolean(CatDenSettings.RESTORE_KEEP_MODE_V1, true)
            }
            if (!petPrefs.getBoolean(CatDenSettings.RANDOM_OFF_DEFAULT_V1, false)) {
                // Random switching must start disabled. Reset the value once on
                // upgrade so old experiments do not leave the merged switch on.
                petPrefs.putBoolean(CatDenSettings.RANDOM_SWITCH_MODEL, false)
                petPrefs.remove("pref_cat_den_auto_switch_model")
                petPrefs.putBoolean(CatDenSettings.RANDOM_OFF_DEFAULT_V1, true)
            }
        }
        AppLocaleController.apply(
            this,
            configPrefs.getString("flutter.pref_locale", "").orEmpty(),
        )
        // The screen-recorder control service runs in a separate process and has no
        // reason to own the configuration sync. Letting it register here would make it
        // full-sync its potentially stale SharedPreferences copy back into
        // RemotePreferences, undoing changes made by the UI process (for example the
        // pet/keep-island switches).
        if (mainProcess) {
            XposedServiceHelper.registerListener(this)
            configPrefs.registerOnSharedPreferenceChangeListener(configPrefsListener)
            // Also cancels a stale independent pet-island notification when
            // the pet is back in the always-on island. Retry once after the
            // old SystemUI hook has had time to be replaced.
            PetIslandNotification.refresh(this)
            PetSceneRuntime.requestRecompute(this)
            syncExecutor.schedule(
                { PetIslandNotification.refresh(this) },
                3000L,
                TimeUnit.MILLISECONDS,
            )
            PetWidgetProvider.requestUpdateIfVersionChanged(this)
            syncExecutor.execute { PetModelStore(this).seedBuiltInModels() }
        }
    }

    override fun onTerminate() {
        if (mainProcess) {
            configPrefs.unregisterOnSharedPreferenceChangeListener(configPrefsListener)
            xposedService = null
            ServiceState.markNotReady()
            syncExecutor.shutdownNow()
        }
        super.onTerminate()
    }

    // ── XposedService 回调 ────────────────────────────────────────────────────

    override fun onServiceBind(service: XposedService) {
        if (!mainProcess) return
        synchronized(syncLock) { xposedService = service }
        ServiceState.markReady(service.apiVersion, service.frameworkName, service.frameworkVersion)
        Log.d(TAG, "XposedService bound, syncing sharded prefs")
        enqueueSync(null)
        ServiceState.notifyReady()
        PetSceneRuntime.requestRecompute(this)
    }

    override fun onServiceDied(service: XposedService) {
        if (!mainProcess) return
        synchronized(syncLock) {
            if (xposedService !== service) return
            xposedService = null
        }
        ServiceState.markNotReady()
        Log.d(TAG, "XposedService died")
    }

    // ── 同步实现 ──────────────────────────────────────────────────────────────

    private fun enqueueSync(key: String?) {
        if (key != null && !shouldSyncKey(key)) return
        synchronized(syncLock) {
            if (xposedService == null || syncExecutor.isShutdown) return
            if (key == null) fullSyncPending = true else pendingKeys += key
            syncRetries = 0
            scheduleSyncLocked(delayMillis = 20L)
        }
    }

    private fun scheduleSyncLocked(delayMillis: Long) {
        if (syncScheduled || syncExecutor.isShutdown) return
        syncScheduled = true
        syncExecutor.schedule(::flushRemotePrefs, delayMillis, TimeUnit.MILLISECONDS)
    }

    private fun flushRemotePrefs() {
        val batch = synchronized(syncLock) {
            syncScheduled = false
            val service = xposedService
            val keys = pendingKeys.toList()
            pendingKeys.clear()
            val full = fullSyncPending
            fullSyncPending = false
            service?.let { Triple(it, full, keys) }
        } ?: return
        val (service, full, keys) = batch
        try {
            if (full) {
                syncAllIfChanged(service, configPrefs)
            } else if (keys.isNotEmpty()) {
                val source = configPrefs.all
                invalidateRemoteDigest(service)
                for ((name, group) in keys.groupBy(::remotePrefsNameForKey)) {
                    if (xposedService !== service) return
                    val editor = service.getRemotePreferences(name).edit()
                        ?: error("remote editor unavailable for $name")
                    for (key in group) {
                        check(writeValue(editor, key, source[key])) { "unsupported preference value for $key" }
                    }
                    check(editor.commit()) { "remote commit failed for $name" }
                }
            }
        } catch (e: Exception) {
            synchronized(syncLock) {
                if (xposedService === service) {
                    fullSyncPending = true
                    if (syncRetries < 3) {
                        syncRetries++
                        scheduleSyncLocked(delayMillis = 500L * syncRetries)
                    }
                }
            }
            Log.w(TAG, "Remote preferences sync failed", e)
        }
    }

    fun requestScope(packages: List<String>) {
        val service = xposedService ?: throw IllegalStateException("XposedService is not ready")
        requestScope(service, packages) {}
    }

    internal fun publishPetModel(name: String, input: InputStream) {
        val service = xposedService ?: error("XposedService is not ready")
        ParcelFileDescriptor.AutoCloseOutputStream(service.openRemoteFile(name)).use { output ->
            output.channel.position(0)
            val size = input.copyTo(output)
            output.channel.truncate(size)
        }
    }

    internal fun removePetModel(name: String) {
        runCatching { xposedService?.deleteRemoteFile(name) }
            .onFailure { Log.w(TAG, "Could not remove remote pet model", it) }
    }

    fun requestScope(
        packages: List<String>,
        onResult: (Result<List<String>>) -> Unit,
    ) {
        val service = xposedService
        if (service == null) {
            onResult(Result.failure(IllegalStateException("XposedService is not ready")))
            return
        }
        requestScope(service, packages, onResult)
    }

    private fun requestScope(
        service: XposedService,
        packages: List<String>,
        onResult: (Result<List<String>>) -> Unit,
    ) {
        val currentScope = service.scope.toSet()
        val missingPackages = packages.filterNot { it in currentScope }
        if (missingPackages.isEmpty()) {
            Log.d(TAG, "scope already granted: $packages")
            onResult(Result.success(service.scope))
            return
        }

        service.requestScope(missingPackages, object : XposedService.OnScopeEventListener {
            override fun onScopeRequestApproved(scope: List<String>) {
                Log.d(TAG, "scope request approved: $scope")
                onResult(Result.success(scope))
            }

            override fun onScopeRequestFailed(message: String) {
                Log.w(TAG, "scope request failed: $message")
                onResult(Result.failure(IllegalStateException(message)))
            }
        })
    }

    fun getCurrentScope(): List<String> {
        val service = xposedService ?: throw IllegalStateException("XposedService is not ready")
        return service.scope
    }

    fun getFrameworkInfo(): Map<String, Any> {
        val service = xposedService ?: throw IllegalStateException("XposedService is not ready")
        return mapOf(
            "apiVersion" to service.apiVersion,
            "frameworkName" to service.frameworkName,
            "frameworkVersion" to service.frameworkVersion,
            "frameworkVersionCode" to service.frameworkVersionCode,
            "scope" to service.scope
        )
    }

    private fun syncAllIfChanged(service: XposedService, src: SharedPreferences) {
        val source = src.all.filterKeys(::shouldSyncKey)
        val digest = configDigest(source)
        val meta = service.getRemotePreferences(REMOTE_PREFS_META)
        if (meta.getInt(META_FORMAT_VERSION, 0) == SYNC_FORMAT_VERSION &&
            meta.getString(META_CONFIG_DIGEST, null) == digest
        ) {
            Log.d(TAG, "config unchanged, skipped full sync (${source.size} keys)")
            return
        }

        val grouped = source.entries.groupBy({ remotePrefsNameForKey(it.key) }, { it })
        var changedGroups = 0
        for (prefsName in allRemotePrefsNames()) {
            if (xposedService !== service) return
            val entries = grouped[prefsName].orEmpty()
            if (syncGroupDiff(service, prefsName, entries)) changedGroups++
        }
        if (xposedService !== service) return
        updateRemoteDigest(service, digest)
        Log.d(TAG, "diff sync done: ${source.size} keys, $changedGroups changed groups")
    }

    private fun syncGroupDiff(
        service: XposedService,
        prefsName: String,
        entries: List<Map.Entry<String, Any?>>,
    ): Boolean {
        val remote = service.getRemotePreferences(prefsName)
        val current = remote.all
        val target = entries.associate { it.key to it.value }
        val removedKeys = current.keys - target.keys
        val changedEntries = target.filter { (key, value) -> current[key] != value }
        if (removedKeys.isEmpty() && changedEntries.isEmpty()) return false

        val editor = remote.edit() ?: error("remote editor unavailable for $prefsName")
        removedKeys.forEach(editor::remove)
        for ((key, value) in changedEntries) {
            check(writeValue(editor, key, value)) { "unsupported preference value for $key" }
        }
        check(editor.commit()) { "remote commit failed for $prefsName" }
        Log.d(
            TAG,
            "diff synced $prefsName: ${changedEntries.size} changed, ${removedKeys.size} removed",
        )
        return true
    }

    private fun updateRemoteDigest(service: XposedService, digest: String) {
        val editor = service.getRemotePreferences(REMOTE_PREFS_META).edit()
            ?: error("remote metadata editor unavailable")
        editor.putInt(META_FORMAT_VERSION, SYNC_FORMAT_VERSION)
        editor.putString(META_CONFIG_DIGEST, digest)
        check(editor.commit()) { "remote metadata commit failed" }
    }

    private fun invalidateRemoteDigest(service: XposedService) {
        val editor = service.getRemotePreferences(REMOTE_PREFS_META).edit()
            ?: error("remote metadata editor unavailable")
        editor.remove(META_CONFIG_DIGEST)
        check(editor.commit()) { "remote metadata invalidation failed" }
    }

    private fun configDigest(values: Map<String, *>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        values.asSequence()
            .filter { shouldSyncKey(it.key) }
            .sortedBy { it.key }
            .forEach { (key, value) ->
                updateDigestPart(digest, key)
                when (value) {
                    is Boolean -> updateDigestPart(digest, "b:$value")
                    is Int -> updateDigestPart(digest, "i:$value")
                    is Long -> updateDigestPart(digest, "l:$value")
                    is Float -> updateDigestPart(digest, "f:${value.toRawBits()}")
                    is String -> updateDigestPart(digest, "s:$value")
                    is Set<*> -> {
                        updateDigestPart(digest, "set")
                        value.filterIsInstance<String>().sorted().forEach {
                            updateDigestPart(digest, it)
                        }
                    }
                    null -> updateDigestPart(digest, "null")
                    else -> updateDigestPart(digest, "unsupported:${value::class.java.name}:$value")
                }
            }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun updateDigestPart(digest: MessageDigest, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        digest.update((bytes.size ushr 24).toByte())
        digest.update((bytes.size ushr 16).toByte())
        digest.update((bytes.size ushr 8).toByte())
        digest.update(bytes.size.toByte())
        digest.update(bytes)
    }

    private fun allRemotePrefsNames(): List<String> = buildList(RemotePrefsRouting.SHARD_COUNT + 1) {
        add(RemotePrefsRouting.CORE_NAME)
        for (index in 0 until RemotePrefsRouting.SHARD_COUNT) add(RemotePrefsRouting.shardName(index))
    }

    private fun writeValue(editor: SharedPreferences.Editor, key: String, value: Any?): Boolean {
        when (value) {
            is Boolean -> editor.putBoolean(key, value)
            is Int     -> editor.putInt(key, value)
            is Long    -> editor.putLong(key, value)
            is Float   -> editor.putFloat(key, value)
            is String  -> editor.putString(key, value)
            is Set<*>  -> {
                if (value.any { it !is String }) return false
                editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
            null       -> editor.remove(key)
            else       -> return false
        }
        return true
    }

    private fun shouldSyncKey(key: String): Boolean {
        if (!key.startsWith(RemotePrefsRouting.KEY_PREFIX)) return false
        val rawKey = key.removePrefix(RemotePrefsRouting.KEY_PREFIX)
        if (!rawKey.startsWith("pref_")) return false
        return rawKey != "pref_onboarding_completed" &&
            rawKey != "pref_config_app_version" &&
            rawKey != "pref_config_schema_version"
    }

    private fun remotePrefsNameForKey(key: String): String =
        RemotePrefsRouting.nameForKey(key.removePrefix(RemotePrefsRouting.KEY_PREFIX))

    companion object {
        private const val TAG = "HyperTools[App]"
        private const val KEEP_ISLAND_STORAGE_PREFIX = "flutter.pref_keep_island"
        private const val LEGACY_PREFS_NAME = "FlutterSharedPreferences"
        private const val REMOTE_PREFS_META = "HyperToolsXposedMeta"
        private const val META_FORMAT_VERSION = "sync_format_version"
        private const val META_CONFIG_DIGEST = "config_digest"
        private const val SYNC_FORMAT_VERSION = 2

        private object ServiceState {
            @Volatile private var serviceReady = false
            @Volatile private var apiVersion: Int = 0
            @Volatile private var frameworkName: String = ""
            @Volatile private var frameworkVersion: String = ""
            @Suppress("PLATFORM_CLASS_MAPPED_TO_KOTLIN")
            private val serviceReadyLock = Object()

            fun isReady(): Boolean = serviceReady

            fun getApiVersion(): Int = apiVersion

            fun getFrameworkName(): String = frameworkName

            fun getFrameworkVersion(): String = frameworkVersion

            fun markReady(newApiVersion: Int, newFrameworkName: String, newFrameworkVersion: String) {
                apiVersion = newApiVersion
                frameworkName = newFrameworkName
                frameworkVersion = newFrameworkVersion
                serviceReady = true
            }

            fun markNotReady() {
                serviceReady = false
                apiVersion = 0
                frameworkName = ""
                frameworkVersion = ""
            }

            fun notifyReady() {
                synchronized(serviceReadyLock) { serviceReadyLock.notifyAll() }
            }

            fun awaitReady(timeoutMs: Long): Boolean {
                if (isReady()) return true
                synchronized(serviceReadyLock) {
                    if (!isReady()) {
                        try {
                            serviceReadyLock.wait(timeoutMs)
                        } catch (_: InterruptedException) {
                        }
                    }
                }
                return isReady()
            }
        }

        fun isReady(): Boolean = ServiceState.isReady()

        fun getApiVersion(): Int = ServiceState.getApiVersion()

        fun getFrameworkName(): String = ServiceState.getFrameworkName()

        fun getFrameworkVersion(): String = ServiceState.getFrameworkVersion()

        fun awaitReady(timeoutMs: Long = 1500): Boolean = ServiceState.awaitReady(timeoutMs)

        /**
         * Re-assert the UI process's local configuration against RemotePreferences.
         * Used when entering the pet/keep-island settings so a stale snapshot from
         * another process cannot keep old visual switches active.
         */
        fun requestRemoteSync(context: Context) {
            if (Application.getProcessName() != context.packageName) return
            val app = context.applicationContext as? XposedPrefsSyncApp ?: return
            app.enqueueSync(null)
        }
    }
}
