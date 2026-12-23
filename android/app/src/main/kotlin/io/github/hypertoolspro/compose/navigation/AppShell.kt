package io.github.hypertoolspro.compose.navigation

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.hypertoolspro.compose.component.imageVector
import io.github.hypertoolspro.BuildConfig
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.BarBackdropContent
import io.github.hypertoolspro.compose.component.BarBlurHost
import io.github.hypertoolspro.compose.component.LocalRootBottomBarPadding
import io.github.hypertoolspro.compose.component.LiquidGlassNavigationBar
import io.github.hypertoolspro.compose.component.LAYER_EXIT_DURATION
import io.github.hypertoolspro.compose.component.PredictiveNavigationBackHandler
import io.github.hypertoolspro.compose.component.PredictiveNavigationBackdrop
import io.github.hypertoolspro.compose.component.PredictiveNavigationLayer
import io.github.hypertoolspro.compose.component.barBackdrop
import io.github.hypertoolspro.compose.component.navigationBarBlur
import io.github.hypertoolspro.compose.component.predictiveNavigationBackground
import io.github.hypertoolspro.compose.component.rememberGlassScrollTracker
import io.github.hypertoolspro.compose.component.rememberPredictiveNavigationLayerState
import io.github.hypertoolspro.compose.component.requiresBackdropCapture
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.service.AppRelease
import io.github.hypertoolspro.compose.service.ReleaseService
import io.github.hypertoolspro.compose.theme.LocalGlassScrolling
import io.github.hypertoolspro.compose.data.InstalledApp
import io.github.hypertoolspro.compose.data.channel.BatchChannelTarget
import io.github.hypertoolspro.compose.data.rememberLongPreference
import io.github.hypertoolspro.compose.page.AppsPage
import io.github.hypertoolspro.compose.page.AboutPage
import io.github.hypertoolspro.compose.page.apps.NotificationChannelsPage
import io.github.hypertoolspro.compose.page.apps.channel.ChannelEditorPage
import io.github.hypertoolspro.compose.page.apps.channel.BatchChannelSettingsPage
import io.github.hypertoolspro.compose.page.apps.MediaNotificationPage
import io.github.hypertoolspro.compose.page.apps.ToastSettingsPage
import io.github.hypertoolspro.compose.page.apps.toast.BatchToastSettingsPage
import io.github.hypertoolspro.compose.page.status.AutoImmersionPage
import io.github.hypertoolspro.compose.page.status.GestureAppearancePage
import io.github.hypertoolspro.compose.page.status.GestureBarPage
import io.github.hypertoolspro.compose.page.status.GestureTouchAnimationPage
import io.github.hypertoolspro.compose.page.status.LegacyAppPickerPage
import io.github.hypertoolspro.compose.page.status.LegacyAppPickerTarget
import io.github.hypertoolspro.compose.page.status.StatusBarNetworkIconsPage
import io.github.hypertoolspro.compose.page.status.StatusBarPage
import io.github.hypertoolspro.compose.page.status.StatusIconSettingsPage
import io.github.hypertoolspro.compose.page.onboarding.OnboardingPage
import io.github.hypertoolspro.compose.page.SettingsDetail
import io.github.hypertoolspro.pet.CatDenPage
import io.github.hypertoolspro.pet.PetModelsPage
import io.github.hypertoolspro.compose.page.SettingsPage
import io.github.hypertoolspro.compose.page.settings.HideBehaviorPage
import io.github.hypertoolspro.compose.page.settings.appearance.AppearancePage
import io.github.hypertoolspro.compose.page.settings.appearance.SoftGlassSceneBrightnessPage
import io.github.hypertoolspro.compose.page.settings.IslandMaterialPage
import io.github.hypertoolspro.compose.page.settings.DefaultConfigPage
import io.github.hypertoolspro.compose.page.settings.AiConfigPage
import io.github.hypertoolspro.compose.page.settings.BackupRestorePage
import io.github.hypertoolspro.compose.page.settings.BlurEffectSettingsPage
import io.github.hypertoolspro.compose.page.settings.DebugToolsPage
import io.github.hypertoolspro.compose.page.settings.FilterRulesPage
import io.github.hypertoolspro.compose.page.settings.KeepIslandPage
import io.github.hypertoolspro.compose.page.settings.extensions.MoreIslandsPage
import io.github.hypertoolspro.compose.page.settings.PrivacyIslandPage
import io.github.hypertoolspro.compose.page.settings.MiscPage
import io.github.hypertoolspro.compose.page.settings.PresetConfigPage
import io.github.hypertoolspro.compose.page.settings.ReferencesPage
import io.github.hypertoolspro.compose.page.settings.ThemeSettingsPage
import io.github.hypertoolspro.compose.page.settings.UpdateHistoryPage
import io.github.hypertoolspro.compose.page.settings.WallpaperSettingsPage
import io.github.hypertoolspro.compose.page.settings.extensions.BluetoothIslandPage
import io.github.hypertoolspro.compose.page.settings.extensions.ClipboardIslandPage
import io.github.hypertoolspro.compose.page.settings.extensions.ChargeIslandPage
import io.github.hypertoolspro.compose.page.settings.extensions.FaceUnlockIslandPage
import io.github.hypertoolspro.compose.page.settings.extensions.HeartRateIslandPage
import io.github.hypertoolspro.compose.page.settings.extensions.HookExtensionDetail
import io.github.hypertoolspro.compose.page.settings.extensions.HookExtensionPage
import io.github.hypertoolspro.compose.page.settings.extensions.homeassistant.HomeAssistantPage
import io.github.hypertoolspro.compose.page.settings.extensions.LockscreenNegativePage
import io.github.hypertoolspro.compose.page.settings.extensions.MusicIslandSpectrumPage
import io.github.hypertoolspro.compose.page.settings.extensions.ScreenRecorderHookPage
import io.github.hypertoolspro.compose.page.settings.extensions.ExtensionSettingsDetail
import io.github.hypertoolspro.compose.theme.DEFAULT_PREDICTIVE_BACK_TRANSLATION_PERCENT
import io.github.hypertoolspro.compose.theme.LocalNavigationBarGlassSettings
import io.github.hypertoolspro.compose.theme.PREF_PREDICTIVE_BACK_MAX_TRANSLATION
import io.github.hypertoolspro.compose.theme.NavigationBarStyle
import io.github.hypertoolspro.compose.theme.isGlassEnabled
import io.github.hypertoolspro.compose.theme.rememberNavigationBarStyle
import io.github.hypertoolspro.compose.theme.uiGlassMaterial
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.FloatingToolbarDefaults
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.HomeButton
import top.yukonga.miuix.kmp.icon.symbol.NotificationsStatusBar
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Pet

private enum class RootDestination(@StringRes val title: Int, val icon: ImageVector) {
    Gesture(R.string.nav_gesture, MiuixIcons.Symbol.HomeButton.imageVector),
    Status(R.string.nav_status, MiuixIcons.Symbol.NotificationsStatusBar.imageVector),
    Apps(R.string.nav_island_apps, MiuixIcons.Symbol.GridView.imageVector),
    Settings(R.string.nav_island_settings, SuperIslandNavIcon),
    Pet(R.string.cat_den_title, MiuixIcons.Symbol.Pet.imageVector),
    About(R.string.about, MiuixIcons.Symbol.Info.imageVector),
}

private enum class ThemeSubpage { BlurEffects, Wallpaper }

@Composable
internal fun HyperToolsApp(
    prefs: FlutterPrefsRepository,
) {
    val context = LocalContext.current
    val destinations = RootDestination.entries.filterNot { it == RootDestination.Apps }
    var lastRootDestination by rememberSaveable { mutableStateOf(RootDestination.Gesture) }
    val initialDestination = if (lastRootDestination == RootDestination.Apps) {
        RootDestination.Settings
    } else {
        lastRootDestination
    }
    val initialPage = destinations.indexOf(initialDestination).takeIf { it >= 0 } ?: 0
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { destinations.size })
    val pagerScope = rememberCoroutineScope()
    val glassScroll = rememberGlassScrollTracker()
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            destinations.getOrNull(page)?.let { lastRootDestination = it }
        }
    }
    var appsSelectedMode by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val rootSnackbarState = remember { SnackbarHostState() }
    val updateUpToDateMessage = stringResource(R.string.update_up_to_date)
    val updateCheckFailedMessage = stringResource(R.string.update_check_failed)
    val updateNoReleaseMessage = stringResource(R.string.update_history_empty)
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateAvailable by remember { mutableStateOf<AppRelease?>(null) }
    val navigationBarStyle = rememberNavigationBarStyle(prefs)
    val navigationBarGlass = LocalNavigationBarGlassSettings.current
    val navigationBarGlassEnabled = isGlassEnabled(navigationBarGlass)
    val predictiveBackMaxTranslation = rememberLongPreference(
        prefs,
        PREF_PREDICTIVE_BACK_MAX_TRANSLATION,
        DEFAULT_PREDICTIVE_BACK_TRANSLATION_PERCENT,
    )
    var visibleDetail by remember { mutableStateOf<SettingsDetail?>(null) }
    var legacyAppPickerTarget by remember { mutableStateOf<LegacyAppPickerTarget?>(null) }
    var legacyRefreshRevision by remember { mutableIntStateOf(0) }
    var visibleChannelApp by remember { mutableStateOf<InstalledApp?>(null) }
    var visibleToastApp by remember { mutableStateOf<InstalledApp?>(null) }
    var detailShown by remember { mutableStateOf(false) }
    var mediaShown by remember { mutableStateOf(false) }
    var visibleChannelEditor by remember { mutableStateOf<io.github.hypertoolspro.compose.data.NotificationChannelInfo?>(null) }
    var batchChannelTarget by remember { mutableStateOf<BatchChannelTarget?>(null) }
    var batchToastPackages by remember { mutableStateOf<Set<String>?>(null) }
    var materialShown by remember { mutableStateOf(false) }
    var sceneBrightnessShown by remember { mutableStateOf(false) }
    var themeSubpage by remember { mutableStateOf(ThemeSubpage.Wallpaper) }
    var themeSubpageShown by remember { mutableStateOf(false) }
    var petModelsShown by remember { mutableStateOf(false) }
    var renderedPetModels by remember { mutableStateOf(false) }
    var denOpensOnSettings by remember { mutableStateOf(false) }
    var extensionDetail by remember { mutableStateOf<HookExtensionDetail?>(null) }
    var extensionSubDetail by remember { mutableStateOf<ExtensionSettingsDetail?>(null) }
    // Keep the last route composed until AnimatedVisibility finishes its exit transition.
    var renderedExtensionSubDetail by remember { mutableStateOf<ExtensionSettingsDetail?>(null) }
    val moreIslandDetailShown = visibleDetail == SettingsDetail.MoreIslands && extensionSubDetail != null
    val nestedDetailShown = mediaShown || materialShown || sceneBrightnessShown || themeSubpageShown ||
        moreIslandDetailShown || petModelsShown ||
        visibleChannelEditor != null || (visibleChannelApp != null && batchChannelTarget != null) ||
        extensionDetail != null
    val extensionSubDetailShown = extensionSubDetail != null && !moreIslandDetailShown
    val detailNavigationState = rememberPredictiveNavigationLayerState()
    val nestedNavigationState = rememberPredictiveNavigationLayerState()
    val extensionNavigationState = rememberPredictiveNavigationLayerState()
    val rootPetModelsShown = petModelsShown && !detailShown
    val bottomBarHidden = detailShown || rootPetModelsShown
    val rootNavigationState = if (!detailShown && renderedPetModels) {
        nestedNavigationState
    } else detailNavigationState
    val bottomBarProgress = remember { Animatable(0f) }
    var bottomBarHeightPx by remember { mutableIntStateOf(0) }
    var bottomBarComposed by remember { mutableStateOf(true) }
    val density = LocalDensity.current

    fun openPetModels() {
        renderedPetModels = true
        petModelsShown = true
    }

    LaunchedEffect(petModelsShown, nestedNavigationState.isLayerComposed) {
        if (!petModelsShown && !nestedNavigationState.isLayerComposed) renderedPetModels = false
    }

    fun openExtensionSettings(detail: ExtensionSettingsDetail) {
        renderedExtensionSubDetail = detail
        extensionSubDetail = detail
    }

    fun openRootDetail(
        detail: SettingsDetail? = null,
        channelApp: InstalledApp? = null,
        toastApp: InstalledApp? = null,
        batchChannels: BatchChannelTarget? = null,
        batchToast: Set<String>? = null,
    ) {
        batchChannelTarget = batchChannels
        batchToastPackages = batchToast
        visibleChannelApp = channelApp
        visibleToastApp = toastApp
        visibleChannelEditor = null
        mediaShown = false
        materialShown = false
        sceneBrightnessShown = false
        themeSubpageShown = false
        petModelsShown = false
        denOpensOnSettings = false
        extensionDetail = null
        extensionSubDetail = null
        visibleDetail = detail
        detailShown = true
    }

    fun openSettingsDetail(detail: SettingsDetail) = openRootDetail(detail = detail)

    fun openLegacyAppPicker(target: LegacyAppPickerTarget) {
        legacyAppPickerTarget = target
        openSettingsDetail(SettingsDetail.LegacyAppPicker)
    }

    @Composable
    fun RootBottomBar(enabled: Boolean = true) {
        val backdrop = if (navigationBarGlassEnabled) barBackdrop() else null
        val surface = MiuixTheme.colorScheme.surface
        val surfaceContainer = MiuixTheme.colorScheme.surfaceContainer
        val onSelect: (Int) -> Unit = { index ->
            if (enabled && index in destinations.indices && pagerState.targetPage != index) {
                pagerScope.launch { pagerState.animateScrollToPage(index) }
            }
        }
        when (navigationBarStyle) {
            NavigationBarStyle.Default -> NavigationBar(
                modifier = Modifier.navigationBarBlur(backdrop, surface, navigationBarGlass),
                color = if (backdrop == null) surface else Color.Transparent,
            ) {
                destinations.forEachIndexed { index, destination ->
                    NavigationBarItem(
                        selected = pagerState.currentPage == index,
                        onClick = { onSelect(index) },
                        icon = destination.icon,
                        label = stringResource(destination.title),
                        enabled = enabled,
                    )
                }
            }
            NavigationBarStyle.Os3 -> FloatingNavigationBar(
                modifier = Modifier.navigationBarBlur(
                    backdrop,
                    surfaceContainer,
                    navigationBarGlass,
                    shape = RoundedCornerShape(FloatingToolbarDefaults.CornerRadius),
                ),
                color = if (backdrop == null) surfaceContainer else Color.Transparent,
            ) {
                destinations.forEachIndexed { index, destination ->
                    FloatingNavigationBarItem(
                        selected = pagerState.currentPage == index,
                        onClick = { onSelect(index) },
                        icon = destination.icon,
                        label = stringResource(destination.title),
                        enabled = enabled,
                    )
                }
            }
            NavigationBarStyle.Os4 -> GlassNavigationBar(
                selectedIndex = pagerState.currentPage.coerceAtMost(destinations.lastIndex),
                onSelect = onSelect,
                items = destinations.map { destination ->
                    GlassNavigationItem(icon = destination.icon, label = stringResource(destination.title))
                },
                backdrop = backdrop,
                material = uiGlassMaterial(GlassNavigationBarDefaults.material(), navigationBarGlass),
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .widthIn(max = 76.dp * destinations.size + GlassNavigationBarDefaults.ContentPaddingHorizontal * 2),
            )
            NavigationBarStyle.LiquidGlass -> LiquidGlassNavigationBar(
                selectedIndex = pagerState.settledPage.coerceAtMost(destinations.lastIndex),
                onTabSelected = onSelect,
                items = destinations.map { destination ->
                    NavigationItem(icon = destination.icon, label = stringResource(destination.title))
                },
                backdrop = backdrop,
                blurRadius = navigationBarGlass.blurRadiusDp,
                tintStrength = navigationBarGlass.tintStrength,
                enabled = enabled,
            )
        }
    }

    fun checkForUpdate() {
        if (isCheckingUpdate) return
        isCheckingUpdate = true
        scope.launch {
            var failed = false
            val latest = try {
                ReleaseService.fetchLatestStable()
            } catch (error: CancellationException) {
                isCheckingUpdate = false
                throw error
            } catch (_: Exception) {
                failed = true
                null
            }
            isCheckingUpdate = false
            when {
                failed -> rootSnackbarState.showSnackbar(updateCheckFailedMessage)
                latest == null -> rootSnackbarState.showSnackbar(updateNoReleaseMessage)
                ReleaseService.isNewer(latest.version, BuildConfig.VERSION_NAME) -> updateAvailable = latest
                else -> rootSnackbarState.showSnackbar(updateUpToDateMessage)
            }
        }
    }

    fun closeDetail() {
        // The exiting layer still renders this route until its transition completes.
        if (visibleDetail == SettingsDetail.StatusIcons ||
            visibleDetail == SettingsDetail.AutoImmersion ||
            visibleDetail == SettingsDetail.LegacyAppPicker ||
            visibleDetail == SettingsDetail.GestureAppearance ||
            visibleDetail == SettingsDetail.GestureTouchAnimation ||
            visibleDetail == SettingsDetail.StatusNetworkIcons
        ) {
            legacyRefreshRevision++
        }
        detailShown = false
    }

    LaunchedEffect(bottomBarHidden, rootNavigationState.isBackActive) {
        if (rootNavigationState.isBackActive) {
            bottomBarComposed = true
        } else {
            if (!bottomBarHidden) bottomBarComposed = true
            bottomBarProgress.animateTo(
                if (bottomBarHidden) 1f else 0f,
                tween(
                    if (bottomBarHidden) BOTTOM_BAR_ENTER_DURATION else LAYER_EXIT_DURATION,
                    easing = FastOutSlowInEasing,
                ),
            )
            if (bottomBarHidden) bottomBarComposed = false
        }
    }

    PredictiveNavigationBackHandler(
        visible = detailShown,
        enabled = detailShown && !nestedDetailShown,
        state = detailNavigationState,
        maxTranslationPercent = predictiveBackMaxTranslation.value,
        onDismiss = ::closeDetail,
        additionalCommitAnimation = { _, _ ->
            bottomBarProgress.animateTo(
                0f,
                tween(LAYER_EXIT_DURATION, easing = FastOutSlowInEasing),
            )
        },
    )

    PredictiveNavigationBackHandler(
        visible = nestedDetailShown,
        enabled = nestedDetailShown && !extensionSubDetailShown,
        state = nestedNavigationState,
        maxTranslationPercent = predictiveBackMaxTranslation.value,
        onDismiss = {
            mediaShown = false
            materialShown = false
            sceneBrightnessShown = false
            themeSubpageShown = false
            petModelsShown = false
            visibleChannelEditor = null
            if (visibleChannelApp != null) batchChannelTarget = null
            extensionDetail = null
            extensionSubDetail = null
        },
    )

    PredictiveNavigationBackHandler(
        visible = extensionSubDetailShown,
        enabled = extensionSubDetailShown,
        state = extensionNavigationState,
        maxTranslationPercent = predictiveBackMaxTranslation.value,
        onDismiss = { extensionSubDetail = null },
    )

    CompositionLocalProvider(LocalGlassScrolling provides glassScroll.active) {
        BarBlurHost(
            captureForEffects = navigationBarGlassEnabled ||
                rootNavigationState.requiresBackdropCapture(bottomBarHidden),
            captureForGlass = false,
            captureWhileScrolling = true,
        ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(glassScroll.connection),
            snackbarHost = { SnackbarHost(rootSnackbarState) },
            bottomBar = {
                // Reserve space without composing a transparent, clickable second navigation bar.
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(with(density) { bottomBarHeightPx.toDp() }),
                )
            },
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize()) {
                BarBackdropContent(
                    modifier = Modifier.fillMaxSize(),
                    shareWallpaperWithChildPages = true,
                ) {
                    // Keep the wallpaper and its backdrop capture full-screen as the pager recedes.
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .predictiveNavigationBackground(rootNavigationState),
                    ) {
                        CompositionLocalProvider(
                            LocalRootBottomBarPadding provides padding.calculateBottomPadding(),
                        ) {
                            key(pagerState) {
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxSize(),
                                beyondViewportPageCount = 1,
                            ) { page ->
                            when (destinations.getOrNull(page)) {
                                RootDestination.Gesture -> GestureBarPage(
                                    isActive = pagerState.settledPage == page,
                                    legacyRevision = legacyRefreshRevision,
                                    onOpenAutoImmersion = {
                                        openSettingsDetail(SettingsDetail.AutoImmersion)
                                    },
                                    onOpenAppearance = {
                                        openSettingsDetail(SettingsDetail.GestureAppearance)
                                    },
                                    onOpenTouchAnimation = {
                                        openSettingsDetail(SettingsDetail.GestureTouchAnimation)
                                    },
                                )
                                RootDestination.Status -> StatusBarPage(
                                    isActive = pagerState.settledPage == page,
                                    legacyRevision = legacyRefreshRevision,
                                    onOpenAppPicker = ::openLegacyAppPicker,
                                    onOpenStatusIcons = {
                                        openSettingsDetail(SettingsDetail.StatusIcons)
                                    },
                                    onOpenNetworkIcons = {
                                        openSettingsDetail(SettingsDetail.StatusNetworkIcons)
                                    },
                                )
                                RootDestination.Apps -> AppsPage(
                                    prefs = prefs,
                                    isActive = pagerState.targetPage == page,
                                    selectedMode = appsSelectedMode,
                                    onSelectedModeChange = { appsSelectedMode = it },
                                    onOpenChannels = { app -> openRootDetail(channelApp = app) },
                                    onOpenToastSettings = { app -> openRootDetail(toastApp = app) },
                                    onOpenBatchChannelSettings = { packages -> openRootDetail(batchChannels = BatchChannelTarget.Apps(packages)) },
                                    onOpenBatchToastSettings = { packages -> openRootDetail(batchToast = packages) },
                                )
                                RootDestination.Settings -> SettingsPage(
                                    prefs = prefs,
                                    onOpenDetail = ::openSettingsDetail,
                                    onOpenApps = { mode ->
                                        appsSelectedMode = mode
                                        openSettingsDetail(SettingsDetail.Apps)
                                    },
                                )
                                RootDestination.Pet -> CatDenPage(
                                    prefs = prefs,
                                    onBack = null,
                                    previewPaused = petModelsShown || detailShown ||
                                        pagerState.currentPage != page,
                                    onManageModels = ::openPetModels,
                                )
                                RootDestination.About -> AboutPage(
                                    prefs = prefs,
                                    isActive = pagerState.currentPage == page && !detailShown,
                                    isCheckingUpdate = isCheckingUpdate,
                                    updateAvailable = updateAvailable,
                                    onCheckUpdate = ::checkForUpdate,
                                    onDismissUpdate = { updateAvailable = null },
                                    onViewUpdate = {
                                        updateAvailable = null
                                        openSettingsDetail(SettingsDetail.UpdateHistory)
                                    },
                                    onOpenUpdateHistory = { openSettingsDetail(SettingsDetail.UpdateHistory) },
                                    onOpenBackupRestore = { openSettingsDetail(SettingsDetail.BackupRestore) },
                                    onOpenReferences = { openSettingsDetail(SettingsDetail.References) },
                                    onOpenDebugTools = { openSettingsDetail(SettingsDetail.DebugTools) },
                                    onOpenMisc = { openSettingsDetail(SettingsDetail.Misc) },
                                    onOpenTheme = { openSettingsDetail(SettingsDetail.Theme) },
                                    onOpenPreset = { openSettingsDetail(SettingsDetail.Preset) },
                                )
                                null -> Unit
                            }
                            }
                            }
                        }
                    }
                }

                PredictiveNavigationBackdrop(
                    state = detailNavigationState,
                    modifier = Modifier.fillMaxSize(),
                )

                BarBlurHost(
                    captureForEffects = nestedNavigationState.requiresBackdropCapture(nestedDetailShown),
                    preserveWallpaperAtEdges = true,
                ) {
                BarBackdropContent(modifier = Modifier.fillMaxSize(), showWallpaper = false) {
                    PredictiveNavigationLayer(
                        visible = detailShown,
                        state = detailNavigationState,
                        backgroundState = nestedNavigationState,
                        maxTranslationPercent = predictiveBackMaxTranslation.value,
                    ) {
                        val channelApp = visibleChannelApp
                        if (channelApp != null) {
                            NotificationChannelsPage(
                                app = channelApp,
                                prefs = prefs,
                                onBack = ::closeDetail,
                                onOpenMediaSettings = {
                                    materialShown = false
                                    visibleChannelEditor = null
                                    mediaShown = true
                                },
                                onOpenChannelSettings = { channel ->
                                    mediaShown = false
                                    materialShown = false
                                    visibleChannelEditor = channel
                                },
                                onOpenBatchChannelSettings = { channelIds ->
                                    mediaShown = false
                                    materialShown = false
                                    visibleChannelEditor = null
                                    batchChannelTarget = BatchChannelTarget.Channels(
                                        channelApp.packageName,
                                        channelIds,
                                    )
                                },
                            )
                        } else if (visibleToastApp != null) {
                            ToastSettingsPage(
                                app = visibleToastApp!!,
                                prefs = prefs,
                                onBack = ::closeDetail,
                            )
                        } else if (batchChannelTarget != null) {
                            BatchChannelSettingsPage(
                                target = batchChannelTarget!!,
                                prefs = prefs,
                                onBack = ::closeDetail,
                            )
                        } else if (batchToastPackages != null) {
                            BatchToastSettingsPage(
                                packageNames = batchToastPackages!!,
                                prefs = prefs,
                                onBack = ::closeDetail,
                            )
                        } else {
                            when (visibleDetail) {
                                SettingsDetail.Appearance -> AppearancePage(
                                    prefs = prefs,
                                    materialVisible = materialShown || sceneBrightnessShown,
                                    onOpenMaterial = {
                                        mediaShown = false
                                        sceneBrightnessShown = false
                                        materialShown = true
                                    },
                                    onOpenSceneBrightness = {
                                        mediaShown = false
                                        materialShown = false
                                        sceneBrightnessShown = true
                                    },
                                    onBack = ::closeDetail,
                                )
                                SettingsDetail.Apps -> AppsPage(
                                    prefs = prefs,
                                    isActive = true,
                                    onBack = ::closeDetail,
                                    selectedMode = appsSelectedMode,
                                    onSelectedModeChange = { appsSelectedMode = it },
                                    onOpenChannels = { app -> openRootDetail(channelApp = app) },
                                    onOpenToastSettings = { app -> openRootDetail(toastApp = app) },
                                    onOpenBatchChannelSettings = { packages ->
                                        openRootDetail(batchChannels = BatchChannelTarget.Apps(packages))
                                    },
                                    onOpenBatchToastSettings = { packages ->
                                        openRootDetail(batchToast = packages)
                                    },
                                )
                                SettingsDetail.Theme -> ThemeSettingsPage(
                                    prefs = prefs,
                                    onBack = ::closeDetail,
                                    onOpenBlurSettings = {
                                        themeSubpage = ThemeSubpage.BlurEffects
                                        themeSubpageShown = true
                                    },
                                    onOpenWallpaper = {
                                        themeSubpage = ThemeSubpage.Wallpaper
                                        themeSubpageShown = true
                                    },
                                )
                                SettingsDetail.HideBehavior -> HideBehaviorPage(
                                    prefs = prefs,
                                    onBack = ::closeDetail,
                                )
                                SettingsDetail.DefaultConfig -> DefaultConfigPage(
                                    prefs = prefs,
                                    onBack = ::closeDetail,
                                    onOpenExtensionSettings = ::openExtensionSettings,
                                )
                                SettingsDetail.Preset -> PresetConfigPage(
                                    prefs = prefs,
                                    onBack = ::closeDetail,
                                )
                                SettingsDetail.AiConfig -> AiConfigPage(prefs, ::closeDetail)
                                SettingsDetail.Misc -> MiscPage(
                                    prefs = prefs,
                                    onOpenOnboarding = {
                                        visibleDetail = SettingsDetail.Onboarding
                                    },
                                    onBack = ::closeDetail,
                                )
                                SettingsDetail.CatDen -> CatDenPage(
                                    prefs = prefs,
                                    onBack = ::closeDetail,
                                    previewPaused = petModelsShown,
                                    startOnSettings = denOpensOnSettings,
                                    onManageModels = ::openPetModels,
                                )
                                SettingsDetail.References -> ReferencesPage(::closeDetail)
                                SettingsDetail.UpdateHistory -> UpdateHistoryPage(::closeDetail)
                                SettingsDetail.BackupRestore -> BackupRestorePage(::closeDetail)
                                SettingsDetail.DebugTools -> DebugToolsPage(
                                    prefs = prefs,
                                    onBack = ::closeDetail,
                                )
                                SettingsDetail.FilterRules -> FilterRulesPage(prefs, ::closeDetail)
                                SettingsDetail.KeepIsland -> KeepIslandPage(prefs, ::closeDetail)
                                SettingsDetail.MoreIslands -> MoreIslandsPage(
                                    prefs = prefs,
                                    onOpenDetail = ::openExtensionSettings,
                                    onBack = ::closeDetail,
                                )
                                SettingsDetail.HookExtension -> HookExtensionPage(
                                    prefs = prefs,
                                    onOpenDetail = {
                                        extensionSubDetail = null
                                        extensionDetail = it
                                    },
                                    onBack = ::closeDetail,
                                )
                                SettingsDetail.Onboarding -> OnboardingPage(
                                    prefs = prefs,
                                    showCloseButton = true,
                                    onFinished = ::closeDetail,
                                )
                                SettingsDetail.StatusIcons -> StatusIconSettingsPage(
                                    onBack = ::closeDetail,
                                )
                                SettingsDetail.GestureAppearance -> GestureAppearancePage(
                                    onBack = ::closeDetail,
                                )
                                SettingsDetail.GestureTouchAnimation -> GestureTouchAnimationPage(
                                    onBack = ::closeDetail,
                                )
                                SettingsDetail.StatusNetworkIcons -> StatusBarNetworkIconsPage(
                                    onBack = ::closeDetail,
                                )
                                SettingsDetail.AutoImmersion -> AutoImmersionPage()
                                SettingsDetail.LegacyAppPicker -> {
                                    val target = legacyAppPickerTarget
                                    if (target != null) {
                                        LegacyAppPickerPage(
                                            target = target,
                                            onBack = ::closeDetail,
                                            onSaved = { closeDetail() },
                                        )
                                    }
                                }
                                null -> Unit
                            }
                        }
                    }
                }

                PredictiveNavigationBackdrop(
                    state = nestedNavigationState,
                    modifier = Modifier.fillMaxSize(),
                )

                BarBlurHost(
                    captureForEffects = extensionNavigationState.requiresBackdropCapture(
                        extensionSubDetailShown,
                    ),
                    preserveWallpaperAtEdges = true,
                ) {
                    BarBackdropContent(modifier = Modifier.fillMaxSize(), showWallpaper = false) {
                        PredictiveNavigationLayer(
                            visible = nestedDetailShown,
                            state = nestedNavigationState,
                            backgroundState = extensionNavigationState,
                            maxTranslationPercent = predictiveBackMaxTranslation.value,
                        ) {
                            when (extensionDetail) {
                                HookExtensionDetail.HomeAssistant -> HomeAssistantPage(
                                    prefs = prefs,
                                    onBack = { extensionDetail = null },
                                )
                                null -> if (batchChannelTarget != null && visibleChannelApp != null) {
                                    BatchChannelSettingsPage(
                                        target = batchChannelTarget!!,
                                        prefs = prefs,
                                        onBack = { batchChannelTarget = null },
                                    )
                                } else if (visibleChannelEditor != null && visibleChannelApp != null) {
                                    ChannelEditorPage(
                                        appPackage = visibleChannelApp!!.packageName,
                                        channel = visibleChannelEditor!!,
                                        prefs = prefs,
                                        onBack = { visibleChannelEditor = null },
                                    )
                                } else if (renderedPetModels && (petModelsShown || !nestedDetailShown)) {
                                    PetModelsPage(prefs, onBack = { petModelsShown = false })
                                } else if (visibleDetail == SettingsDetail.MoreIslands) {
                                    ExtensionSubDetailPage(
                                        detail = renderedExtensionSubDetail,
                                        prefs = prefs,
                                        onBack = { extensionSubDetail = null },
                                    )
                                } else if (visibleDetail == SettingsDetail.Theme) {
                                    when (themeSubpage) {
                                        ThemeSubpage.BlurEffects -> BlurEffectSettingsPage(
                                            prefs = prefs,
                                            onBack = { themeSubpageShown = false },
                                        )
                                        ThemeSubpage.Wallpaper -> WallpaperSettingsPage(
                                            prefs = prefs,
                                            onBack = { themeSubpageShown = false },
                                        )
                                    }
                                } else if (sceneBrightnessShown) {
                                    SoftGlassSceneBrightnessPage(
                                        prefs = prefs,
                                        onBack = { sceneBrightnessShown = false },
                                    )
                                } else if (materialShown) {
                                    IslandMaterialPage(
                                        prefs = prefs,
                                        onBack = { materialShown = false },
                                    )
                                } else {
                                    visibleChannelApp?.let { app ->
                                        MediaNotificationPage(
                                            app = app,
                                            prefs = prefs,
                                            onBack = { mediaShown = false },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PredictiveNavigationBackdrop(
                        state = extensionNavigationState,
                        modifier = Modifier.fillMaxSize(),
                    )

                    PredictiveNavigationLayer(
                        visible = extensionSubDetailShown,
                        state = extensionNavigationState,
                        maxTranslationPercent = predictiveBackMaxTranslation.value,
                    ) {
                        ExtensionSubDetailPage(
                            detail = renderedExtensionSubDetail,
                            prefs = prefs,
                            onBack = { extensionSubDetail = null },
                        )
                    }
                }
                }

                if (bottomBarComposed) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .onSizeChanged { bottomBarHeightPx = it.height }
                            .graphicsLayer {
                            translationY = size.height * bottomBarProgress.value
                            alpha = 1f - bottomBarProgress.value
                        },
                    ) {
                        RootBottomBar(enabled = !bottomBarHidden)
                    }
                }
            }
        }
        }
    }


}

@Composable
private fun ExtensionSubDetailPage(
    detail: ExtensionSettingsDetail?,
    prefs: FlutterPrefsRepository,
    onBack: () -> Unit,
) {
    when (detail) {
        ExtensionSettingsDetail.Bluetooth -> BluetoothIslandPage(prefs, onBack)
        ExtensionSettingsDetail.HeartRate -> HeartRateIslandPage(prefs, onBack)
        ExtensionSettingsDetail.Charge -> ChargeIslandPage(prefs, onBack)
        ExtensionSettingsDetail.FaceUnlock -> FaceUnlockIslandPage(prefs, onBack)
        ExtensionSettingsDetail.LockscreenNegativePage -> LockscreenNegativePage(prefs, onBack)
        ExtensionSettingsDetail.MusicIslandSpectrum -> MusicIslandSpectrumPage(prefs, onBack)
        ExtensionSettingsDetail.PrivacyIsland -> PrivacyIslandPage(prefs, onBack)
        ExtensionSettingsDetail.ClipboardIsland -> ClipboardIslandPage(prefs, onBack)
        ExtensionSettingsDetail.ScreenRecorder -> ScreenRecorderHookPage(prefs, onBack)
        null -> Unit
    }
}

private const val BOTTOM_BAR_ENTER_DURATION = 300
