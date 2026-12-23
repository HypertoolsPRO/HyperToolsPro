package io.github.hypertoolspro.xposed.hook.assistant

import io.github.hypertoolspro.xposed.ConfigManager
import io.github.hypertoolspro.pet.PetWidgetProvider
import io.github.hypertoolspro.pet.CatDenSettings
import io.github.hypertoolspro.R
import java.lang.ref.WeakReference
import android.content.ComponentName
import android.app.Activity
import android.app.Application
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Process
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.View.MeasureSpec
import android.widget.RemoteViews
import android.widget.Toast
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Method
import java.util.Locale
import java.util.UUID
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * Narrowly scoped Smart Assistant (negative screen) integration for HyperToolsPro.
 *
 * The implementation uses the classes exposed by the exact Smart Assistant
 * version supplied for this device. Unsupported versions are left untouched.
 */
internal object AssistantWidgetFeature {
    private const val APP = "com.miui.personalassistant"
    private const val TARGET = "io.github.hypertoolspro"
    private const val SUPPORTED_VERSION = 2541910L
    private const val TAG = "HyperToolsAssistantWidget"
    private const val EXTRA_LOCAL = "io.github.hypertoolspro.assistant.local_widgets"
    private const val PREVIEW_PREFIX = "hypertools-widget-preview:"

    private data class Candidate(
        val info: AppWidgetProviderInfo,
        val style: Int,
        val columns: Int,
        val rows: Int,
        val widthPx: Int,
        val heightPx: Int,
        val label: String,
        val appLabel: String,
    )

    private class Preview(val candidate: Candidate, var bitmap: Bitmap? = null)

    fun install(module: XposedModule, loader: ClassLoader, app: Application) {
        val code = runCatching { app.packageManager.getPackageInfo(APP, 0).longVersionCode }.getOrNull()
        if (code != SUPPORTED_VERSION) {
            Log.i(TAG, "unsupported Personal Assistant version: $code")
            return
        }
        val picker = PickerHooks(loader)
        val details = DetailsHooks(loader)
        runCatching { details.install(module, picker::collect) }
            .onFailure { Log.w(TAG, "widget detail hooks unavailable", it) }
        runCatching { picker.install(module, details) }
            .onFailure { Log.w(TAG, "widget list hooks unavailable", it) }
        runCatching { HomeEntryHooks(loader).install(module) }
            .onFailure { Log.w(TAG, "negative-screen entry unavailable", it) }
        Log.i(TAG, "Personal Assistant widget hooks installed")
    }

    private object RowFactory {
        fun create(loader: ClassLoader, activity: Activity, count: Int): Any {
            val type = loader.loadClass("$APP.picker.business.list.bean.PickerListAppData")
            val constructor = type.getConstructor(
                String::class.java, String::class.java, String::class.java, Int::class.javaPrimitiveType,
                String::class.java, String::class.java, Int::class.javaPrimitiveType, String::class.java,
                Drawable::class.java, Int::class.javaPrimitiveType,
            )
            val appIcon = runCatching { activity.packageManager.getApplicationIcon(TARGET) }
                .getOrElse { activity.packageManager.defaultActivityIcon }
            val appName = activity.packageManager.getApplicationLabel(activity.packageManager.getApplicationInfo(TARGET, 0)).toString()
            return constructor.newInstance("1", TARGET, appName, 0, null, "", count, appName, appIcon, 0)
        }

        fun packageName(loader: ClassLoader, row: Any): String? = runCatching {
            val type = loader.loadClass("$APP.picker.business.list.bean.PickerListAppData")
            type.getMethod("getAppPackage").invoke(row) as? String
        }.getOrNull()
    }

    private class PickerHooks(private val loader: ClassLoader) {
        private val fragmentType = loader.loadClass("$APP.picker.business.list.fragment.PickerAppListFragment")
        private val rowType = loader.loadClass("$APP.picker.business.list.bean.PickerListAppData")
        private val adapterType = loader.loadClass("$APP.picker.business.list.adapter.PickerAppListAdapter")
        private val activityType = loader.loadClass("$APP.picker.business.home.pages.PickerHomeActivity")
        private val getActivity = fragmentType.getMethod("getPickerActivity")
        private val getAdapter = fragmentType.getMethod("getMPickerListAdapter")
        private val getModel = fragmentType.getMethod("getMPickerListViewModel")
        private val getData = getModel.returnType.getMethod("getMData")
        private val submit = adapterType.getMethod("submitList", List::class.java)
        private val openSource = activityType.getMethod("getOpenSource")
        private val setAdapterData = fragmentType.getMethod("setAdapterData", List::class.java)
        private val onAllDataLoaded = fragmentType.getMethod("onAllDataLoaded")
        private val showEmpty = fragmentType.getMethod("showEmpty")
        private val onItemClick = fragmentType.getMethod("onItemClick", Int::class.javaPrimitiveType, rowType)

        private val cellConfig = loader.loadClass("i6.a")
        private val cellWidth = cellConfig.getField("a")
        private val cellHeight = cellConfig.getField("b")
        private val cellPadding = cellConfig.getField("f")
        private val compactGrid = loader.loadClass("$APP.utils.s").getMethod("B")

        fun collect(activity: Activity, packageName: String? = null): List<Candidate> {
            if (packageName != null && packageName != TARGET) return emptyList()
            val pm = activity.packageManager
            val manager = AppWidgetManager.getInstance(activity)
            val providers = runCatching {
                manager.getInstalledProvidersForPackage(TARGET, Process.myUserHandle())
            }.getOrElse {
                manager.installedProviders.filter { it.provider?.packageName == TARGET }
            }
            val metrics = activity.resources.displayMetrics
            val fallbackCell = (metrics.widthPixels / 4).coerceAtLeast(1)
            val grid = runCatching {
                val width = cellWidth.getInt(null).takeIf { it > 0 } ?: fallbackCell
                val height = cellHeight.getInt(null).takeIf { it > 0 } ?: fallbackCell
                WidgetGrid(width, height, cellPadding.getInt(null).coerceAtLeast(0), compactGrid.invoke(null) == true)
            }.getOrElse { WidgetGrid(fallbackCell, fallbackCell, 0, false) }
            return providers.mapNotNull { info ->
                val component = info.provider ?: return@mapNotNull null
                if (component.packageName != TARGET || info.profile != Process.myUserHandle()) return@mapNotNull null
                if (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER != 0) return@mapNotNull null
                if (info.configure != null && info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL == 0) {
                    return@mapNotNull null
                }
                val size = grid.choose(info.minWidth, info.minHeight, info.targetCellWidth, info.targetCellHeight)
                    ?: return@mapNotNull null
                val label = info.loadLabel(pm).orEmpty().ifBlank { component.shortClassName }
                val appLabel = runCatching {
                    pm.getApplicationLabel(pm.getApplicationInfo(TARGET, 0)).toString()
                }.getOrDefault(TARGET)
                Candidate(info, size.style, size.columns, size.rows, size.width, size.height, label, appLabel)
            }
        }

        fun install(module: XposedModule, details: DetailsHooks) {
            installHook(module, "ht_assistant_widget_set_adapter", setAdapterData) { chain ->
                val list = chain.args[0] as? List<*>
                val activity = (chain.thisObject as? Any)?.let { runCatching { getActivity.invoke(it) as? Activity }.getOrNull() }
                if (list == null || activity == null || !isWidgetList(activity)) chain.proceed()
                else chain.proceed(arrayOf(inject(activity, list)))
            }
            installHook(module, "ht_assistant_widget_all_loaded", onAllDataLoaded) { chain ->
                val state = fragmentState(chain.thisObject)
                val result = chain.proceed()
                if (state != null) {
                    runCatching {
                        val (activity, rows, adapter) = state
                        submit.invoke(adapter, inject(activity, rows))
                    }.onFailure { Log.w(TAG, "could not refresh widget app list", it) }
                }
                result
            }
            installHook(module, "ht_assistant_widget_empty", showEmpty) { chain ->
                val state = fragmentState(chain.thisObject)
                val result = chain.proceed()
                if (state != null) {
                    runCatching {
                        val (activity, rows, adapter) = state
                        submit.invoke(adapter, inject(activity, rows))
                    }.onFailure { Log.w(TAG, "could not inject widget app on empty list", it) }
                }
                result
            }
            installHook(module, "ht_assistant_widget_app_click", onItemClick) { chain ->
                val fragment = chain.thisObject ?: return@installHook chain.proceed()
                val activity = runCatching { getActivity.invoke(fragment) as? Activity }.getOrNull() ?: return@installHook chain.proceed()
                if (!isWidgetList(activity)) return@installHook chain.proceed()
                val row = chain.args.getOrNull(1) ?: return@installHook chain.proceed()
                if (RowFactory.packageName(loader, row) != TARGET) return@installHook chain.proceed()
                if (details.open(fragment, TARGET)) null else chain.proceed()
            }
        }

        private fun fragmentState(fragment: Any?): Triple<Activity, List<*>, Any>? {
            if (fragment == null) return null
            return runCatching {
                val activity = getActivity.invoke(fragment) as? Activity ?: return@runCatching null
                if (!isWidgetList(activity)) return@runCatching null
                val model = getModel.invoke(fragment)
                @Suppress("UNCHECKED_CAST")
                val rows = getData.invoke(model) as? List<*> ?: return@runCatching null
                val adapter = getAdapter.invoke(fragment) ?: return@runCatching null
                Triple(activity, rows, adapter)
            }.getOrNull()
        }

        private fun isWidgetList(activity: Activity): Boolean = runCatching {
            val source = openSource.invoke(activity) as? Int ?: return@runCatching false
            source == 1 || source == 2
        }.getOrDefault(false)

        private fun inject(activity: Activity, rows: List<*>): List<*> {
            if (rows.any { RowFactory.packageName(loader, it ?: return@any false) == TARGET }) return rows
            val row = RowFactory.create(loader, activity, 1)
            val classicAt = rows.indexOfFirst { it != null && RowFactory.packageName(loader, it) == "classic_widget_entry" }
            val result = ArrayList<Any?>(rows.size + 1)
            result.addAll(rows)
            if (classicAt >= 0) result.add(classicAt, row) else result.add(row)
            return result
        }

        private fun installHook(module: XposedModule, id: String, method: Method, block: (XposedInterface.Chain) -> Any?) {
            runCatching {
                module.hook(method).setId(id).intercept { chain ->
                    runCatching { block(chain) }.getOrElse {
                        Log.w(TAG, "hook $id failed", it)
                        chain.proceed()
                    }
                }
            }.onFailure { Log.w(TAG, "could not hook ${method.declaringClass.name}.${method.name}", it) }
        }
    }

    private class WidgetGrid(private val cellWidth: Int, private val cellHeight: Int, private val padding: Int, compact: Boolean) {
        data class Size(val style: Int, val columns: Int, val rows: Int, val width: Int, val height: Int)

        private val sizes = if (compact) compactSizes else regularSizes

        fun choose(minWidth: Int, minHeight: Int, targetColumns: Int, targetRows: Int): Size? {
            val available = sizes.map { (style, columns, rows) ->
                Size(style, columns, rows, (columns * cellWidth - 2 * padding).coerceAtLeast(1),
                    (rows * cellHeight - 2 * padding).coerceAtLeast(1))
            }.filter { it.width >= minWidth && it.height >= minHeight }
            return available.firstOrNull { it.columns >= targetColumns && it.rows >= targetRows }
                ?: available.firstOrNull()
        }

        private data class Span(val style: Int, val columns: Int, val rows: Int)

        companion object {
            private val regularSizes = listOf(Span(9, 1, 1), Span(6, 2, 1), Span(5, 1, 2),
                Span(1, 2, 2), Span(3, 4, 1), Span(7, 2, 3), Span(2, 4, 2), Span(4, 4, 4))
            private val compactSizes = listOf(Span(1, 1, 1), Span(9, 1, 1), Span(2, 2, 1), Span(6, 2, 1),
                Span(7, 1, 2), Span(5, 1, 2), Span(4, 2, 2), Span(3, 4, 1), Span(8, 4, 2))
        }
    }

    private class DetailsHooks(private val loader: ClassLoader) {
        private val baseType = loader.loadClass("$APP.picker.fragment.BasicFragment")
        private val navigatorMethod = baseType.getMethod("getFragmentNavigator")
        private val navigate = navigatorMethod.returnType.getMethod("e", baseType, Bundle::class.java)
        private val getPickerActivity = baseType.getMethod("getPickerActivity")
        private val detailType = loader.loadClass("$APP.picker.business.detail.PickerDetailFragment")
        private val getModel = detailType.getMethod("getMPickerDetailViewModel\$app_release")
        private val modelType = getModel.returnType
        private val widgetType = loader.loadClass("$APP.picker.business.detail.bean.PickerDetailResponseWidget")
        private val responseType = loader.loadClass("$APP.picker.business.detail.bean.PickerDetailResponse")
        private val wrapperType = loader.loadClass("$APP.picker.business.detail.bean.PickerDetailResponseWrapper")
        private val tipType = loader.loadClass("$APP.picker.business.detail.bean.PickerDetailTipStr")
        private val supperAppType = loader.loadClass("$APP.picker.business.detail.bean.PickerDetailSupperAppInfo")
        private val mamlType = loader.loadClass("$APP.picker.business.detail.bean.PickerDetailResponseMaml")
        private val drmType = loader.loadClass("miui.drm.DrmManager\$DrmResult")
        private val newWidget = widgetType.getConstructor(
            String::class.java, String::class.java, String::class.java, String::class.java, String::class.java,
            Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType,
            List::class.java, Int::class.javaPrimitiveType, Boolean::class.javaPrimitiveType, Bundle::class.java,
        )
        private val newResponse = responseType.getConstructor(
            String::class.java, String::class.java, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType, String::class.java, String::class.java, String::class.java,
            String::class.java, Int::class.javaPrimitiveType, String::class.java, String::class.java,
            String::class.java, String::class.java, String::class.java, tipType, supperAppType,
            widgetType, mamlType, Long::class.javaObjectType, drmType,
        )
        private val newWrapper = wrapperType.getConstructor(
            List::class.java, String::class.java, String::class.java, String::class.java,
            Int::class.javaPrimitiveType, String::class.java,
        )
        private val setLocalAppIcon = wrapperType.getMethod("setLocalAppIcon", Drawable::class.java)
        private val success = modelType.getDeclaredMethod("requestPickerDetailDataSuccess", wrapperType, Boolean::class.javaPrimitiveType).apply { isAccessible = true }
        private val getWidget = responseType.getMethod("getWidgetImplInfo")
        private val getPreviewUrl = widgetType.getMethod("getLightPreviewUrl")
        private val addTarget = loader.loadClass("$APP.picker.business.detail.utils.PickerDetailUtil")
            .getMethod("getAddTargetItemInfo", responseType)
        private val widgetItemType = loader.loadClass("$APP.widget.iteminfo.AppWidgetItemInfo")
        private val providerInfoField = widgetItemType.getField("providerInfo")
        private val userField = widgetItemType.superclass.getField("user")
        private val lightPreviewField = widgetItemType.superclass.getField("lightPreviewUrl")
        private val darkPreviewField = widgetItemType.superclass.getField("darkPreviewUrl")
        private val previewLoaderType = loader.loadClass("f7.f")
        private val previewRequest = previewLoaderType.getMethod("q", Context::class.java, String::class.java,
            Int::class.javaPrimitiveType, Float::class.javaPrimitiveType)
        private val previewRender = previewLoaderType.getMethod("p", Context::class.java, Any::class.java,
            Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Float::class.javaPrimitiveType)
        private val loadStatusType = loader.loadClass("$APP.base.viewmodel.a")
        private val failTypes = setOf(
            "${loadStatusType.name}\$a", "${loadStatusType.name}\$b", "${loadStatusType.name}\$c",
        )
        private val requests = WeakHashMap<Any, Any>()
        private val previews = ConcurrentHashMap<String, Preview>()

        fun install(module: XposedModule, collect: (Activity, String?) -> List<Candidate>) {
            val loadData = detailType.getDeclaredMethod("loadDataFromIntent", Bundle::class.java)
            runCatching {
                module.hook(loadData).setId("ht_assistant_widget_detail_args").intercept { chain ->
                    val result = chain.proceed()
                    runCatching {
                        val fragment = chain.thisObject ?: return@runCatching
                        val args = chain.args.getOrNull(0) as? Bundle ?: return@runCatching
                        if (!args.getBoolean(EXTRA_LOCAL, false)) return@runCatching
                        val activity = getPickerActivity.invoke(fragment) as? Activity ?: return@runCatching
                        val candidates = collect(activity, TARGET)
                        if (candidates.isEmpty()) return@runCatching
                        val wrapper = buildWrapper(activity, candidates)
                        val viewModel = getModel.invoke(fragment) ?: return@runCatching
                        requests[viewModel] = wrapper
                    }.onFailure { Log.w(TAG, "could not prepare local widget detail", it) }
                    result
                }
            }.onFailure { Log.w(TAG, "could not hook widget detail arguments", it) }

            runCatching {
                module.hook(modelType.getMethod("getPickerDetailList", Bundle::class.java))
                    .setId("ht_assistant_widget_detail_load").intercept { chain ->
                        val local = requests[chain.thisObject]
                        if (local == null) chain.proceed()
                        else {
                            success.invoke(chain.thisObject, local, false)
                            null
                        }
                    }
            }.onFailure { Log.w(TAG, "could not hook widget detail load", it) }

            runCatching {
                module.hook(detailType.getDeclaredMethod("dataLoadingStatus", loadStatusType))
                    .setId("ht_assistant_widget_detail_fallback").intercept { chain ->
                        val failed = chain.args.getOrNull(0)?.javaClass?.name in failTypes
                        val local = requests[chain.thisObject]
                        if (!failed || local == null) chain.proceed()
                        else {
                            success.invoke(chain.thisObject, local, false)
                            null
                        }
                    }
            }.onFailure { Log.w(TAG, "could not hook widget detail fallback", it) }

            runCatching {
                module.hook(previewRequest).setId("ht_assistant_widget_preview").intercept { chain ->
                    val preview = previews[chain.args.getOrNull(1) as? String]
                    if (preview == null) chain.proceed()
                    else runCatching {
                        val context = chain.args[0] as Context
                        val bitmap = preview.bitmap ?: renderPreview(context, preview.candidate).also { preview.bitmap = it }
                        previewRender.invoke(null, context, bitmap, chain.args[2], 0, 0, chain.args[3])
                    }.getOrElse { chain.proceed() }
                }
            }.onFailure { Log.w(TAG, "could not hook widget detail preview", it) }

            runCatching {
                module.hook(addTarget).setId("ht_assistant_widget_add_target").intercept { chain ->
                    val result = chain.proceed()
                    runCatching {
                        if (!widgetItemType.isInstance(result)) return@runCatching
                        val response = chain.args.getOrNull(0) ?: return@runCatching
                        val widget = getWidget.invoke(response) ?: return@runCatching
                        val preview = previews[getPreviewUrl.invoke(widget) as? String] ?: return@runCatching
                        providerInfoField.set(result, preview.candidate.info)
                        userField.set(result, preview.candidate.info.profile)
                        lightPreviewField.set(result, "")
                        darkPreviewField.set(result, "")
                    }.onFailure { Log.w(TAG, "could not attach widget provider to detail item", it) }
                    result
                }
            }.onFailure { Log.w(TAG, "could not hook widget detail add target", it) }
        }

        fun open(fragment: Any, packageName: String): Boolean = runCatching {
            val navigator = navigatorMethod.invoke(fragment) ?: return@runCatching false
            navigate.invoke(navigator, fragment, Bundle().apply {
                putString("appPackage", packageName)
                putBoolean(EXTRA_LOCAL, true)
            })
            true
        }.getOrDefault(false)

        private fun buildWrapper(activity: Activity, candidates: List<Candidate>): Any {
            val pm = activity.packageManager
            val pkgInfo = runCatching { pm.getPackageInfo(TARGET, 0) }.getOrNull()
            val versionName = pkgInfo?.versionName.orEmpty()
            val versionCode = pkgInfo?.longVersionCode?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: 0
            val icon = runCatching { pm.getApplicationIcon(TARGET) }.getOrElse { pm.defaultActivityIcon }
            val iconUrl = "android.resource://$TARGET/${pkgInfo?.applicationInfo?.icon ?: 0}"
            val appName = candidates.first().appLabel
            val density = activity.resources.displayMetrics.density
            val rows = candidates.sortedWith(compareBy({ it.columns * it.rows }, { it.columns }, { it.label }))
                .mapIndexed { index, candidate ->
                    val info = candidate.info
                    val marker = PREVIEW_PREFIX + UUID.randomUUID()
                    val desc = runCatching { info.loadDescription(activity)?.toString() }.getOrNull().orEmpty()
                    val widget = newWidget.newInstance(
                        info.provider.className, candidate.label, desc.ifBlank { "${candidate.columns} × ${candidate.rows}" },
                        marker, marker, index, (candidate.widthPx / density).toInt(),
                        (candidate.heightPx / density).toInt(), null, 1, false, null,
                    )
                    val row = newResponse.newInstance(
                        info.provider.flattenToString(), "", 1, candidate.style, candidate.style,
                        TARGET, iconUrl, appName, versionName, versionCode, "", versionName,
                        "", "", "", null, null, widget, null, null, null,
                    )
                    previews[marker] = Preview(candidate)
                    row
                }
            return newWrapper.newInstance(rows, TARGET, iconUrl, appName, versionCode, versionName).also {
                setLocalAppIcon.invoke(it, icon)
            }
        }

        private fun renderPreview(context: Context, candidate: Candidate): Bitmap {
            val info = candidate.info
            val layout = info.previewLayout.takeIf { it != 0 } ?: info.initialLayout
            if (layout != 0) {
                val rendered = runCatching {
                    val views = RemoteViews(info.provider.packageName, layout)
                    val host = AppWidgetHostView(context)
                    host.setAppWidget(AppWidgetManager.INVALID_APPWIDGET_ID, info)
                    host.setPadding(0, 0, 0, 0)
                    val width = candidate.widthPx.coerceIn(1, 1600)
                    val height = candidate.heightPx.coerceIn(1, 1600)
                    val widthSpec = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY)
                    val heightSpec = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY)
                    host.measure(widthSpec, heightSpec)
                    host.layout(0, 0, width, height)
                    host.updateAppWidget(views)
                    if (host.childCount > 0) {
                        host.measure(widthSpec, heightSpec)
                        host.layout(0, 0, width, height)
                        val scale = minOf(1f, 600f / maxOf(width, height))
                        val bitmap = Bitmap.createBitmap((width * scale).toInt().coerceAtLeast(1),
                            (height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                        host.draw(Canvas(bitmap))
                        bitmap
                    } else null
                }.getOrNull()
                if (rendered != null) return rendered
            }
            val icon = runCatching { context.packageManager.getApplicationIcon(TARGET) }
                .getOrElse { context.packageManager.defaultActivityIcon }
            return drawableToBitmap(icon)
        }

        private fun drawableToBitmap(drawable: Drawable): Bitmap {
            val width = drawable.intrinsicWidth.coerceAtLeast(1)
            val height = drawable.intrinsicHeight.coerceAtLeast(1)
            val scale = minOf(1f, 600f / maxOf(width, height))
            val bitmap = Bitmap.createBitmap((width * scale).toInt().coerceAtLeast(1),
                (height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val bounds = Rect(drawable.bounds)
            try {
                drawable.setBounds(0, 0, bitmap.width, bitmap.height)
                drawable.draw(Canvas(bitmap))
            } finally {
                drawable.bounds = bounds
            }
            return bitmap
        }
    }

    private class HomeEntryHooks(private val loader: ClassLoader) {
        private val contentType = loader.loadClass("$APP.core.view.AssistContentView")
        private val enter = contentType.getDeclaredMethod("onEnter", Boolean::class.javaPrimitiveType)
        private val scrollView = contentType.getMethod("getScrollView")
        private val headContainer = contentType.getMethod("getHeadContainer")
        private val liteMode = loader.loadClass("$APP.utils.s").getDeclaredField("i").apply { isAccessible = true }
        private val buttonConstructor = loader.loadClass("miuix.appcompat.widget.Button").getConstructor(Context::class.java)
        private val entryId = View.generateViewId()
        private val activityType = loader.loadClass("$APP.picker.business.home.pages.PickerHomeActivity")
        private val launch = loader.loadClass("$APP.utils.k2").getMethod("k", Context::class.java, Intent::class.java)
        private val getWidgetController = contentType.getMethod("getWidgetController")
        private val getWidgetContainers = contentType.getMethod("getWidgetContainers")
        private val widgetContainerType = loader.loadClass("$APP.widget.WidgetContainer")
        private val itemInfoType = loader.loadClass("$APP.widget.entity.ItemInfo")
        private val appWidgetItemInfoType = loader.loadClass("$APP.widget.iteminfo.AppWidgetItemInfo")
        private val appWidgetItemInfoCtor = appWidgetItemInfoType.getConstructor(AppWidgetProviderInfo::class.java)
        private val addWidget = widgetContainerType.getMethod("addWidget", View::class.java, itemInfoType)
        private val getAllWidgets = widgetContainerType.getMethod("getAllWidgets")
        private val petComponent = ComponentName(TARGET, PetWidgetProvider::class.java.name)
        @Volatile
        private var lastContent: WeakReference<View>? = null

        fun install(module: XposedModule) {
            module.hook(enter).setId("ht_assistant_widget_home_entry").intercept { chain ->
                val result = chain.proceed()
                runCatching {
                    val scroller = scrollView.invoke(chain.thisObject) as? View ?: return@runCatching
                    val containerId = scroller.resources.getIdentifier("cell_container", "id", APP) ?: 0
                    val container = if (containerId != 0) scroller.findViewById<android.widget.LinearLayout>(containerId) else null
                    if (container != null && container.orientation == android.widget.LinearLayout.VERTICAL) {
                        val context = container.context
                        val head = headContainer.invoke(chain.thisObject) as? View
                        val stockId = container.resources.getIdentifier("picker_entry_container", "id", APP)
                        val stock = if (stockId != 0) head?.findViewById<View>(stockId) else null
                        val needsEntry = liteMode.getBoolean(null) || stock?.isShown != true ||
                            !stock.isClickable || !stock.isEnabled || stock.alpha == 0f
                        val existing = container.findViewById<View>(entryId)
                        if (existing != null || !needsEntry) {
                            existing?.visibility = if (needsEntry) View.VISIBLE else View.GONE
                            return@runCatching
                        }
                        val button = (buttonConstructor.newInstance(context) as android.widget.Button).apply {
                            id = entryId
                            text = addLabel()
                            isAllCaps = false
                            setOnClickListener { view ->
                                val launched = runCatching {
                                    launch.invoke(null, context, Intent(context, activityType).apply {
                                        putExtra("openSource", 1)
                                        putExtra("picker_tip_source", 9)
                                        putExtra("picker_home_tip_source", 1)
                                    }) == true
                                }.getOrDefault(false)
                                if (!launched) Toast.makeText(view.context, "无法打开小组件库", Toast.LENGTH_SHORT).show()
                            }
                        }
                        val spacing = (8f * container.resources.displayMetrics.density).toInt()
                        val params = android.widget.LinearLayout.LayoutParams(
                            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                            android.widget.LinearLayout.LayoutParams.WRAP_CONTENT,
                        ).apply {
                            gravity = Gravity.CENTER_HORIZONTAL
                            topMargin = spacing
                            bottomMargin = spacing
                        }
                        container.addView(button, 0, params)
                    }
                }.onFailure { Log.w(TAG, "could not add negative-screen widget entry", it) }
                runCatching {
                    val content = chain.thisObject as? View ?: return@runCatching
                    lastContent = WeakReference(content)
                    if (chain.args.getOrNull(0) as? Boolean == true &&
                        ConfigManager.getBoolean(CatDenSettings.WIDGET_ASSISTANT_ENABLED, false)
                    ) {
                        content.post {
                            runCatching { ensurePetWidget(content) }
                                .onFailure { Log.w(TAG, "could not auto-add pet widget to negative screen", it) }
                        }
                    }
                }.onFailure { Log.w(TAG, "could not schedule negative-screen pet widget", it) }
                result
            }
            runCatching {
                ConfigManager.addChangeListener(CatDenSettings.WIDGET_ASSISTANT_ENABLED) {
                    runCatching {
                        if (!ConfigManager.getBoolean(CatDenSettings.WIDGET_ASSISTANT_ENABLED, false)) return@runCatching
                        val content = lastContent?.get() ?: return@runCatching
                        content.post {
                            if (!content.isAttachedToWindow) return@post
                            runCatching { ensurePetWidget(content) }
                                .onFailure { Log.w(TAG, "could not auto-add pet widget after switch change", it) }
                        }
                    }.onFailure { Log.w(TAG, "could not handle negative-screen pet widget switch", it) }
                }
            }.onFailure { Log.w(TAG, "could not observe negative-screen pet widget preference", it) }
        }

        private fun ensurePetWidget(content: View) {
            if (!ConfigManager.getBoolean(CatDenSettings.WIDGET_ASSISTANT_ENABLED, false)) return
            if (hasPetWidget(content)) return
            val context = content.context
            val manager = AppWidgetManager.getInstance(context)
            val providers = runCatching {
                manager.getInstalledProvidersForPackage(TARGET, Process.myUserHandle())
            }.getOrElse {
                runCatching { manager.installedProviders }.getOrDefault(emptyList())
            }
            val info = providers.firstOrNull { it.provider == petComponent } ?: return
            val controller = getWidgetController.invoke(content) ?: return
            val item = appWidgetItemInfoCtor.newInstance(info)
            val packageInfo = runCatching { context.packageManager.getPackageInfo(TARGET, 0) }.getOrNull()
            val appLabel = runCatching {
                context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(TARGET, 0)).toString()
            }.getOrDefault("HyperToolsPro")
            val label = runCatching { info.loadLabel(context.packageManager)?.toString() }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: context.getString(R.string.cat_den_title)
            fun stringField(name: String, value: String) {
                itemInfoType.getField(name).set(item, value)
            }
            fun booleanField(name: String, value: Boolean) {
                itemInfoType.getField(name).setBoolean(item, value)
            }
            fun intField(name: String, value: Int) {
                itemInfoType.getField(name).setInt(item, value)
            }
            stringField("title", label)
            stringField("appName", appLabel)
            stringField("appVersionName", packageInfo?.versionName.orEmpty())
            stringField("implUniqueCode", "io.github.hypertoolspro.pet.widget")
            intField("appVersionCode", packageInfo?.longVersionCode?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: 0)
            intField("spanX", 4)
            intField("spanY", 2)
            booleanField("autoLocate", true)
            booleanField("showAddSuccessToast", false)
            addWidget.invoke(controller, null, item)
            val newWidgetId = runCatching {
                itemInfoType.getField("appWidgetId").getInt(item)
            }.getOrNull() ?: 0
            if (markAssistantWidget(manager, newWidgetId)) {
                PetWidgetProvider.requestUpdateFromAnotherProcess(context)
            } else if (newWidgetId <= 0) {
                content.postDelayed(
                    { runCatching { hasPetWidget(content) } },
                    1200L,
                )
            }
            Log.i(TAG, "auto-added pet widget to negative screen")
        }

        /**
         * The widget provider lives in our app process and needs to know whether
         * this instance is hosted by the home screen or the negative screen.
         * The host can persist an arbitrary option bundle on the widget; the
         * provider reads it back through AppWidgetManager.
         */
        private fun markAssistantWidget(manager: AppWidgetManager, appWidgetId: Int): Boolean {
            if (appWidgetId <= 0) return false
            val options = runCatching { manager.getAppWidgetOptions(appWidgetId) }.getOrNull()
            if (options?.getBoolean(CatDenSettings.WIDGET_ASSISTANT_OPTION, false) == true) return false
            return runCatching {
                manager.updateAppWidgetOptions(
                    appWidgetId,
                    Bundle().apply { putBoolean(CatDenSettings.WIDGET_ASSISTANT_OPTION, true) },
                )
                true
            }.getOrDefault(false)
        }

        private fun hasPetWidget(content: View): Boolean {
            val containers = runCatching { getWidgetContainers.invoke(content) as? List<*> }
                .getOrNull() ?: return false
            var found = false
            var marked = false
            val manager = runCatching { AppWidgetManager.getInstance(content.context) }.getOrNull()
            for (container in containers) {
                val widgets = runCatching { getAllWidgets.invoke(container) as? List<*> }
                    .getOrNull() ?: continue
                for (widget in widgets) {
                    val info = runCatching {
                        widget?.javaClass?.getMethod("getItemInfo")?.invoke(widget)
                    }.getOrNull() ?: (widget as? View)?.tag
                    val packageName = runCatching {
                        info?.javaClass?.getField("appPackageName")?.get(info) as? String
                    }.getOrNull()
                    if (packageName == TARGET) {
                        found = true
                        val widgetId = runCatching {
                            info?.javaClass?.getField("appWidgetId")?.getInt(info)
                        }.getOrNull() ?: 0
                        if (manager != null && markAssistantWidget(manager, widgetId)) {
                            marked = true
                        }
                    }
                }
            }
            if (marked) {
                runCatching { PetWidgetProvider.requestUpdateFromAnotherProcess(content.context) }
            }
            return found
        }

        private fun addLabel(): String = when (Locale.getDefault().language) {
            "zh" -> "添加小组件"
            "ja" -> "ウィジェットを追加"
            "ru" -> "Добавить виджет"
            "tr" -> "Widget ekle"
            "ar" -> "إضافة عناصر واجهة"
            "pt" -> "Adicionar widgets"
            else -> "Add widgets"
        }
    }
}
