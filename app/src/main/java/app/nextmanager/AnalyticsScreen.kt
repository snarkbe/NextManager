package app.nextmanager

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** Filters handed to the Logs screen when a domain is tapped. */
data class LogQuery(val search: String, val status: String?, val device: String?)

/** [axis] formats the chart's end labels, [slot] the touched time slot. */
private enum class Period(@StringRes val label: Int, val from: String, val interval: String, val axis: String, val slot: String) {
    Day(R.string.period_1d, "-1d", "1h", "HH:mm", "HH:mm"),
    Week(R.string.period_7d, "-7d", "6h", "EEE d", "EEE d, HH:mm"),
    Month(R.string.period_30d, "-30d", "1d", "d MMM", "EEE d MMM"),
    Quarter(R.string.period_3m, "-3M", "1w", "d MMM", "d MMM"),
}

private class Rank(
    val kind: String,
    @StringRes val title: Int,
    val icon: ImageVector,
    val params: Map<String, String> = emptyMap(),
    val blocked: Boolean = false,
)

private val DOMAINS = Rank("domains", R.string.top_domains, Icons.Rounded.Language)
private val BLOCKED = Rank("domains", R.string.top_blocked_domains, Icons.Rounded.Block, mapOf("status" to "blocked"), blocked = true)
private val REASONS = Rank("reasons", R.string.block_reasons, Icons.Rounded.Policy, blocked = true)
private val DEVICES = Rank("devices", R.string.top_devices, Icons.Rounded.Devices)
private val COUNTRIES = Rank("destinations", R.string.top_countries, Icons.Rounded.Public, mapOf("type" to "countries"))
private val PROTOCOLS = Rank("protocols", R.string.top_protocols, Icons.Rounded.Lock)
private val RANKS = listOf(DOMAINS, BLOCKED, REASONS, DEVICES, COUNTRIES, PROTOCOLS)

@Composable
fun AnalyticsScreen(api: NextDnsApi, pid: String, openLogs: (LogQuery) -> Unit) {
    var period by rememberSaveable { mutableStateOf(Period.Day) }
    var device by rememberSaveable(pid) { mutableStateOf<String?>(null) }
    var devices by remember(pid) { mutableStateOf<List<Device>>(emptyList()) }
    var counts by remember { mutableStateOf<Map<String, Long>?>(null) }
    var series by remember { mutableStateOf<Series?>(null) }
    var ranks by remember { mutableStateOf<Map<Rank, List<Ranked>>>(emptyMap()) }
    var err by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }

    LaunchedEffect(pid) { devices = guard({}) { api.devices(pid) }.orEmpty() }
    LaunchedEffect(pid, period, device, reload) {
        err = null
        counts = null
        series = null
        ranks = emptyMap()
        val onErr: (String) -> Unit = { err = it }
        launch { counts = guard(onErr) { api.statusCounts(pid, period.from, device) } }
        launch { series = guard(onErr) { api.series(pid, period.from, period.interval, device) } }
        RANKS.forEach { r ->
            launch { guard(onErr) { api.top(pid, r.kind, period.from, device, r.params) }?.let { ranks = ranks + (r to it) } }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DeviceFilter(devices, device) { device = it }
                Period.entries.forEach { p ->
                    FilterChip(selected = p == period, onClick = { period = p }, label = { Text(stringResource(p.label)) })
                }
            }
        }
        err?.let { e ->
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ErrorBanner(e)
                    FilledTonalButton(onClick = { reload++ }) { Text(stringResource(R.string.retry)) }
                }
            }
        }
        item { CountTiles(counts) }
        item {
            SectionCard(stringResource(R.string.queries_over_time), Icons.Rounded.Timeline, stringResource(R.string.chart_hint)) {
                QueryChart(series, period, loading = err == null)
            }
        }
        // A per-device breakdown says nothing once a single device is selected.
        items(RANKS.filter { it != DEVICES || device == null }) { r ->
            val onClick: ((Ranked) -> Unit)? = when (r) {
                DOMAINS, BLOCKED -> { row -> openLogs(LogQuery(row.key, if (r.blocked) "blocked" else null, device)) }
                DEVICES -> { row -> device = row.key }
                else -> null
            }
            RankCard(r, ranks[r], loading = err == null, onClick)
        }
    }
}

@Composable
private fun QueryChart(s: Series?, period: Period, loading: Boolean) {
    val cs = MaterialTheme.colorScheme
    val colors = LocalChartColors.current
    val fmt = remember(period) { DateTimeFormatter.ofPattern(period.axis, Locale.getDefault()).withZone(ZoneId.systemDefault()) }
    val slotFmt = remember(period) { DateTimeFormatter.ofPattern(period.slot, Locale.getDefault()).withZone(ZoneId.systemDefault()) }
    var sel by remember(s) { mutableStateOf<Int?>(null) }
    val n = s?.times?.size ?: 0

    // Legend, doubling as the readout of the touched time slot.
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        LegendItem(colors.total, stringResource(R.string.queries), sel?.let { s?.total?.get(it) })
        LegendItem(colors.blocked, stringResource(R.string.stat_blocked), sel?.let { s?.blocked?.get(it) })
        Spacer(Modifier.weight(1f))
        sel?.let { Text(slotFmt.format(s!!.times[it]), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant) }
    }
    when {
        s == null -> Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
            if (loading) CircularProgressIndicator()
        }
        n < 2 -> Text(stringResource(R.string.no_data), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        else -> {
            val max = niceCeil(s.total.max())
            val measurer = rememberTextMeasurer()
            val labelStyle = MaterialTheme.typography.labelSmall.copy(color = cs.onSurfaceVariant)
            // Left gutter for the gridline labels, so they never sit on the curves.
            val labels = listOf(max / 2, max).associateWith { measurer.measure(compact(it), labelStyle) }
            val gutter = labels.values.maxOf { it.size.width } + with(LocalDensity.current) { 8.dp.toPx() }
            val grid = cs.outlineVariant
            val ring = cs.surfaceContainerLow
            val cross = cs.onSurfaceVariant
            fun index(x: Float, width: Int) = ((x - gutter) / (width - gutter) * (n - 1)).roundToInt().coerceIn(0, n - 1)
            Canvas(
                Modifier.fillMaxWidth().height(180.dp)
                    .pointerInput(s) { detectTapGestures { sel = index(it.x, size.width) } }
                    .pointerInput(s) { detectHorizontalDragGestures { ch, _ -> sel = index(ch.position.x, size.width) } },
            ) {
                val top = 8.dp.toPx()
                val h = size.height - top
                fun x(k: Int) = gutter + (size.width - gutter) * k / (n - 1)
                fun y(v: Long) = top + h * (1 - v.toFloat() / max)
                fun path(values: List<Long>, area: Boolean) = Path().apply {
                    values.forEachIndexed { k, v -> if (k == 0) moveTo(x(k), y(v)) else lineTo(x(k), y(v)) }
                    if (area) {
                        lineTo(x(n - 1), y(0))
                        lineTo(x(0), y(0))
                        close()
                    }
                }
                listOf(0L, max / 2, max).forEach { v ->
                    drawLine(grid, Offset(gutter, y(v)), Offset(size.width, y(v)), 1.dp.toPx())
                    labels[v]?.let { drawText(it, topLeft = Offset(0f, y(v) - it.size.height / 2)) }
                }
                val stroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                drawPath(path(s.total, true), colors.total.copy(alpha = 0.12f))
                drawPath(path(s.blocked, true), colors.blocked.copy(alpha = 0.18f))
                drawPath(path(s.total, false), colors.total, style = stroke)
                drawPath(path(s.blocked, false), colors.blocked, style = stroke)
                sel?.let { k ->
                    drawLine(cross, Offset(x(k), top), Offset(x(k), size.height), 1.dp.toPx())
                    listOf(s.total[k] to colors.total, s.blocked[k] to colors.blocked).forEach { (v, c) ->
                        drawCircle(ring, 6.dp.toPx(), Offset(x(k), y(v)))
                        drawCircle(c, 4.dp.toPx(), Offset(x(k), y(v)))
                    }
                }
            }
            Row(Modifier.padding(start = with(LocalDensity.current) { gutter.toDp() })) {
                Text(fmt.format(s.times.first()), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                Text(fmt.format(s.times.last()), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LegendItem(color: Color, label: String, value: Long?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        value?.let { Text("%,d".format(it), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun RankCard(r: Rank, rows: List<Ranked>?, loading: Boolean, onClick: ((Ranked) -> Unit)?) {
    val cs = MaterialTheme.colorScheme
    val bar = if (r.blocked) LocalChartColors.current.blocked else LocalChartColors.current.total
    val hint = when (r) {
        DOMAINS, BLOCKED -> stringResource(R.string.tap_domain_hint)
        DEVICES -> stringResource(R.string.tap_device_hint)
        else -> null
    }
    SectionCard(
        stringResource(r.title), r.icon, hint,
        iconContainer = if (r.blocked) cs.errorContainer else cs.primaryContainer,
        iconContent = if (r.blocked) cs.onErrorContainer else cs.onPrimaryContainer,
    ) {
        when {
            rows == null -> if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            rows.isEmpty() -> Text(stringResource(R.string.no_data), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            else -> {
                val max = rows.maxOf { it.queries }.coerceAtLeast(1)
                val unidentified = stringResource(R.string.unidentified_devices)
                Column {
                    rows.forEach { row ->
                        Column(
                            Modifier.fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .then(if (onClick != null) Modifier.clickable { onClick(row) } else Modifier)
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (row.key == NextDnsApi.UNIDENTIFIED) unidentified else row.label,
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text("%,d".format(row.queries), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            }
                            Box(
                                Modifier.fillMaxWidth((row.queries.toFloat() / max).coerceAtLeast(0.01f))
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(bar),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Rounds up to a round step (1, 1.2, 1.5, 2… × 10ⁿ) so the curve fills the chart and labels stay readable. */
private fun niceCeil(v: Long): Long {
    if (v <= 0) return 1
    val p = 10.0.pow(floor(log10(v.toDouble())))
    return (listOf(1.0, 1.2, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 8.0, 10.0).first { it * p >= v } * p).toLong()
}
