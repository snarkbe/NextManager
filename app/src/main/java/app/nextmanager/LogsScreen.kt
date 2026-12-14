package app.nextmanager

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TIME = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault())
private val FULL = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss").withZone(ZoneId.systemDefault())
@Composable
private fun statusFilters() = listOf(
    null to stringResource(R.string.all),
    "blocked" to stringResource(R.string.filter_blocked),
    "allowed" to stringResource(R.string.filter_allowed),
    "default" to stringResource(R.string.filter_normal),
    "rewritten" to stringResource(R.string.filter_rewritten),
    "relayed" to stringResource(R.string.filter_relayed),
)

private data class StatusStyle(val label: String, val icon: ImageVector, val container: Color, val content: Color)

@Composable
private fun statusStyle(s: String): StatusStyle {
    val cs = MaterialTheme.colorScheme
    val sc = LocalStatusColors.current
    return when (s) {
        "blocked" -> StatusStyle(stringResource(R.string.status_blocked), Icons.Rounded.Block, cs.errorContainer, cs.onErrorContainer)
        "allowed" -> StatusStyle(stringResource(R.string.status_allowed), Icons.Rounded.CheckCircle, sc.successContainer, sc.onSuccessContainer)
        "rewritten" -> StatusStyle(stringResource(R.string.status_rewritten), Icons.Rounded.SwapHoriz, cs.tertiaryContainer, cs.onTertiaryContainer)
        "relayed" -> StatusStyle(stringResource(R.string.status_relayed), Icons.Rounded.Router, cs.secondaryContainer, cs.onSecondaryContainer)
        "error" -> StatusStyle(stringResource(R.string.error), Icons.Rounded.ErrorOutline, cs.errorContainer, cs.onErrorContainer)
        else -> StatusStyle(stringResource(R.string.status_normal), Icons.Rounded.Language, cs.surfaceContainerHighest, cs.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogsScreen(api: NextDnsApi, pid: String, query: LogQuery? = null, onQueryUsed: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    var status by rememberSaveable { mutableStateOf(query?.status) }
    var device by rememberSaveable(pid) { mutableStateOf(query?.device) }
    var searchInput by rememberSaveable { mutableStateOf(query?.search.orEmpty()) }
    var search by rememberSaveable { mutableStateOf(query?.search.orEmpty()) }
    var live by rememberSaveable { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    var devices by remember(pid) { mutableStateOf<List<Device>>(emptyList()) }
    var entries by remember { mutableStateOf<List<LogEntry>>(emptyList()) }
    var cursor by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<LogEntry?>(null) }

    LaunchedEffect(Unit) { onQueryUsed() }
    LaunchedEffect(pid) { devices = guard({}) { api.devices(pid) }.orEmpty() }

    // First page; in Live mode, reloaded every 5 s.
    LaunchedEffect(pid, status, device, search, reload, live) {
        do {
            loading = true
            err = null
            guard({ err = it }) { api.logs(pid, status, device, search, null) }?.let {
                entries = it.entries
                cursor = it.cursor
            }
            loading = false
            if (live) delay(5_000)
        } while (live)
    }

    fun loadMore() {
        val c = cursor ?: return
        if (loading) return
        loading = true
        scope.launch {
            guard({ err = it }) { api.logs(pid, status, device, search, c) }?.let {
                entries = entries + it.entries
                cursor = it.cursor
            }
            loading = false
        }
    }

    fun addTo(kind: String, domain: String) = scope.launch {
        guard({ toast(ctx, it) }) {
            api.add(pid, kind, domain)
            toast(ctx, str(R.string.domain_added_to_list, domain, kind))
        }
        selected = null
    }

    Column(Modifier.fillMaxSize()) {
        Surface(color = cs.surface) {
            Column(Modifier.padding(bottom = 8.dp)) {
                OutlinedTextField(
                    searchInput, { searchInput = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    placeholder = { Text(stringResource(R.string.search_a_domain)) },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = cs.surfaceContainerHigh,
                        focusedContainerColor = cs.surfaceContainerHigh,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (searchInput.isNotEmpty()) IconButton(onClick = { searchInput = ""; search = "" }) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.clear))
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search = searchInput.trim().lowercase() }),
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = live,
                        onClick = { live = !live },
                        label = { Text(stringResource(R.string.live)) },
                        leadingIcon = { Icon(if (live) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, Modifier.size(18.dp)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = cs.errorContainer,
                            selectedLabelColor = cs.onErrorContainer,
                            selectedLeadingIconColor = cs.onErrorContainer,
                        ),
                    )
                    DeviceFilter(devices, device) { device = it }
                    statusFilters().forEach { (s, label) ->
                        FilterChip(
                            selected = status == s,
                            onClick = { status = s },
                            label = { Text(label) },
                            leadingIcon = if (status == s) {
                                { Icon(Icons.Rounded.Check, null, Modifier.size(18.dp)) }
                            } else null,
                        )
                    }
                    IconButton(onClick = { reload++ }) { Icon(Icons.Rounded.Refresh, stringResource(R.string.refresh)) }
                }
            }
        }
        if (loading && entries.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
        err?.let { ErrorBanner(it, Modifier.padding(horizontal = 16.dp)) }
        if (!loading && entries.isEmpty() && err == null) EmptyState(Icons.Rounded.ManageHistory, stringResource(R.string.no_queries))
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            itemsIndexed(entries) { i, e ->
                LogRow(e, groupShape(i, if (cursor != null) entries.size + 1 else entries.size)) { selected = e }
            }
            if (cursor != null) item {
                LaunchedEffect(cursor) { loadMore() }
                Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                }
            }
        }
    }

    selected?.let { e ->
        val st = statusStyle(e.status)
        val sc = LocalStatusColors.current
        ModalBottomSheet(
            onDismissRequest = { selected = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                Modifier.padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    IconBadge(st.icon, st.container, st.content, 52.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(e.domain, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Pill(st.label, st.container, st.content)
                    }
                }
                Surface(shape = MaterialTheme.shapes.large, color = cs.surfaceContainerHigh) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Detail(Icons.Rounded.Schedule, stringResource(R.string.time), FULL.format(e.timestamp))
                        e.root?.let { Detail(Icons.Rounded.Language, stringResource(R.string.root_domain), it) }
                        e.device?.let { Detail(Icons.Rounded.Devices, stringResource(R.string.device), it) }
                        e.clientIp?.let { Detail(Icons.Rounded.Lan, stringResource(R.string.client_ip), it) }
                        e.protocol?.let { Detail(Icons.Rounded.Lock, stringResource(R.string.protocol), it) }
                        if (e.reasons.isNotEmpty()) Detail(Icons.Rounded.Info, stringResource(R.string.reasons), e.reasons.joinToString())
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = { addTo("allowlist", e.domain) },
                        modifier = Modifier.weight(1f).height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = sc.success, contentColor = sc.successContainer),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.allow))
                    }
                    Button(
                        onClick = { addTo("denylist", e.domain) },
                        modifier = Modifier.weight(1f).height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = cs.error, contentColor = cs.onError),
                    ) {
                        Icon(Icons.Rounded.Block, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.block))
                    }
                }
            }
        }
    }
}

@Composable
private fun Detail(icon: ImageVector, label: String, value: String) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.primary) },
        overlineContent = { Text(label) },
        headlineContent = { Text(value) },
    )
}

@Composable
fun DeviceFilter(devices: List<Device>, selected: String?, onSelect: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected != null,
            onClick = { open = true },
            label = { Text(devices.firstOrNull { it.id == selected }?.name ?: selected ?: stringResource(R.string.all_devices)) },
            leadingIcon = { Icon(Icons.Rounded.Devices, null, Modifier.size(18.dp)) },
            trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null) },
        )
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.all_devices)) },
                leadingIcon = { Icon(Icons.Rounded.Devices, null) },
                onClick = { onSelect(null); open = false },
            )
            devices.forEach { d ->
                DropdownMenuItem(
                    text = { Text(d.name) },
                    leadingIcon = { Icon(Icons.Rounded.PhoneAndroid, null) },
                    trailingIcon = { if (d.id == selected) Icon(Icons.Rounded.Check, null) },
                    onClick = { onSelect(d.id); open = false },
                )
            }
        }
    }
}

@Composable
private fun LogRow(e: LogEntry, shape: androidx.compose.ui.graphics.Shape, onClick: () -> Unit) {
    val st = statusStyle(e.status)
    val cs = MaterialTheme.colorScheme
    Surface(onClick = onClick, shape = shape, color = cs.surfaceContainerLow) {
        Row(
            Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconBadge(st.icon, st.container, st.content, 38.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    e.domain,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = if (e.status == "blocked") cs.error else cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Rounded.Devices, null, Modifier.size(14.dp), tint = cs.onSurfaceVariant)
                    Text(
                        e.device ?: e.clientIp ?: stringResource(R.string.device_unknown),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (e.reasons.isNotEmpty()) {
                    Text(
                        e.reasons.joinToString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(TIME.format(e.timestamp), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        }
    }
}
