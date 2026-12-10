package com.anon.privacy.firewall

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton

/** UI-facing snapshot of the downloaded filter lists. */
data class FilterListStatus(
    val adsCount: Int = 0,
    val trackerCount: Int = 0,
    val adsUpdatedAt: Long? = null,
    val trackersUpdatedAt: Long? = null,
    val updating: Boolean = false,
    val loaded: Boolean = false,
    val error: String? = null,
)

/**
 * Downloads, caches and serves the EasyList / EasyPrivacy filter lists.
 *
 * Both lists are reduced to domain sets ([FilterListParser]) and consulted by
 * the DNS firewall for every lookup. The raw lists are refreshed on login and
 * when the firewall screen asks for an update; conditional GETs keep that
 * cheap when nothing changed.
 */
@Singleton
class FilterListStore @Inject constructor(
    @ApplicationContext private val context: Context
) {

    enum class Kind(
        val key: String,
        val label: String,
        val url: String,
        val domainsFile: String,
        val exceptionsFile: String,
    ) {
        ADS(
            key = "ads",
            label = "EasyList",
            url = "https://easylist.to/easylist/easylist.txt",
            domainsFile = "easylist.domains.txt",
            exceptionsFile = "easylist.exceptions.txt",
        ),
        TRACKERS(
            key = "trackers",
            label = "EasyPrivacy",
            url = "https://easylist.to/easylist/easyprivacy.txt",
            domainsFile = "easyprivacy.domains.txt",
            exceptionsFile = "easyprivacy.exceptions.txt",
        ),
    }

    private data class RuleSet(
        val ads: Set<String> = emptySet(),
        val trackers: Set<String> = emptySet(),
        val exceptions: Set<String> = emptySet(),
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val dir = File(context.filesDir, "firewall")
    private val metaFile = File(dir, "meta.json")
    private val rules = AtomicReference(RuleSet())

    private val mutex = Mutex()
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var loaded = false

    private val _status = MutableStateFlow(FilterListStatus())
    val status: StateFlow<FilterListStatus> = _status.asStateFlow()

    /** Loads the cached lists once; safe to call from any thread. */
    suspend fun ensureLoaded() {
        if (loaded) return
        mutex.withLock {
            if (!loaded) withContext(Dispatchers.IO) { publishFromDisk() }
        }
    }

    /**
     * Starts an update that survives short-lived UI scopes such as the Auth
     * ViewModel being cleared when navigation leaves the auth destination.
     */
    fun refreshInBackground(force: Boolean = false) {
        backgroundScope.launch {
            try {
                updateIfStale(force)
            } catch (_: Exception) {
                // The cached lists remain usable when a refresh fails.
            }
        }
    }

    /**
     * Checks both lists for updates. Throttled to one conditional request per
     * list every [CHECK_INTERVAL_MS] unless [force] is set.
     */
    suspend fun updateIfStale(force: Boolean = false) {
        mutex.withLock {
            if (!loaded) withContext(Dispatchers.IO) { publishFromDisk() }
            val meta = withContext(Dispatchers.IO) { readMeta() }
            val checkedAt = meta.optLong("checkedAt", 0L)
            val fresh = checkedAt > 0 && System.currentTimeMillis() - checkedAt < CHECK_INTERVAL_MS
            if (!force && fresh) return
            if (_status.value.updating) return

            withContext(Dispatchers.IO) {
                _status.update { it.copy(updating = true, error = null) }
                try {
                    val current = readMeta()
                    val ads = fetch(Kind.ADS, current)
                    val trackers = fetch(Kind.TRACKERS, current)

                    ads?.let {
                        writeLines(Kind.ADS.domainsFile, it.domains)
                        writeLines(Kind.ADS.exceptionsFile, it.exceptions)
                    }
                    trackers?.let {
                        writeLines(Kind.TRACKERS.domainsFile, it.domains)
                        writeLines(Kind.TRACKERS.exceptionsFile, it.exceptions)
                    }

                    current.put("checkedAt", System.currentTimeMillis())
                    writeMeta(current)
                    publishFromDisk()
                } catch (e: Exception) {
                    _status.update {
                        it.copy(error = e.message ?: "Could not update the filter lists")
                    }
                } finally {
                    _status.update { it.copy(updating = false) }
                }
            }
        }
    }

    /**
     * True when [host] or any parent domain is covered by either list, unless an
     * exception (`@@`) rule whitelists it.
     */
    fun isBlocked(host: String): Boolean {
        if (host.isEmpty()) return false
        val set = rules.get()
        if (set.ads.isEmpty() && set.trackers.isEmpty()) return false

        var candidate = host.lowercase(java.util.Locale.ROOT).trimEnd('.')
        while (true) {
            if (candidate in set.exceptions) return false
            val dot = candidate.indexOf('.')
            if (dot < 0) break
            candidate = candidate.substring(dot + 1)
            if (!candidate.contains('.')) break
        }

        candidate = host.lowercase(java.util.Locale.ROOT).trimEnd('.')
        while (true) {
            if (candidate in set.ads || candidate in set.trackers) return true
            val dot = candidate.indexOf('.')
            if (dot < 0) break
            candidate = candidate.substring(dot + 1)
            if (!candidate.contains('.')) break
        }
        return false
    }

    // ---- internals (always called on Dispatchers.IO) ----

    private fun fetch(kind: Kind, meta: JSONObject): ParsedFilterList? {
        val entry = meta.optJSONObject(kind.key) ?: JSONObject()
        val builder = Request.Builder()
            .url(kind.url)
            .header("User-Agent", "AnonPrivacy/3.0 (filter updater)")
        entry.optString("etag").takeIf { it.isNotEmpty() }?.let { builder.header("If-None-Match", it) }
        entry.optString("lastModified").takeIf { it.isNotEmpty() }
            ?.let { builder.header("If-Modified-Since", it) }

        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 304) return null
            if (!response.isSuccessful) throw IOException("${kind.label}: HTTP ${response.code}")
            val body = response.body?.string() ?: throw IOException("${kind.label}: empty body")
            val parsed = FilterListParser.parse(body)
            if (parsed.domains.isEmpty()) {
                throw IOException("${kind.label}: no usable domain rules")
            }
            meta.put(
                kind.key,
                JSONObject()
                    .put("etag", response.header("ETag") ?: "")
                    .put("lastModified", response.header("Last-Modified") ?: "")
                    .put("updatedAt", System.currentTimeMillis())
                    .put("count", parsed.domains.size)
            )
            return parsed
        }
    }

    private fun publishFromDisk() {
        val ads = readDomainSet(Kind.ADS.domainsFile)
        val trackers = readDomainSet(Kind.TRACKERS.domainsFile)
        val exceptions = readDomainSet(Kind.ADS.exceptionsFile) +
            readDomainSet(Kind.TRACKERS.exceptionsFile)
        rules.set(RuleSet(ads = ads, trackers = trackers, exceptions = exceptions))

        val meta = readMeta()
        _status.update {
            it.copy(
                adsCount = ads.size,
                trackerCount = trackers.size,
                adsUpdatedAt = updatedAt(meta, Kind.ADS),
                trackersUpdatedAt = updatedAt(meta, Kind.TRACKERS),
                loaded = true,
            )
        }
        loaded = true
    }

    private fun updatedAt(meta: JSONObject, kind: Kind): Long? =
        meta.optJSONObject(kind.key)?.optLong("updatedAt", 0L)?.takeIf { it > 0L }

    private fun readDomainSet(name: String): Set<String> {
        val file = File(dir, name)
        if (!file.exists()) return emptySet()
        return try {
            file.bufferedReader().useLines { lines ->
                val set = HashSet<String>()
                lines.forEach { line -> if (line.isNotEmpty()) set.add(line) }
                set
            }
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun writeLines(name: String, values: Iterable<String>) {
        dir.mkdirs()
        val target = File(dir, name)
        val temp = File(dir, "$name.tmp")
        try {
            temp.bufferedWriter().use { writer ->
                for (value in values) {
                    writer.write(value)
                    writer.newLine()
                }
            }
            if (!temp.renameTo(target)) {
                target.delete()
                if (!temp.renameTo(target)) throw IOException("could not write $name")
            }
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    private fun readMeta(): JSONObject = try {
        if (metaFile.exists()) JSONObject(metaFile.readText()) else JSONObject()
    } catch (_: Exception) {
        JSONObject()
    }

    private fun writeMeta(meta: JSONObject) {
        dir.mkdirs()
        val temp = File(dir, "meta.json.tmp")
        try {
            temp.writeText(meta.toString())
            if (!temp.renameTo(metaFile)) {
                metaFile.delete()
                temp.renameTo(metaFile)
            }
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    private companion object {
        const val CHECK_INTERVAL_MS = 12 * 60 * 60 * 1000L
    }
}
