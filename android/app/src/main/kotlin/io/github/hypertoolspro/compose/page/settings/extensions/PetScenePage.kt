package io.github.hypertoolspro.compose.page.settings.extensions

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.hypertoolspro.R
import io.github.hypertoolspro.XposedPrefsSyncApp
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.PageDropdownPreference
import io.github.hypertoolspro.compose.component.PageSearchField
import io.github.hypertoolspro.compose.component.PageTabRow
import io.github.hypertoolspro.compose.component.appSwitchColors
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.data.InstalledApp
import io.github.hypertoolspro.compose.data.InstalledAppsRepository
import io.github.hypertoolspro.compose.data.rememberBooleanPreference
import io.github.hypertoolspro.compose.data.rememberStringPreference
import io.github.hypertoolspro.pet.CatDenSettings
import io.github.hypertoolspro.pet.PetModel
import io.github.hypertoolspro.pet.PetModelStore
import io.github.hypertoolspro.pet.PetSceneRule
import io.github.hypertoolspro.pet.PetSceneRuntime
import io.github.hypertoolspro.pet.PetSceneStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * User-facing scene management, intentionally laid out as separate user/system
 * tabs with searchable app cards instead of HyperIsland's single mixed list.
 */
@Composable
internal fun PetScenePage(
    prefs: FlutterPrefsRepository,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val repository = remember(context) { InstalledAppsRepository(context.applicationContext) }
    val petStore = remember(context) { PetModelStore(context.applicationContext) }
    val randomMode = rememberBooleanPreference(
        prefs, CatDenSettings.RANDOM_SWITCH_MODEL, CatDenSettings.RANDOM_SWITCH_MODEL_DEFAULT,
    )
    val scenesRaw = rememberStringPreference(prefs, CatDenSettings.SCENES, "")
    val scenes = remember(scenesRaw.value) { PetSceneStore.decode(scenesRaw.value) }

    var models by remember { mutableStateOf<List<PetModel>>(emptyList()) }
    var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var category by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var loadRevision by remember { mutableIntStateOf(0) }
    var permissionRequested by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { loadRevision++ }

    LaunchedEffect(Unit) {
        models = withContext(Dispatchers.IO) {
            petStore.seedBuiltInModels()
            petStore.models()
        }
    }

    LaunchedEffect(Unit) {
        if (repository.needsAppListPermission() && !permissionRequested) {
            permissionRequested = true
            permissionLauncher.launch(APP_LIST_PERMISSION)
        } else {
            loadRevision++
        }
    }

    LaunchedEffect(loadRevision) {
        if (loadRevision == 0) return@LaunchedEffect
        loading = true
        apps = withContext(Dispatchers.IO) {
            repository.loadAllForSelection(forceRefresh = true)
        }
        loading = false
    }

    val currentApps = remember(apps, category) {
        apps.filter { if (category == 0) !it.isSystem else it.isSystem }
    }
    val normalizedQuery = query.trim().lowercase()
    val visibleApps = remember(currentApps, normalizedQuery) {
        currentApps
            .filter { app ->
                normalizedQuery.isEmpty() ||
                    app.appName.lowercase().contains(normalizedQuery) ||
                    app.packageName.lowercase().contains(normalizedQuery)
            }
            .sortedBy { it.appName.lowercase() }
    }
    val defaultLabel = stringResource(R.string.pet_scene_default)
    val hiddenLabel = stringResource(R.string.pet_scene_hidden)
    val modelLabels = remember(models, defaultLabel, hiddenLabel) {
        listOf(defaultLabel, hiddenLabel) + models.map { it.name }
    }

    fun setRandomMode(checked: Boolean) {
        randomMode.value = checked
        prefs.putBoolean(CatDenSettings.RANDOM_SWITCH_MODEL, checked)
        XposedPrefsSyncApp.requestRemoteSync(context)
        PetSceneRuntime.requestRecompute(context, forceRandom = checked)
    }

    fun resetDefaults() {
        randomMode.value = false
        scenesRaw.value = ""
        prefs.putBoolean(CatDenSettings.RANDOM_SWITCH_MODEL, false)
        prefs.remove(CatDenSettings.SCENES)
        // This preference belonged to the removed automatic-switch UI.
        prefs.remove("pref_cat_den_auto_switch_model")
        XposedPrefsSyncApp.requestRemoteSync(context)
        PetSceneRuntime.requestRecompute(context)
        Toast.makeText(context, context.getString(R.string.pet_scene_reset_done), Toast.LENGTH_SHORT).show()
    }

    fun updateScene(app: InstalledApp, option: Int) {
        val rule = when (option) {
            0 -> PetSceneRule(visible = true, modelId = null)
            1 -> PetSceneRule(visible = false, modelId = null)
            else -> PetSceneRule(visible = true, modelId = models.getOrNull(option - 2)?.id)
        }
        val next = PetSceneStore.withRule(scenes, app.packageName, rule)
        val encoded = PetSceneStore.encode(next)
        scenesRaw.value = encoded
        if (encoded.isEmpty()) prefs.remove(CatDenSettings.SCENES)
        else prefs.putString(CatDenSettings.SCENES, encoded)
        XposedPrefsSyncApp.requestRemoteSync(context)
        PetSceneRuntime.requestRecompute(context)
    }

    DetailPage(
        title = stringResource(R.string.pet_scene_manage),
        onBack = onBack,
        actions = {
            Row(
                modifier = Modifier.padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.pet_scene_random_switch_short),
                    color = MiuixTheme.colorScheme.onSurface,
                    style = MiuixTheme.textStyles.body2,
                )
                Switch(
                    colors = appSwitchColors(),
                    checked = randomMode.value,
                    onCheckedChange = ::setRandomMode,
                )
                Text(
                    text = stringResource(R.string.pet_scene_reset_default),
                    color = MiuixTheme.colorScheme.primary,
                    style = MiuixTheme.textStyles.body2,
                    modifier = Modifier
                        .padding(start = 8.dp, top = 8.dp, bottom = 8.dp)
                        .clickable(role = Role.Button) { resetDefaults() },
                )
            }
        },
        topBarContent = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PageSearchField(
                    label = stringResource(R.string.search_apps),
                    query = query,
                    onQueryChange = { query = it },
                )
                PageTabRow(
                    tabs = listOf(
                        stringResource(R.string.pet_scene_user_tab),
                        stringResource(R.string.pet_scene_system_tab),
                    ),
                    selectedIndex = category,
                    onSelect = { category = it },
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        },
    ) {
        if (loading) {
            item {
                Text(
                    text = stringResource(R.string.pet_scene_loading),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else if (visibleApps.isEmpty()) {
            item {
                Text(
                    text = stringResource(
                        if (apps.isEmpty()) R.string.no_apps_found else R.string.no_matching_apps,
                    ),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            items(visibleApps, key = { it.packageName }) { app ->
                val rule = scenes.rule(app.packageName)
                val selectedIndex = when {
                    !rule.visible -> 1
                    rule.modelId == null -> 0
                    else -> models.indexOfFirst { it.id == rule.modelId }.let { index ->
                        if (index >= 0) index + 2 else 0
                    }
                }
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    PageDropdownPreference(
                        title = app.appName,
                        summary = app.packageName,
                        items = modelLabels,
                        selectedIndex = selectedIndex,
                        startAction = { AppIcon(repository, app.packageName) },
                        onSelectedIndexChange = { updateScene(app, it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AppIcon(repository: InstalledAppsRepository, packageName: String) {
    val icon by produceState<ImageBitmap?>(
        initialValue = repository.cachedIcon(packageName),
        packageName,
    ) {
        value = withContext(Dispatchers.IO) { repository.loadIcon(packageName) }
    }
    if (icon != null) {
        Image(
            bitmap = icon!!,
            contentDescription = null,
            modifier = Modifier.size(38.dp),
        )
    } else {
        Box(modifier = Modifier.size(38.dp))
    }
}

private const val APP_LIST_PERMISSION = "com.android.permission.GET_INSTALLED_APPS"
