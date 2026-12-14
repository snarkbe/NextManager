package app.nextmanager

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** "https://www.Example.com/page" → "www.example.com" */
fun normalizeDomain(s: String) =
    s.trim().lowercase().substringAfter("://").substringBefore('/').removePrefix("*.").trimEnd('.')

private data class Kind(val id: String, val label: String, val icon: ImageVector)

private val KINDS = listOf(
    Kind("allowlist", "Allowlist", Icons.Rounded.CheckCircle),
    Kind("denylist", "Denylist", Icons.Rounded.Block),
    Kind("rewrites", "Rewrites", Icons.Rounded.SwapHoriz),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListsScreen(api: NextDnsApi, pid: String) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = index, containerColor = MaterialTheme.colorScheme.surface) {
            KINDS.forEachIndexed { i, k ->
                Tab(
                    selected = index == i,
                    onClick = { index = i },
                    text = { Text(k.label) },
                    icon = { Icon(k.icon, null) },
                )
            }
        }
        if (KINDS[index].id == "rewrites") RewritesPane(api, pid) else DomainListPane(api, pid, KINDS[index].id)
    }
}

@Composable
private fun DomainListPane(api: NextDnsApi, pid: String, kind: String) {
    val scope = rememberCoroutineScope()
    val allow = kind == "allowlist"
    var reload by remember { mutableIntStateOf(0) }
    var items by remember(pid, kind) { mutableStateOf<List<ListEntry>?>(null) }
    var err by remember(kind) { mutableStateOf<String?>(null) }
    var input by rememberSaveable(kind) { mutableStateOf("") }

    LaunchedEffect(pid, kind, reload) {
        err = null
        guard({ err = it }) { items = api.list(pid, kind) }
    }

    /** Remote action; on failure shows the error and reloads the list to resync. */
    fun act(block: suspend () -> Unit) = scope.launch {
        err = null
        guard({ err = it; reload++ }) { block() }
    }

    fun submit() {
        val d = normalizeDomain(input)
        if ('.' !in d) {
            err = str(R.string.invalid_domain)
            return
        }
        act {
            api.add(pid, kind, d)
            input = ""
            items = api.list(pid, kind)
        }
    }

    val sc = LocalStatusColors.current
    val cs = MaterialTheme.colorScheme
    val (badgeBg, badgeFg) = if (allow) sc.successContainer to sc.onSuccessContainer else cs.errorContainer to cs.onErrorContainer

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item {
            SectionCard(
                if (allow) stringResource(R.string.allow_a_domain) else stringResource(R.string.block_a_domain),
                if (allow) Icons.Rounded.AddTask else Icons.Rounded.Block,
                subtitle = if (allow) stringResource(R.string.always_allowed_subdomains_included) else stringResource(R.string.always_blocked_subdomains_included),
                iconContainer = badgeBg,
                iconContent = badgeFg,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        input, { input = it },
                        placeholder = { Text("example.com") },
                        leadingIcon = { Icon(Icons.Rounded.Language, null) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submit() }),
                        modifier = Modifier.weight(1f),
                    )
                    FilledIconButton(onClick = ::submit, enabled = input.isNotBlank(), modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Rounded.Add, stringResource(R.string.add))
                    }
                }
                err?.let { ErrorBanner(it) }
            }
            Spacer(Modifier.height(16.dp))
        }
        val list = items
        when {
            list == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            list.isEmpty() -> item { EmptyState(if (allow) Icons.Rounded.CheckCircle else Icons.Rounded.Block, stringResource(R.string.no_domains_yet)) }
            else -> {
                item {
                    Text(
                        stringResource(R.string.domains_count, list.size, list.count { it.active }),
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                    )
                }
                itemsIndexed(list, key = { _, e -> e.id }) { i, e ->
                    Surface(shape = groupShape(i, list.size), color = cs.surfaceContainerLow) {
                        ListItem(
                            colors = ListItemDefaults.colors(containerColor = cs.surfaceContainerLow),
                            leadingContent = {
                                if (e.active) IconBadge(Icons.Rounded.Language, badgeBg, badgeFg, 36.dp)
                                else IconBadge(Icons.Rounded.Language, cs.surfaceContainerHighest, cs.outline, 36.dp)
                            },
                            headlineContent = { Text(e.id, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = { Text(if (e.active) stringResource(R.string.state_active) else stringResource(R.string.disabled)) },
                            trailingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(checked = e.active, onCheckedChange = { a ->
                                        items = list.map { if (it.id == e.id) it.copy(active = a) else it }
                                        act { api.setActive(pid, kind, e.id, a) }
                                    })
                                    IconButton(onClick = {
                                        items = list.filter { it.id != e.id }
                                        act { api.remove(pid, kind, e.id) }
                                    }) { Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.delete_item, e.id)) }
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Rewrites: custom DNS answer (A/AAAA for an IP, CNAME for a hostname). */
@Composable
private fun RewritesPane(api: NextDnsApi, pid: String) {
    val scope = rememberCoroutineScope()
    var items by remember(pid) { mutableStateOf<List<Rewrite>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var content by rememberSaveable { mutableStateOf("") }
    var reload by remember { mutableIntStateOf(0) }
    val cs = MaterialTheme.colorScheme

    LaunchedEffect(pid, reload) { guard({ err = it }) { items = api.rewrites(pid) } }

    fun act(block: suspend () -> Unit) = scope.launch {
        err = null
        guard({ err = it }) { block() }
        reload++
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item {
            SectionCard(
                stringResource(R.string.new_rewrite), Icons.Rounded.SwapHoriz,
                subtitle = stringResource(R.string.answer_a_domain_with_your_own_ip_or_host),
                iconContainer = cs.tertiaryContainer,
                iconContent = cs.onTertiaryContainer,
            ) {
                OutlinedTextField(
                    name, { name = it }, label = { Text(stringResource(R.string.domain)) }, placeholder = { Text("nas.home") },
                    leadingIcon = { Icon(Icons.Rounded.Language, null) },
                    singleLine = true, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(
                    content, { content = it }, label = { Text(stringResource(R.string.answer_ip_or_hostname)) }, placeholder = { Text("192.168.1.10") },
                    leadingIcon = { Icon(Icons.Rounded.SubdirectoryArrowRight, null) },
                    singleLine = true, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                Button(
                    onClick = {
                        val n = normalizeDomain(name)
                        val c = content.trim()
                        act { api.addRewrite(pid, n, c); name = ""; content = "" }
                    },
                    enabled = name.isNotBlank() && content.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.add_rewrite))
                }
                err?.let { ErrorBanner(it) }
            }
            Spacer(Modifier.height(16.dp))
        }
        val list = items
        when {
            list == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            list.isEmpty() -> item { EmptyState(Icons.Rounded.SwapHoriz, stringResource(R.string.no_rewrites_yet)) }
            else -> itemsIndexed(list, key = { _, r -> r.id }) { i, r ->
                Surface(shape = groupShape(i, list.size), color = cs.surfaceContainerLow) {
                    ListItem(
                        colors = ListItemDefaults.colors(containerColor = cs.surfaceContainerLow),
                        leadingContent = { IconBadge(Icons.Rounded.SwapHoriz, cs.tertiaryContainer, cs.onTertiaryContainer, 36.dp) },
                        headlineContent = { Text(r.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(listOfNotNull(r.type, r.content).joinToString(" → ")) },
                        trailingContent = {
                            IconButton(onClick = { act { api.delete(listOf("profiles", pid, "rewrites", r.id)) } }) {
                                Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.delete_item, r.name))
                            }
                        },
                    )
                }
            }
        }
    }
}
