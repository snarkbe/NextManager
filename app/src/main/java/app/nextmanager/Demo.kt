package app.nextmanager

import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.random.Random

/**
 * Made-up account for screenshots: in a debug build, sign in with the API key "demo".
 * Every request is answered locally and writes are ignored. Callers check BuildConfig.DEBUG,
 * so R8 drops this object from release builds.
 */
object Demo {
    const val KEY = "demo"
    const val PROFILE = "a1b2c3"
    @Volatile var on = false

    val interceptor = Interceptor { chain ->
        val req = chain.request()
        if (!on) return@Interceptor chain.proceed(req)
        val body = if (req.method == "GET") answer(req) else JSONObject()
        Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body(body.toString().toResponseBody("application/json".toMediaType())).build()
    }

    private const val FINGERPRINT = "fpd3m0a1b2c3"
    private val DEVICES = listOf("Pixel" to 0.34, "MacBook Air" to 0.27, "Living room TV" to 0.18, "iPad" to 0.13, NextDnsApi.UNIDENTIFIED to 0.08)
    private val DOMAINS = listOf(
        "googleapis.com", "apple.com", "icloud.com", "whatsapp.net", "spotify.com", "netflix.com",
        "github.com", "wikipedia.org", "cloudflare.com", "microsoft.com",
    )
    private val BLOCKED = listOf(
        "doubleclick.net", "google-analytics.com", "app-measurement.com", "graph.facebook.com", "ads.tiktok.com",
        "scorecardresearch.com", "crashlytics.com", "adservice.google.com", "amazon-adsystem.com", "taboola.com",
    )
    private val REASONS = listOf(
        "nextdns-recommended" to "NextDNS Ads & Trackers Blocklist", "oisd" to "OISD",
        "native-tracking-apple" to "Native Tracking Protection (Apple)", "disguised-trackers" to "Disguised Third-Party Trackers",
    )

    private fun answer(req: Request): JSONObject {
        val url = req.url
        if (url.host.endsWith("test.nextdns.io")) return JSONObject()
            .put("status", "ok").put("protocol", "DOT").put("profile", FINGERPRINT)
            .put("deviceName", "Pixel").put("server", "zepto-bru-1").put("srcIP", "203.0.113.42")
        val p = url.pathSegments
        val scale = if (url.queryParameter("device") != null) 0.3 else 1.0
        return when {
            p == listOf("profiles") -> data(
                JSONObject().put("id", PROFILE).put("name", "Home").put("fingerprint", FINGERPRINT),
                JSONObject().put("id", "d4e5f6").put("name", "Kids"),
            )
            p.size == 2 && p[0] == "profiles" -> JSONObject().put("data", profile(p[1]))
            p.firstOrNull() == "privacy" -> data(*profile(PROFILE).getJSONObject("privacy").getJSONArray(p[1]).let { a ->
                Array(a.length()) { a.getJSONObject(it) }
            })
            p.getOrNull(2) == "allowlist" -> data(entry("apple.com"), entry("spotify.com"), entry("my-bank.example", false))
            p.getOrNull(2) == "denylist" -> data(entry("tiktok.com"), entry("ads.example.com"), entry("casino.example", false))
            p.getOrNull(2) == "rewrites" -> data(
                JSONObject().put("id", "r1").put("name", "nas.home").put("type", "A").put("content", "192.168.1.20"),
                JSONObject().put("id", "r2").put("name", "printer.home").put("type", "A").put("content", "192.168.1.30"),
            )
            p.getOrNull(2) == "logs" -> logs(url.queryParameter("status"), url.queryParameter("search"))
            p.getOrNull(3) == "status;series" -> series(url.queryParameter("from"), url.queryParameter("interval"), scale)
            p.getOrNull(3) == "status" -> data(
                count("status", "default", 48_230 * scale), count("status", "blocked", 9_874 * scale), count("status", "allowed", 412 * scale),
            )
            p.getOrNull(3) == "domains" ->
                ranked("domain", if (url.queryParameter("status") == "blocked") BLOCKED else DOMAINS, 4_800 * scale)
            p.getOrNull(3) == "reasons" -> data(*REASONS.mapIndexed { i, (id, name) ->
                JSONObject().put("id", id).put("name", name).put("queries", (7_100 * scale / (i + 1)).toLong())
            }.toTypedArray())
            p.getOrNull(3) == "devices" -> data(*DEVICES.map { (name, share) ->
                JSONObject().put("id", if (name == NextDnsApi.UNIDENTIFIED) name else "dev-" + name.hashCode().toUInt())
                    .put("name", if (name == NextDnsApi.UNIDENTIFIED) null else name).put("queries", (58_000 * share * scale).toLong())
            }.toTypedArray())
            p.getOrNull(3) == "destinations" -> ranked("code", listOf("US", "IE", "NL", "DE", "FR", "BE", "GB"), 21_000 * scale)
            p.getOrNull(3) == "protocols" -> data(
                count("protocol", "DNS-over-TLS", 31_400 * scale), count("protocol", "DNS-over-HTTPS", 22_100 * scale),
                count("protocol", "UDP", 4_600 * scale),
            )
            else -> data()
        }
    }

    private fun data(vararg items: JSONObject) = JSONObject().put("data", JSONArray(items.toList()))
    private fun entry(id: String, active: Boolean = true) = JSONObject().put("id", id).put("active", active)
    private fun count(key: String, value: String, queries: Double) = JSONObject().put(key, value).put("queries", queries.toLong())
    private fun ranked(key: String, values: List<String>, top: Double) =
        data(*values.mapIndexed { i, v -> count(key, v, top * 0.72.pow(i)) }.toTypedArray())

    private fun Double.pow(n: Int) = Math.pow(this, n.toDouble())

    private fun series(from: String?, interval: String?, scale: Double): JSONObject {
        val step = seconds(interval ?: "1h")
        val n = (seconds((from ?: "-1d").removePrefix("-")) / step).toInt().coerceIn(2, 60)
        val end = Instant.now().truncatedTo(ChronoUnit.HOURS)
        val times = (n - 1 downTo 0).map { end.minusSeconds(it * step).toString() }
        val rnd = Random(n)
        // Daily rhythm for hourly buckets, flatter otherwise.
        val total = times.indices.map { i ->
            val hour = (end.minusSeconds((n - 1 - i) * step).epochSecond / 3600 % 24).toInt()
            val wave = if (step < 86400) 0.35 + 0.65 * Math.sin(Math.PI * ((hour + 17) % 24) / 24).coerceAtLeast(0.1) else 1.0
            (2_400 * step / 3600.0 * wave * (0.85 + 0.3 * rnd.nextDouble()) * scale).toLong().coerceAtLeast(1)
        }
        val blocked = total.map { (it * (0.15 + 0.08 * rnd.nextDouble())).toLong() }
        return JSONObject()
            .put("data", JSONArray(listOf(
                JSONObject().put("status", "default").put("queries", JSONArray(total.zip(blocked) { t, b -> t - b })),
                JSONObject().put("status", "blocked").put("queries", JSONArray(blocked)),
            )))
            .put("meta", JSONObject().put("series", JSONObject().put("times", JSONArray(times))))
    }

    private fun seconds(span: String): Long {
        val unit = when (span.last()) { 'h' -> 3600L; 'd' -> 86400L; 'w' -> 604800L; 'M' -> 2592000L; else -> 3600L }
        return (span.dropLast(1).toLongOrNull() ?: 1) * unit
    }

    private fun logs(status: String?, search: String?): JSONObject {
        val rnd = Random(7)
        val now = Instant.now()
        val rows = (0 until 60).map { i ->
            val blocked = i % 4 == 1
            val domain = if (blocked) BLOCKED[i % BLOCKED.size] else DOMAINS[i % DOMAINS.size]
            val device = DEVICES[i % (DEVICES.size - 1)].first
            JSONObject()
                .put("timestamp", now.minusSeconds(i * 37L + rnd.nextLong(20)).toString())
                .put("domain", (if (i % 3 == 0) "www." else "") + domain).put("root", domain)
                .put("status", if (blocked) "blocked" else if (i == 6) "allowed" else "default")
                .put("protocol", if (i % 2 == 0) "DNS-over-TLS" else "DNS-over-HTTPS")
                .put("clientIp", "203.0.113.42")
                .put("device", JSONObject().put("id", "dev-" + device.hashCode().toUInt()).put("name", device))
                .put("reasons", JSONArray(if (blocked) listOf(JSONObject().put("id", REASONS[0].first).put("name", REASONS[0].second)) else emptyList()))
        }.filter { (status == null || it.getString("status") == status) && (search == null || search in it.getString("domain")) }
        return data(*rows.toTypedArray()).put("meta", JSONObject().put("pagination", JSONObject().put("cursor", JSONObject.NULL)))
    }

    private fun profile(id: String): JSONObject {
        val security = JSONObject()
        listOf(
            "threatIntelligenceFeeds", "aiThreatDetection", "googleSafeBrowsing", "cryptojacking", "dnsRebinding",
            "idnHomographs", "typosquatting", "dga", "nrd", "newlyActiveDomains", "algorithmicallyGeneratedDomains",
            "ddns", "parking", "csam", "freeHostingDomains", "tunnelingEndpoints", "untrustedCertificates",
            "decentralizedWebGateways", "highRiskTlds", "dataDropServices", "residentialHosting", "dnsPayloadDelivery",
        ).forEachIndexed { i, k -> security.put(k, i % 5 != 3) }
        return JSONObject()
            .put("id", id).put("name", if (id == PROFILE) "Home" else "Kids").put("fingerprint", FINGERPRINT)
            .put("setup", JSONObject()
                .put("ipv6", JSONArray(listOf("2a07:a8c0::a1:b2c3", "2a07:a8c1::a1:b2c3")))
                .put("linkedIp", JSONObject().put("servers", JSONArray(listOf("45.90.28.0", "45.90.30.0")))
                    .put("ip", "203.0.113.42").put("updateToken", "demo"))
                .put("dnscrypt", "sdns://AgEAAAAAAAAAAAAOZG5zLm5leHRkbnMuaW8HL2ExYjJjMw"))
            .put("security", security)
            .put("privacy", JSONObject()
                .put("blocklists", JSONArray(listOf(
                    JSONObject().put("id", "nextdns-recommended").put("name", "NextDNS Ads & Trackers Blocklist"),
                    JSONObject().put("id", "oisd").put("name", "OISD"),
                )))
                .put("natives", JSONArray(listOf(
                    JSONObject().put("id", "apple").put("name", "Apple"),
                    JSONObject().put("id", "samsung").put("name", "Samsung"),
                    JSONObject().put("id", "windows").put("name", "Windows"),
                )))
                .put("disguisedTrackers", true).put("allowAffiliate", true).put("rotatingAdDomains", true))
            .put("parentalControl", JSONObject()
                .put("services", JSONArray(listOf(
                    JSONObject().put("id", "tiktok").put("active", true).put("recreation", false),
                    JSONObject().put("id", "fortnite").put("active", false).put("recreation", false),
                )))
                .put("categories", JSONArray(listOf(
                    JSONObject().put("id", "gambling").put("active", true).put("recreation", false),
                    JSONObject().put("id", "porn").put("active", true).put("recreation", false),
                )))
                .put("safeSearch", true).put("youtubeRestrictedMode", false).put("blockBypass", true))
            .put("settings", JSONObject()
                .put("logs", JSONObject().put("enabled", true).put("retention", 7776000).put("location", "eu")
                    .put("drop", JSONObject().put("ip", false).put("domain", false)))
                .put("blockPage", JSONObject().put("enabled", true))
                .put("performance", JSONObject().put("ecs", true).put("cacheBoost", true).put("cnameFlattening", true))
                .put("web3", false).put("bav", true).put("csam", true))
    }
}
