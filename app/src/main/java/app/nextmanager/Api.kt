package app.nextmanager

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit

data class Profile(val id: String, val name: String, val fingerprint: String? = null) {
    /** test.nextdns.io returns the profile fingerprint, not its id. */
    fun matches(testProfile: String?) = testProfile != null && (testProfile == id || testProfile == fingerprint)
}
data class ListEntry(val id: String, val active: Boolean)
data class Device(val id: String, val name: String)
data class LinkedIp(val servers: List<String>, val ip: String?, val updateToken: String?)
data class ProfileDetail(
    val name: String,
    val ipv6: List<String>,
    val linkedIp: LinkedIp?,
    val dnscrypt: String?,
    val logsEnabled: Boolean,
)
data class LogEntry(
    val timestamp: Instant,
    val domain: String,
    val root: String?,
    val status: String,
    val protocol: String?,
    val clientIp: String?,
    val device: String?,
    val reasons: List<String>,
)
data class Rewrite(val id: String, val name: String, val type: String?, val content: String)
data class Option(val id: String, val name: String)
data class Ranked(val key: String, val label: String, val queries: Long)
data class Series(val times: List<java.time.Instant>, val total: List<Long>, val blocked: List<Long>)
data class LogPage(val entries: List<LogEntry>, val cursor: String?)
data class DeviceTest(
    val usingNextDns: Boolean,
    val profile: String?,
    val protocol: String?,
    val deviceName: String?,
    val server: String?,
    val clientIp: String?,
)

class ApiException(message: String) : Exception(message)

private val http = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS)
    .apply { if (BuildConfig.DEBUG) addInterceptor(Demo.interceptor) }.build()
private val JSON = "application/json".toMediaType()
private const val BASE = "https://api.nextdns.io"
private fun errorText(code: String?) = when (code) {
    "duplicate" -> str(R.string.already_exists)
    "listLimitExceeded" -> str(R.string.list_limit_reached)
    "conflict" -> str(R.string.conflicts_with_an_existing_entry)
    "rateLimit" -> str(R.string.too_many_requests_try_again_in_a_minute)
    "insufficientRole" -> str(R.string.insufficient_rights_on_this_profile)
    "notFound" -> str(R.string.not_found)
    else -> null
}

/** Client for the official NextDNS API (https://docs.nextdns.io/). */
class NextDnsApi(private val apiKey: String) {
    init { if (BuildConfig.DEBUG) Demo.on = apiKey == Demo.KEY }

    private suspend fun call(method: String, url: HttpUrl, body: JSONObject? = null): JSONObject =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url).header("X-Api-Key", apiKey)
                .method(method, body?.toString()?.toRequestBody(JSON)).build()
            http.newCall(req).execute().use { r ->
                val text = r.body?.string().orEmpty()
                val obj = text.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() } ?: JSONObject()
                if (r.code == 401 || r.code == 403) throw ApiException(str(R.string.error_invalid_key, r.code))
                val errors = obj.optJSONArray("errors")
                if (!r.isSuccessful || errors != null) {
                    val e = errors?.optJSONObject(0)
                    val code = e?.str("code")
                    val msg = errorText(code) ?: listOfNotNull(code, e?.str("detail")).joinToString(" : ")
                    throw ApiException(msg.ifEmpty { str(R.string.error_http, r.code) })
                }
                obj
            }
        }

    private fun url(vararg segments: String, query: Map<String, String?> = emptyMap()): HttpUrl =
        BASE.toHttpUrl().newBuilder().apply {
            segments.forEach { addPathSegment(it) }
            query.forEach { (k, v) -> if (!v.isNullOrEmpty()) addQueryParameter(k, v) }
        }.build()

    suspend fun profiles(): List<Profile> =
        call("GET", url("profiles")).optJSONArray("data").objects().map {
            val id = it.getString("id")
            Profile(id, it.str("name") ?: id, it.str("fingerprint"))
        }

    suspend fun profile(id: String): ProfileDetail {
        val d = call("GET", url("profiles", id)).getJSONObject("data")
        val setup = d.optJSONObject("setup")
        val linked = setup?.optJSONObject("linkedIp")
        return ProfileDetail(
            name = d.str("name") ?: id,
            ipv6 = setup?.optJSONArray("ipv6").strings(),
            linkedIp = linked?.let { LinkedIp(it.optJSONArray("servers").strings(), it.str("ip"), it.str("updateToken")) },
            dnscrypt = setup?.str("dnscrypt"),
            logsEnabled = d.optJSONObject("settings")?.optJSONObject("logs")?.optBoolean("enabled", true) ?: true,
        )
    }

    /** kind = "allowlist" or "denylist". */
    suspend fun list(profile: String, kind: String): List<ListEntry> =
        call("GET", url("profiles", profile, kind)).optJSONArray("data").objects().map {
            ListEntry(it.getString("id"), it.optBoolean("active", true))
        }

    suspend fun add(profile: String, kind: String, domain: String) {
        call("POST", url("profiles", profile, kind), JSONObject().put("id", domain).put("active", true))
    }

    suspend fun setActive(profile: String, kind: String, domain: String, active: Boolean) {
        call("PATCH", url("profiles", profile, kind, domain), JSONObject().put("active", active))
    }

    suspend fun remove(profile: String, kind: String, domain: String) {
        call("DELETE", url("profiles", profile, kind, domain))
    }

    /** Raw profile (security, privacy, parentalControl, settings…) for the Settings screen. */
    suspend fun profileJson(id: String): JSONObject = call("GET", url("profiles", id)).getJSONObject("data")

    /** Partial PATCH: only the fields present in [body] change. */
    suspend fun patchProfile(id: String, body: JSONObject) {
        call("PATCH", url("profiles", id), body)
    }

    suspend fun post(path: List<String>, body: JSONObject) {
        call("POST", url(*path.toTypedArray()), body)
    }

    suspend fun patch(path: List<String>, body: JSONObject) {
        call("PATCH", url(*path.toTypedArray()), body)
    }

    suspend fun delete(path: List<String>) {
        call("DELETE", url(*path.toTypedArray()))
    }

    /** Global catalog: kind = "blocklists" or "natives". */
    suspend fun catalog(kind: String): List<Option> =
        call("GET", url("privacy", kind)).optJSONArray("data").objects().map {
            val id = it.getString("id")
            Option(id, it.str("name") ?: id)
        }

    suspend fun rewrites(profile: String): List<Rewrite> =
        call("GET", url("profiles", profile, "rewrites")).optJSONArray("data").objects().map {
            Rewrite(it.getString("id"), it.getString("name"), it.str("type"), it.optString("content"))
        }

    suspend fun addRewrite(profile: String, name: String, content: String) {
        call("POST", url("profiles", profile, "rewrites"), JSONObject().put("name", name).put("content", content))
    }

    /** Deletes all logs and the analytics derived from them. Irreversible. */
    suspend fun clearLogs(profile: String) {
        call("DELETE", url("profiles", profile, "logs"))
    }

    /** Total and blocked queries per time bucket ([interval] like "1h", "1d"). */
    suspend fun series(profile: String, from: String, interval: String, device: String?): Series {
        val o = call("GET", url("profiles", profile, "analytics", "status;series",
            query = mapOf("from" to from, "interval" to interval, "device" to device)))
        val times = o.optJSONObject("meta")?.optJSONObject("series")?.optJSONArray("times").strings()
        val total = LongArray(times.size)
        val blocked = LongArray(times.size)
        o.optJSONArray("data").objects().forEach { row ->
            val q = row.optJSONArray("queries") ?: return@forEach
            for (i in 0 until minOf(times.size, q.length())) {
                total[i] += q.optLong(i)
                if (row.optString("status") == "blocked") blocked[i] += q.optLong(i)
            }
        }
        return Series(times.map(java.time.Instant::parse), total.toList(), blocked.toList())
    }

    /** Top rows of an analytics breakdown: domains, reasons, devices, destinations, protocols… */
    suspend fun top(profile: String, kind: String, from: String, device: String?, params: Map<String, String>): List<Ranked> =
        call("GET", url("profiles", profile, "analytics", kind,
            query = mapOf("from" to from, "device" to device, "limit" to "10") + params))
            .optJSONArray("data").objects().map {
                val key = it.str("domain") ?: it.str("id") ?: it.str("code") ?: it.str("protocol") ?: ""
                Ranked(key, it.str("name") ?: key, it.optLong("queries"))
            }

    suspend fun devices(profile: String): List<Device> =
        call("GET", url("profiles", profile, "analytics", "devices", query = mapOf("from" to "-30d", "limit" to "500")))
            .optJSONArray("data").objects().map {
                val id = it.getString("id")
                Device(id, it.str("name") ?: if (id == UNIDENTIFIED) str(R.string.unidentified_devices) else id)
            }

    /** Query count per status (default, blocked, allowed…) over the last 24 h. */
    suspend fun statusCounts(profile: String, from: String = "-1d", device: String? = null): Map<String, Long> =
        call("GET", url("profiles", profile, "analytics", "status", query = mapOf("from" to from, "device" to device)))
            .optJSONArray("data").objects().associate { it.getString("status") to it.optLong("queries") }

    suspend fun logs(profile: String, status: String?, device: String?, search: String?, cursor: String?): LogPage {
        val o = call(
            "GET", url(
                "profiles", profile, "logs",
                query = mapOf("status" to status, "device" to device, "search" to search, "cursor" to cursor, "limit" to "100"),
            )
        )
        val entries = o.optJSONArray("data").objects().map {
            val dev = it.optJSONObject("device")
            LogEntry(
                timestamp = OffsetDateTime.parse(it.getString("timestamp")).toInstant(),
                domain = it.getString("domain"),
                root = it.str("root"),
                status = it.str("status") ?: "default",
                protocol = it.str("protocol"),
                clientIp = it.str("clientIp"),
                device = dev?.let { d -> d.str("name") ?: d.str("id") },
                reasons = it.optJSONArray("reasons").objects().mapNotNull { r -> r.str("name") ?: r.str("id") },
            )
        }
        return LogPage(entries, o.optJSONObject("meta")?.optJSONObject("pagination")?.str("cursor"))
    }

    companion object {
        const val UNIDENTIFIED = "__UNIDENTIFIED__"

        /**
         * Queries test.nextdns.io through the system DNS: tells whether THIS device uses NextDNS.
         * Random subdomain to bypass the DNS cache (bare test.nextdns.io returns an HTML page).
         */
        suspend fun testDevice(): DeviceTest = withContext(Dispatchers.IO) {
            val sub = (1..20).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString("")
            val req = Request.Builder().url("https://$sub.test.nextdns.io/").build()
            http.newCall(req).execute().use { r ->
                val o = JSONObject(r.body?.string().orEmpty())
                DeviceTest(
                    usingNextDns = o.optString("status") == "ok",
                    profile = o.str("profile") ?: o.str("configuration"),
                    protocol = o.str("protocol"),
                    deviceName = o.str("deviceName") ?: o.str("clientName"),
                    server = o.str("server"),
                    clientIp = o.str("srcIP"),
                )
            }
        }

        /** Links this phone's current public IP to the profile. */
        suspend fun linkIp(profile: String, token: String): String = withContext(Dispatchers.IO) {
            val req = Request.Builder().url("https://link-ip.nextdns.io/$profile/$token").build()
            http.newCall(req).execute().use { r ->
                if (!r.isSuccessful) throw ApiException(str(R.string.error_link_ip, r.code))
                r.body?.string().orEmpty().trim()
            }
        }
    }
}

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

private fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { getString(it) }

private fun JSONObject.str(k: String): String? = if (isNull(k)) null else optString(k).ifEmpty { null }
