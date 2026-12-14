package app.nextmanager

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.annotation.StringRes
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private class Toggle(path: String, @StringRes val label: Int) {
    val path = path.split('.')
}

private val SECURITY = listOf(
    Toggle("security.threatIntelligenceFeeds", R.string.setting_threatintelligencefeeds),
    Toggle("security.aiThreatDetection", R.string.setting_aithreatdetection),
    Toggle("security.googleSafeBrowsing", R.string.setting_googlesafebrowsing),
    Toggle("security.cryptojacking", R.string.setting_cryptojacking),
    Toggle("security.dnsRebinding", R.string.setting_dnsrebinding),
    Toggle("security.nrd", R.string.setting_nrd),
    Toggle("security.newlyActiveDomains", R.string.setting_newlyactivedomains),
    Toggle("security.algorithmicallyGeneratedDomains", R.string.setting_algorithmicallygenerateddomains),
    Toggle("security.ddns", R.string.setting_ddns),
    Toggle("security.freeHostingDomains", R.string.setting_freehostingdomains),
    Toggle("security.tunnelingEndpoints", R.string.setting_tunnelingendpoints),
    Toggle("security.untrustedCertificates", R.string.setting_untrustedcertificates),
    Toggle("security.decentralizedWebGateways", R.string.setting_decentralizedwebgateways),
    Toggle("security.highRiskTlds", R.string.setting_highrisktlds),
    Toggle("security.parking", R.string.setting_parking),
    Toggle("security.dataDropServices", R.string.setting_datadropservices),
    Toggle("security.residentialHosting", R.string.setting_residentialhosting),
    Toggle("security.dnsPayloadDelivery", R.string.setting_dnspayloaddelivery),
    Toggle("settings.csam", R.string.setting_csam),
)
private val PRIVACY = listOf(
    Toggle("privacy.disguisedTrackers", R.string.setting_disguisedtrackers),
    Toggle("privacy.rotatingAdDomains", R.string.setting_rotatingaddomains),
    Toggle("privacy.allowAffiliate", R.string.setting_allowaffiliate),
)
private val PARENTAL = listOf(
    Toggle("parentalControl.safeSearch", R.string.setting_safesearch),
    Toggle("parentalControl.youtubeRestrictedMode", R.string.setting_youtuberestrictedmode),
    Toggle("parentalControl.blockBypass", R.string.setting_blockbypass),
)
private val LOGS = listOf(
    Toggle("settings.logs.enabled", R.string.setting_logs_enabled),
    Toggle("settings.logs.drop.ip", R.string.setting_ip),
    Toggle("settings.logs.drop.domain", R.string.setting_domain),
)
private val OTHER = listOf(
    Toggle("settings.blockPage.enabled", R.string.setting_block_page),
    Toggle("settings.performance.ecs", R.string.setting_ecs),
    Toggle("settings.performance.cacheBoost", R.string.setting_cacheboost),
    Toggle("settings.performance.cnameFlattening", R.string.setting_cnameflattening),
    Toggle("settings.web3", R.string.setting_web3),
    Toggle("settings.bav", R.string.setting_bav),
)
private val RETENTION = listOf(
    3600 to R.string.retention_3600, 21600 to R.string.retention_21600, 86400 to R.string.retention_86400,
    604800 to R.string.retention_604800, 2592000 to R.string.retention_2592000, 7776000 to R.string.retention_7776000,
    15552000 to R.string.retention_15552000, 31536000 to R.string.retention_31536000, 63072000 to R.string.retention_63072000,
)
@Composable
private fun categories() = listOf(
    Option("porn", stringResource(R.string.porn)), Option("gambling", stringResource(R.string.gambling)),
    Option("dating", stringResource(R.string.dating)), Option("piracy", stringResource(R.string.piracy)),
    Option("social-networks", stringResource(R.string.social_networks)), Option("gaming", stringResource(R.string.gaming)),
    Option("video-streaming", stringResource(R.string.video_streaming)),
)
private val SERVICES = listOf(
    "9gag", "amazon", "bereal", "blizzard", "chatgpt", "dailymotion", "discord", "disneyplus", "ebay", "facebook",
    "fortnite", "hbomax", "hulu", "imgur", "instagram", "leagueoflegends", "mastodon", "messenger", "minecraft",
    "netflix", "pinterest", "playstation-network", "primevideo", "reddit", "roblox", "signal", "skype", "snapchat",
    "spotify", "steam", "telegram", "tiktok", "tinder", "tumblr", "twitch", "twitter", "vimeo", "vk", "whatsapp",
    "xboxlive", "youtube", "zoom",
).map { Option(it, it) }

private fun JSONObject.at(path: List<String>): Any? =
    path.fold<String, Any?>(this) { o, k -> (o as? JSONObject)?.opt(k) }

/** ["settings","logs","enabled"], false → {"settings":{"logs":{"enabled":false}}} */
private fun nested(path: List<String>, value: Any): JSONObject =
    path.dropLast(1).foldRight(JSONObject().put(path.last(), value)) { k, acc -> JSONObject().put(k, acc) }

private fun JSONObject.withValue(path: List<String>, value: Any): JSONObject {
    val copy = JSONObject(toString())
    (copy.at(path.dropLast(1)) as? JSONObject)?.put(path.last(), value)
    return copy
}

private fun JSONArray?.items(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

/** Security, Privacy, Parental control and Settings tabs of my.nextdns.io. */
@Composable
fun SettingsScreen(vm: AppVm, api: NextDnsApi, pid: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    var json by remember(pid) { mutableStateOf<JSONObject?>(null) }
    var err by remember(pid) { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var confirmClear by remember { mutableStateOf(false) }

    LaunchedEffect(pid, reload) { guard({ err = it }) { json = api.profileJson(pid) } }

    /** Remote action, then reload the profile (also resyncs after an error). */
    fun act(block: suspend () -> Unit) = scope.launch {
        err = null
        guard({ err = it }) { block() }
        reload++
    }

    val cats = categories()
    val p = json
    if (p == null) {
        Column(Modifier.padding(16.dp)) {
            err?.let { ErrorBanner(it) } ?: LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        return
    }

    @Composable
    fun Switches(toggles: List<Toggle>) = toggles.forEach { tg ->
        val v = p.at(tg.path) as? Boolean ?: return@forEach // field absent from this profile: hidden
        SwitchRow(stringResource(tg.label), v) { n ->
            json = p.withValue(tg.path, n)
            act { api.patchProfile(pid, nested(tg.path, n)) }
        }
    }

    @Composable
    fun Selection(title: String, icon: ImageVector, path: List<String>, options: suspend () -> List<Option>, withActive: Boolean) {
        val items = (p.at(path) as? JSONArray).items()
        val base = listOf("profiles", pid) + path
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, Modifier.size(18.dp), tint = cs.primary)
            Text(title, style = MaterialTheme.typography.titleSmall, color = cs.primary, modifier = Modifier.weight(1f))
            Text("${items.size}", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            items.forEachIndexed { i, o ->
                val id = o.getString("id")
                val active = o.optBoolean("active", true)
                Surface(shape = groupShape(i, items.size), color = cs.surfaceContainerHigh) {
                    Row(Modifier.fillMaxWidth().padding(start = 14.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (o.isNull("name")) id else o.optString("name").ifEmpty { id },
                            Modifier.weight(1f),
                            color = if (active) cs.onSurface else cs.outline,
                        )
                        if (withActive) Switch(checked = active, onCheckedChange = { n ->
                            // services/categories: send both booleans, otherwise the API resets defaults
                            act { api.patch(base + id, JSONObject().put("active", n).put("recreation", o.optBoolean("recreation"))) }
                        })
                        IconButton(onClick = { act { api.delete(base + id) } }) {
                            Icon(Icons.Rounded.RemoveCircleOutline, stringResource(R.string.remove_item, id))
                        }
                    }
                }
            }
        }
        AddButton(exclude = items.map { it.getString("id") }.toSet(), options = options) { id ->
            act { api.post(base, JSONObject().put("id", id)) }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        err?.let { item { ErrorBanner(it) } }
        item {
            SectionCard(stringResource(R.string.profile), Icons.Rounded.Badge, subtitle = pid) {
                var name by remember(pid, p.optString("name")) { mutableStateOf(p.optString("name")) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        name, { name = it },
                        label = { Text(stringResource(R.string.name)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.weight(1f),
                    )
                    FilledIconButton(
                        onClick = { act { api.patchProfile(pid, JSONObject().put("name", name.trim())); vm.renamed(pid, name.trim()) } },
                        enabled = name.isNotBlank() && name != p.optString("name"),
                        modifier = Modifier.size(52.dp),
                    ) { Icon(Icons.Rounded.Check, stringResource(R.string.rename)) }
                }
            }
        }
        item {
            SectionCard(
                stringResource(R.string.security), Icons.Rounded.Security,
                subtitle = stringResource(R.string.protection_against_threats),
            ) { Switches(SECURITY) }
        }
        item {
            SectionCard(
                stringResource(R.string.privacy), Icons.Rounded.PrivacyTip,
                subtitle = stringResource(R.string.ads_and_trackers),
                iconContainer = cs.tertiaryContainer, iconContent = cs.onTertiaryContainer,
            ) {
                Selection(stringResource(R.string.blocklists), Icons.Rounded.FilterList, listOf("privacy", "blocklists"), { api.catalog("blocklists") }, false)
                Selection(stringResource(R.string.native_tracking_protection), Icons.Rounded.Devices, listOf("privacy", "natives"), { api.catalog("natives") }, false)
                HorizontalDivider(color = cs.outlineVariant)
                Switches(PRIVACY)
            }
        }
        item {
            SectionCard(
                stringResource(R.string.parental_control), Icons.Rounded.FamilyRestroom,
                subtitle = stringResource(R.string.websites_apps_games_and_categories),
                iconContainer = cs.secondaryContainer, iconContent = cs.onSecondaryContainer,
            ) {
                Selection(stringResource(R.string.websites_apps_games), Icons.Rounded.Apps, listOf("parentalControl", "services"), { SERVICES }, true)
                Selection(stringResource(R.string.categories), Icons.Rounded.Category, listOf("parentalControl", "categories"), { cats }, true)
                HorizontalDivider(color = cs.outlineVariant)
                Switches(PARENTAL)
            }
        }
        item {
            SectionCard(stringResource(R.string.logs), Icons.Rounded.History, subtitle = stringResource(R.string.query_history)) {
                Switches(LOGS)
                val retention = p.at(listOf("settings", "logs", "retention")) as? Int
                if (retention != null) Dropdown(
                    stringResource(R.string.retention),
                    RETENTION.firstOrNull { it.first == retention }?.second?.let { stringResource(it) } ?: "$retention s",
                    RETENTION.map { stringResource(it.second) },
                ) { i ->
                    act { api.patchProfile(pid, nested(listOf("settings", "logs", "retention"), RETENTION[i].first)) }
                }
                (p.at(listOf("settings", "logs", "location")) as? String)?.let {
                    Pill(stringResource(R.string.stored_in) + it.uppercase(), cs.secondaryContainer, cs.onSecondaryContainer, Icons.Rounded.Storage)
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.settings), Icons.Rounded.Tune, subtitle = stringResource(R.string.block_page_and_performance)) {
                Switches(OTHER)
            }
        }
        item {
            SectionCard(
                stringResource(R.string.danger_zone), Icons.Rounded.DeleteForever,
                subtitle = stringResource(R.string.irreversible_actions),
                iconContainer = cs.errorContainer, iconContent = cs.onErrorContainer,
                border = cs.error.copy(alpha = 0.5f),
            ) {
                Button(
                    onClick = { confirmClear = true },
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
                ) {
                    Icon(Icons.Rounded.DeleteSweep, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.clear_all_logs))
                }
            }
        }
    }

    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        icon = { Icon(Icons.Rounded.DeleteForever, null, tint = cs.error) },
        title = { Text(stringResource(R.string.clear_all_logs_confirm)) },
        text = {
            Text(stringResource(R.string.clear_logs_warning))
        },
        confirmButton = {
            TextButton(onClick = {
                confirmClear = false
                act { api.clearLogs(pid); toast(ctx, str(R.string.logs_cleared)) }
            }) { Text(stringResource(R.string.clear), color = cs.error) }
        },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun Dropdown(label: String, value: String, options: List<String>, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Box {
            OutlinedButton(onClick = { open = true }) {
                Text(value)
                Icon(Icons.Rounded.ArrowDropDown, null)
            }
            DropdownMenu(open, { open = false }) {
                options.forEachIndexed { i, o -> DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onSelect(i) }) }
            }
        }
    }
}

/** "Add" button: pick from a searchable catalog, or type an id. */
@Composable
private fun AddButton(exclude: Set<String>, options: suspend () -> List<Option>, onAdd: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    FilledTonalButton(onClick = { open = true }) {
        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.add))
    }
    if (!open) return

    var all by remember { mutableStateOf<List<Option>?>(null) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { all = guard({}) { options() }.orEmpty() }
    val q = query.trim().lowercase()
    val shown = all.orEmpty().filter { it.id !in exclude && (q.isEmpty() || q in it.id.lowercase() || q in it.name.lowercase()) }

    AlertDialog(
        onDismissRequest = { open = false },
        icon = { Icon(Icons.Rounded.Add, null) },
        title = { Text(stringResource(R.string.add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    query, { query = it },
                    placeholder = { Text(stringResource(R.string.search_or_enter_an_id)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                )
                if (all == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(shown, key = { it.id }) { o ->
                        ListItem(
                            modifier = Modifier.padding(vertical = 1.dp),
                            headlineContent = { Text(o.name) },
                            supportingContent = if (o.name != o.id) {
                                { Text(o.id) }
                            } else null,
                            trailingContent = {
                                IconButton(onClick = { open = false; onAdd(o.id) }) { Icon(Icons.Rounded.AddCircleOutline, null) }
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { open = false; onAdd(q) }, enabled = q.isNotEmpty() && q !in exclude) {
                Text(stringResource(R.string.add_custom_id, q))
            }
        },
        dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel)) } },
    )
}
