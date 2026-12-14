package app.nextmanager

import androidx.compose.ui.res.stringResource
import android.app.Application
import android.app.LocaleConfig
import android.app.LocaleManager
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.compose.ui.platform.LocalContext
import java.util.Locale
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.ManageSearch
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.annotation.StringRes
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val vm: AppVm = viewModel()
            AppTheme(vm.themeMode, vm.dynamicColor) { App(vm) }
        }
    }
}

class AppVm(app: Application) : AndroidViewModel(app) {
    private val store = SecureStore(app)
    var api by mutableStateOf(store.apiKey?.let(::NextDnsApi)); private set
    var profiles by mutableStateOf<List<Profile>>(emptyList()); private set
    var profileId by mutableStateOf(store.profileId); private set
    var error by mutableStateOf<String?>(null); private set
    var busy by mutableStateOf(false); private set
    var themeMode by mutableIntStateOf(store.themeMode); private set
    var dynamicColor by mutableStateOf(store.dynamicColor); private set

    init {
        appContext = app
        loadProfiles()
    }

    fun loadProfiles() {
        val a = api ?: return
        viewModelScope.launch {
            error = null
            guard({ error = it }) { a.profiles() }?.let(::applyProfiles)
        }
    }

    private fun applyProfiles(list: List<Profile>) {
        profiles = list
        if (list.none { it.id == profileId }) select(list.firstOrNull()?.id)
    }

    fun select(id: String?) {
        profileId = id
        store.profileId = id
    }

    fun login(key: String) {
        val k = key.trim()
        val candidate = NextDnsApi(k)
        busy = true
        error = null
        viewModelScope.launch {
            guard({ error = it }) { candidate.profiles() }?.let {
                store.apiKey = k
                api = candidate
                applyProfiles(it)
            }
            busy = false
        }
    }

    fun renamed(id: String, name: String) {
        profiles = profiles.map { if (it.id == id) it.copy(name = name) else it }
    }

    fun setTheme(mode: Int) {
        themeMode = mode
        store.themeMode = mode
    }

    fun setDynamic(on: Boolean) {
        dynamicColor = on
        store.dynamicColor = on
    }

    fun logout() {
        store.apiKey = null
        store.profileId = null
        api = null
        profiles = emptyList()
        profileId = null
    }
}

enum class Screen(@StringRes val label: Int, val icon: ImageVector) {
    Status(R.string.tab_status, Icons.Rounded.Shield),
    Analytics(R.string.tab_analytics, Icons.Rounded.QueryStats),
    Lists(R.string.tab_lists, Icons.Rounded.Checklist),
    Logs(R.string.tab_logs, Icons.AutoMirrored.Rounded.ManageSearch),
    Settings(R.string.tab_settings, Icons.Rounded.Tune)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: AppVm) {
    val api = vm.api ?: return LoginScreen(vm)
    var screen by rememberSaveable { mutableStateOf(Screen.Status) }
    var confirmLogout by remember { mutableStateOf(false) }
    var logQuery by remember { mutableStateOf<LogQuery?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { ProfilePicker(vm) },
                actions = {
                    ThemeMenu(vm)
                    IconButton(onClick = { confirmLogout = true }) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, stringResource(R.string.log_out))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        bottomBar = {
            NavigationBar {
                Screen.entries.forEach { s ->
                    NavigationBarItem(
                        selected = screen == s,
                        onClick = { screen = s },
                        icon = { Icon(s.icon, null) },
                        label = { Text(stringResource(s.label)) },
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            val pid = vm.profileId
            if (pid == null) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    vm.error?.let { ErrorBanner(it) }
                    if (vm.error == null) EmptyState(Icons.Rounded.Dns, if (vm.profiles.isEmpty()) stringResource(R.string.loading_profiles) else stringResource(R.string.no_profile))
                    FilledTonalButton(onClick = vm::loadProfiles) { Text(stringResource(R.string.retry)) }
                }
            } else when (screen) {
                Screen.Status -> StatusScreen(vm, api, pid)
                Screen.Lists -> ListsScreen(api, pid)
                Screen.Analytics -> AnalyticsScreen(api, pid) { logQuery = it; screen = Screen.Logs }
                Screen.Logs -> LogsScreen(api, pid, logQuery) { logQuery = null }
                Screen.Settings -> SettingsScreen(vm, api, pid)
            }
        }
    }

    if (confirmLogout) AlertDialog(
        onDismissRequest = { confirmLogout = false },
        icon = { Icon(Icons.AutoMirrored.Rounded.Logout, null) },
        title = { Text(stringResource(R.string.log_out_confirm)) },
        text = { Text(stringResource(R.string.the_api_key_will_be_removed_from_this_de)) },
        confirmButton = { TextButton(onClick = { confirmLogout = false; vm.logout() }) { Text(stringResource(R.string.log_out)) } },
        dismissButton = { TextButton(onClick = { confirmLogout = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ProfilePicker(vm: AppVm) {
    var open by remember { mutableStateOf(false) }
    val current = vm.profiles.firstOrNull { it.id == vm.profileId }
    Box {
        Surface(
            onClick = { open = true },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                Modifier.padding(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IconBadge(Icons.Rounded.Dns, size = 34.dp)
                Column {
                    Text(current?.name ?: "NextManager", style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    current?.let {
                        Text(it.id, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Icon(Icons.Rounded.UnfoldMore, stringResource(R.string.switch_profile), Modifier.size(20.dp))
            }
        }
        DropdownMenu(open, { open = false }) {
            vm.profiles.forEach { p ->
                DropdownMenuItem(
                    text = { Text(p.name) },
                    leadingIcon = { Icon(Icons.Rounded.Dns, null) },
                    trailingIcon = { if (p.id == vm.profileId) Icon(Icons.Rounded.Check, null) else Text(p.id) },
                    onClick = { vm.select(p.id); open = false },
                )
            }
        }
    }
}

@Composable
private fun ThemeMenu(vm: AppVm) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.Palette, stringResource(R.string.theme)) }
        DropdownMenu(open, { open = false }) {
            listOf(
                Triple(0, stringResource(R.string.system_default), Icons.Rounded.BrightnessAuto),
                Triple(1, stringResource(R.string.light), Icons.Rounded.LightMode),
                Triple(2, stringResource(R.string.dark), Icons.Rounded.DarkMode),
            ).forEach { (mode, label, icon) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    leadingIcon = { Icon(icon, null) },
                    trailingIcon = { if (vm.themeMode == mode) Icon(Icons.Rounded.Check, null) },
                    onClick = { vm.setTheme(mode); open = false },
                )
            }
            if (Build.VERSION.SDK_INT >= 33) LanguageItems { open = false }
            if (Build.VERSION.SDK_INT >= 31) {
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.wallpaper_colors)) },
                    leadingIcon = { Icon(Icons.Rounded.Wallpaper, null) },
                    trailingIcon = { Switch(checked = vm.dynamicColor, onCheckedChange = null) },
                    onClick = { vm.setDynamic(!vm.dynamicColor) },
                )
            }
        }
    }
}

@Composable
private fun LoginScreen(vm: AppVm) {
    var key by rememberSaveable { mutableStateOf("") }
    val uri = LocalUriHandler.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            Modifier.systemBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Spacer(Modifier.height(32.dp))
            IconBadge(Icons.Rounded.Shield, size = 96.dp)
            Text("NextManager", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.manage_your_nextdns_profiles_lists_and_l),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            SectionCard(stringResource(R.string.sign_in_with_an_api_key), Icons.Rounded.Key, subtitle = stringResource(R.string.my_nextdns_io_account_api)) {
                OutlinedTextField(
                    key, { key = it },
                    label = { Text(stringResource(R.string.api_key)) },
                    leadingIcon = { Icon(Icons.Rounded.Key, null) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { vm.login(key) },
                    enabled = key.isNotBlank() && !vm.busy,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    if (vm.busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Text(stringResource(R.string.sign_in))
                }
                OutlinedButton(onClick = { uri.openUri("https://my.nextdns.io/account") }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.get_my_api_key))
                }
                vm.error?.let { ErrorBanner(it) }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Lock, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    stringResource(R.string.encrypted_on_this_device_android_keystor),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Per-app language (Android 13+). Languages come from the generated locale config,
 * i.e. from the res/values-xx folders: adding a language needs no code change.
 */
@RequiresApi(33)
@Composable
private fun LanguageItems(onPicked: () -> Unit) {
    val ctx = LocalContext.current
    val lm = ctx.getSystemService(LocaleManager::class.java)
    val current = lm.applicationLocales.takeUnless { it.isEmpty }?.get(0)?.language
    val supported = remember {
        val list = LocaleConfig(ctx).supportedLocales ?: LocaleList.getEmptyLocaleList()
        (0 until list.size()).map { Locale.forLanguageTag(list[it].language) }.distinct()
    }
    HorizontalDivider()
    (listOf<Locale?>(null) + supported).forEach { loc ->
        DropdownMenuItem(
            text = {
                Text(loc?.let { it.getDisplayName(it).replaceFirstChar { c -> c.titlecase(it) } } ?: stringResource(R.string.system_language))
            },
            leadingIcon = { Icon(Icons.Rounded.Translate, null) },
            trailingIcon = { if (current == loc?.language) Icon(Icons.Rounded.Check, null) },
            onClick = {
                onPicked()
                lm.applicationLocales = loc?.let { LocaleList(it) } ?: LocaleList.getEmptyLocaleList()
            },
        )
    }
}
