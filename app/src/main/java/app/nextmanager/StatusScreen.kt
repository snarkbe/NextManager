package app.nextmanager

import androidx.compose.ui.res.stringResource
import android.content.Context
import android.net.ConnectivityManager
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatusScreen(vm: AppVm, api: NextDnsApi, pid: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    var test by remember { mutableStateOf<Result<DeviceTest>?>(null) }
    var detail by remember(pid) { mutableStateOf<ProfileDetail?>(null) }
    var counts by remember(pid) { mutableStateOf<Map<String, Long>?>(null) }
    var err by remember(pid) { mutableStateOf<String?>(null) }
    var deviceName by rememberSaveable { mutableStateOf(Build.MODEL) }
    val privateDns = remember(reload) { privateDnsInfo(ctx) }

    LaunchedEffect(pid, reload) {
        err = null
        launch {
            test = null
            test = runCatching { NextDnsApi.testDevice() }
        }
        guard({ err = it }) {
            detail = api.profile(pid)
            counts = api.statusCounts(pid)
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { DeviceHero(vm, pid, test, privateDns, onRetest = { reload++ }) }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.last_24_hours), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val c = counts
                val total = c?.values?.sum() ?: 0
                val blocked = c?.get("blocked") ?: 0
                val cs = MaterialTheme.colorScheme
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(stringResource(R.string.queries), if (c == null) "…" else "%,d".format(total), Icons.Rounded.BarChart,
                        cs.primaryContainer, cs.onPrimaryContainer, Modifier.weight(1f))
                    StatTile(stringResource(R.string.stat_blocked), if (c == null) "…" else "%,d".format(blocked), Icons.Rounded.Block,
                        cs.errorContainer, cs.onErrorContainer, Modifier.weight(1f))
                    StatTile(stringResource(R.string.block_rate), if (c == null || total == 0L) "–" else "${blocked * 100 / total} %", Icons.Rounded.Insights,
                        cs.tertiaryContainer, cs.onTertiaryContainer, Modifier.weight(1f))
                }
                if (detail?.logsEnabled == false) {
                    Pill(stringResource(R.string.logs_are_disabled_for_this_profile), cs.secondaryContainer, cs.onSecondaryContainer, Icons.Rounded.Info)
                }
                err?.let { ErrorBanner(it) }
            }
        }

        item {
            SectionCard(stringResource(R.string.profiles), Icons.Rounded.Dns, subtitle = stringResource(R.string.profiles_in_account, vm.profiles.size)) {
                val testProfile = test?.getOrNull()?.profile
                vm.profiles.forEach { p ->
                    val selected = p.id == pid
                    Surface(
                        onClick = { vm.select(p.id) },
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selected, onClick = { vm.select(p.id) })
                            Column(Modifier.weight(1f)) {
                                Text(p.name, style = MaterialTheme.typography.titleSmall)
                                Text(p.id, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (p.matches(testProfile)) {
                                val sc = LocalStatusColors.current
                                Pill(stringResource(R.string.this_device), sc.successContainer, sc.onSuccessContainer, Icons.Rounded.PhoneAndroid)
                            }
                        }
                    }
                }
            }
        }

        detail?.let { d ->
            item {
                SectionCard(stringResource(R.string.endpoints), Icons.Rounded.Hub, subtitle = stringResource(R.string.addresses_for_this_profile)) {
                    CopyRow("ID", pid)
                    CopyRow("DNS-over-TLS / QUIC", "$pid.dns.nextdns.io")
                    CopyRow("DNS-over-HTTPS", "https://dns.nextdns.io/$pid")
                    d.ipv6.forEachIndexed { i, ip -> CopyRow("IPv6 ${i + 1}", ip) }
                    d.dnscrypt?.let { CopyRow("DNSCrypt", it) }
                }
            }
            d.linkedIp?.let { l ->
                item {
                    SectionCard(
                        stringResource(R.string.linked_ip), Icons.Rounded.Link,
                        subtitle = stringResource(R.string.linked_ip_current, l.ip ?: stringResource(R.string.none_f)),
                        iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
                        iconContent = MaterialTheme.colorScheme.onTertiaryContainer,
                    ) {
                        l.servers.forEachIndexed { i, ip -> CopyRow("IPv4 ${i + 1}", ip) }
                        val token = l.updateToken
                        if (token != null) {
                            CopyRow(stringResource(R.string.update_url_ddns), "https://link-ip.nextdns.io/$pid/$token")
                            Text(
                                stringResource(R.string.linked_ip_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FilledTonalButton(onClick = {
                                scope.launch {
                                    guard({ toast(ctx, it) }) {
                                        NextDnsApi.linkIp(pid, token)
                                        toast(ctx, str(R.string.linked_ip_updated))
                                        reload++
                                    }
                                }
                            }) {
                                Icon(Icons.Rounded.Link, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.link_current_public_ip))
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionCard(
                stringResource(R.string.set_up_a_device), Icons.Rounded.Devices,
                subtitle = stringResource(R.string.instructions_per_platform),
                iconContainer = MaterialTheme.colorScheme.secondaryContainer,
                iconContent = MaterialTheme.colorScheme.onSecondaryContainer,
            ) {
                OutlinedTextField(
                    deviceName, { deviceName = it },
                    label = { Text(stringResource(R.string.device_name_optional)) },
                    leadingIcon = { Icon(Icons.Rounded.Badge, null) },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth(),
                )
                val list = guides(pid, deviceName, detail?.linkedIp?.servers.orEmpty(), detail?.ipv6.orEmpty())
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    list.forEachIndexed { i, g -> GuideItem(g, i, list.size) }
                }
            }
        }
    }
}

private data class Hero(val container: Color, val content: Color, val icon: ImageVector, val title: String)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeviceHero(vm: AppVm, pid: String, test: Result<DeviceTest>?, privateDns: String, onRetest: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val sc = LocalStatusColors.current
    val r = test?.getOrNull()
    val hero = when {
        test == null -> Hero(cs.surfaceContainerHigh, cs.onSurface, Icons.Rounded.Shield, stringResource(R.string.checking))
        test.isFailure -> Hero(cs.errorContainer, cs.onErrorContainer, Icons.Rounded.CloudOff, stringResource(R.string.test_failed))
        r!!.usingNextDns -> Hero(sc.successContainer, sc.onSuccessContainer, Icons.Rounded.GppGood, stringResource(R.string.protected_by_nextdns))
        else -> Hero(cs.errorContainer, cs.onErrorContainer, Icons.Rounded.GppBad, stringResource(R.string.not_protected))
    }
    Card(
        Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = hero.container, contentColor = hero.content),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                IconBadge(hero.icon, hero.content.copy(alpha = 0.14f), hero.content, 60.dp)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.this_device), style = MaterialTheme.typography.labelLarge)
                    Text(hero.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                    if (test == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp), color = hero.content)
                }
            }
            test?.exceptionOrNull()?.let { Text(it.message ?: it.toString(), style = MaterialTheme.typography.bodyMedium) }
            if (r != null && r.usingNextDns) {
                val used = vm.profiles.firstOrNull { it.matches(r.profile) }
                Text(
                    stringResource(R.string.profile_value, (used?.let { "${it.name} (${it.id})" } ?: r.profile?.let { stringResource(R.string.profile_not_in_account, it) } ?: stringResource(R.string.profile_unknown))),
                    style = MaterialTheme.typography.bodyLarge,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val chip = hero.content.copy(alpha = 0.12f)
                    r.protocol?.let { Pill(it, chip, hero.content, Icons.Rounded.Lock) }
                    r.deviceName?.let { Pill(it, chip, hero.content, Icons.Rounded.PhoneAndroid) }
                    r.server?.let { Pill(it, chip, hero.content, Icons.Rounded.Dns) }
                }
                if (r.profile != null && used?.id != pid) {
                    Text(stringResource(R.string.this_device_uses_a_different_profile_tha), style = MaterialTheme.typography.bodyMedium)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Wifi, null, Modifier.size(16.dp))
                Text(stringResource(R.string.private_dns_value, privateDns), style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onRetest,
                    colors = ButtonDefaults.buttonColors(containerColor = hero.content, contentColor = hero.container),
                ) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.test_again))
                }
                OutlinedButton(
                    onClick = { openNetworkSettings(ctx) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = hero.content),
                ) {
                    Icon(Icons.Rounded.Settings, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.network))
                }
            }
        }
    }
}

data class Guide(
    val title: String,
    val icon: ImageVector,
    val steps: String,
    val values: List<Pair<String, String>>,
    val link: String? = null,
)

/** Per-platform instructions, like the "Setup" page of my.nextdns.io. */
@Composable
fun guides(pid: String, name: String, servers: List<String>, ipv6: List<String>): List<Guide> {
    val n = name.trim().replace(Regex("\\s+"), "--").replace(Regex("[^A-Za-z0-9-]"), "")
    val host = if (n.isEmpty()) "$pid.dns.nextdns.io" else "$n-$pid.dns.nextdns.io"
    val doh = "https://dns.nextdns.io/$pid" + if (n.isEmpty()) "" else "/$n"
    val ips = servers.mapIndexed { i, s -> "IPv4 ${i + 1}" to s } + ipv6.mapIndexed { i, s -> "IPv6 ${i + 1}" to s }
    return listOf(
        Guide(
            "Android", Icons.Rounded.PhoneAndroid,
            stringResource(R.string.settings_network_internet_private_dns_pr),
            listOf(stringResource(R.string.hostname) to host),
        ),
        Guide(
            "iOS / iPadOS / macOS", Icons.Rounded.PhoneIphone,
            stringResource(R.string.on_the_apple_device_open_apple_nextdns_i),
            listOf("ID" to pid, stringResource(R.string.name) to n),
            "https://apple.nextdns.io",
        ),
        Guide(
            "Windows", Icons.Rounded.DesktopWindows,
            stringResource(R.string.recommended_install_the_nextdns_app_and),
            listOf("ID" to pid, stringResource(R.string.doh_template) to doh) + ips,
            "https://nextdns.io/download/windows",
        ),
        Guide(
            "Linux", Icons.Rounded.Terminal,
            stringResource(R.string.install_the_nextdns_cli_client_then_conf),
            listOf(
                stringResource(R.string.install) to "sh -c \"\$(curl -sL https://nextdns.io/install)\"",
                stringResource(R.string.configure) to "sudo nextdns install -profile $pid -report-client-info -auto-activate",
            ),
        ),
        Guide(
            stringResource(R.string.router), Icons.Rounded.Router,
            stringResource(R.string.doh_dot_capable_router_use_the_url_or_ho),
            listOf("DNS-over-HTTPS" to doh, "DNS-over-TLS" to host) + ips,
        ),
        Guide(
            stringResource(R.string.browser), Icons.Rounded.Language,
            stringResource(R.string.chrome_edge_firefox_brave_settings_priva),
            listOf("URL" to doh),
        ),
    )
}

@Composable
private fun GuideItem(g: Guide, index: Int, size: Int) {
    var open by rememberSaveable(g.title) { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    Surface(shape = groupShape(index, size), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column {
            Surface(onClick = { open = !open }, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconBadge(g.icon, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, 36.dp)
                    Text(g.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                }
            }
            AnimatedVisibility(open) {
                Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(g.steps, style = MaterialTheme.typography.bodyMedium)
                    g.values.filter { it.second.isNotEmpty() }.forEach { (l, v) -> CopyRow(l, v) }
                    g.link?.let {
                        TextButton(onClick = { uri.openUri(it) }) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(it.removePrefix("https://"))
                        }
                    }
                }
            }
        }
    }
}

private fun privateDnsInfo(ctx: Context): String {
    val cm = ctx.getSystemService(ConnectivityManager::class.java)
    val lp = cm.getLinkProperties(cm.activeNetwork) ?: return ctx.getString(R.string.no_network)
    val host = lp.privateDnsServerName
    return when {
        host != null -> "$host (${if (lp.isPrivateDnsActive) ctx.getString(R.string.private_dns_active) else ctx.getString(R.string.inactive)})"
        lp.isPrivateDnsActive -> ctx.getString(R.string.automatic)
        else -> ctx.getString(R.string.off)
    }
}
