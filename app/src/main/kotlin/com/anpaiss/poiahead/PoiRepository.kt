package com.anpaiss.poiahead

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Cache locale dei POI con aree già coperte.
 *
 * Le fontanelle cambiano raramente: TTL lungo (30 giorni). Un'area coperta e
 * fresca evita la query Overpass — così il giro funziona anche senza tethering,
 * purché la zona sia stata scaricata almeno una volta.
 */
class PoiRepository internal constructor(
    /** The cache file itself: the app passes its filesDir one, tests a temp file. */
    private val file: File,
    private val logger: PoiAheadLogger?,
    /** Tried in order, the order asked at each download ([Transports.ordered]); see [HttpTransport]. */
    private val transports: () -> List<HttpTransport>,
    /** The rider's location consent, asked before every download and again before its result is kept. */
    private val allowed: () -> Boolean = { true },
) {
    internal constructor(
        file: File, logger: PoiAheadLogger?, transports: List<HttpTransport>, allowed: () -> Boolean = { true },
    ) : this(file, logger, { transports }, allowed)

    constructor(
        context: Context,
        logger: PoiAheadLogger,
        transports: () -> List<HttpTransport>,
    ) : this(File(context.filesDir, "poi_cache.json"), logger, transports, Prefs(context).let { p -> { p.locationConsent } })

    private data class Area(val s: Double, val w: Double, val n: Double, val e: Double, val ts: Long)

    private val pois  = LinkedHashMap<String, Poi>()   // id → poi
    private val areas = mutableListOf<Area>()
    private var loadedStamp = 0L  // lastModified del file al momento del load/save
    private var loadedGen = 0L    // saveGen at the last load/save of this instance
    /** allPois() as last built: the ticker asks every 5 s, the POIs change only on a fetch or a reload. */
    private var listCache: List<Poi>? = null

    companion object {
        private const val TTL_MS = 30L * 24 * 3600 * 1000  // 30 giorni
        private const val MAX_AREAS = 30
        /**
         * The extension and the app each have a repository on the same file (Gemini 5.A.3): one lock for both, so a
         * save reads the other's areas first instead of writing over them, and one download at a time in the process.
         */
        private val fileLock = Any()
        @Volatile private var fetchInFlight = false
        /**
         * Saves in this process, under [fileLock]: two saves in the same second look alike by lastModified on a
         * file system with 1 s resolution, the counter does not (Gemini 9.E.6).
         */
        private var saveGen = 0L
    }

    init {
        load()
        logger?.log("CACHE", "Cache: ${pois.size} POI, ${areas.size} aree coperte")
    }

    /** The other instance wrote the file: read it again, so the POIs come without a restart. Under [fileLock]. */
    private fun reloadIfChanged() {
        if (!file.exists()) {
            // Deleted by the other instance (location turned off): nothing from it stays in memory
            if (pois.isNotEmpty() || areas.isNotEmpty()) { pois.clear(); areas.clear(); listCache = null }
            return
        }
        if (file.lastModified() != loadedStamp || loadedGen != saveGen) {
            pois.clear()
            areas.clear()
            load()
            logger?.log("CACHE", "Cache ricaricata da disco: ${pois.size} POI, ${areas.size} aree")
            listCache = null
        }
    }

    fun allPois(): List<Poi> = synchronized(fileLock) {
        reloadIfChanged()
        listCache ?: pois.values.toList().also { listCache = it }
    }

    /** How many POIs the cache holds. */
    fun size(): Int = synchronized(fileLock) { reloadIfChanged(); pois.size }

    /** true se il bbox (s,w,n,e) è interamente dentro un'area coperta e fresca. */
    fun isCovered(bbox: DoubleArray): Boolean = synchronized(fileLock) {
        reloadIfChanged()
        val now = System.currentTimeMillis()
        areas.any { a ->
            now - a.ts < TTL_MS &&
                a.s <= bbox[0] && a.w <= bbox[1] && a.n >= bbox[2] && a.e >= bbox[3]
        }
    }

    /**
     * Scarica i POI per il bbox se non già coperto. Da chiamare fuori dal main
     * thread. Restituisce true se la copertura è disponibile (da cache o rete).
     * Un solo fetch alla volta: chiamate concorrenti sulla stessa area a cache
     * fredda (extension + activity all'avvio) non duplicano il download.
     */
    fun ensureCovered(bbox: DoubleArray): Boolean {
        if (isCovered(bbox)) return true
        synchronized(fileLock) {
            if (fetchInFlight) return isCovered(bbox)
            fetchInFlight = true
        }
        try {
            return fetch(bbox)
        } finally {
            fetchInFlight = false
        }
    }

    /**
     * Downloads the bbox again even when it is covered: the manual button, so a
     * wrong or empty fill (a server with partial coverage, 20/10/2026) can be
     * replaced without waiting 30 days. Same single-fetch lock as [ensureCovered].
     */
    fun refresh(bbox: DoubleArray): Boolean {
        synchronized(fileLock) {
            if (fetchInFlight) return isCovered(bbox)
            fetchInFlight = true
        }
        try {
            return fetch(bbox)
        } finally {
            fetchInFlight = false
        }
    }

    /** Why the last fetch failed, one reason per server; null after a success. Shown by the app screen. */
    @Volatile var lastFailure: OverpassFailure? = null
        private set

    /** How many POIs the last successful fetch returned for its bbox (not the cache total). */
    @Volatile var lastFetched: Int = 0
        private set

    private fun fetch(bbox: DoubleArray): Boolean {
        if (!allowed()) return false   // no consent: no area leaves the Karoo
        return try {
            val fetched = OverpassClient.fetchDrinkingWater(bbox, transports()) { logger?.log("FETCH", it) }
            if (!merge(bbox, fetched)) return false
            lastFailure = null
            lastFetched = fetched.size
            logger?.log("FETCH", "Overpass: ${fetched.size} POI per bbox " +
                "%.3f,%.3f,%.3f,%.3f".format(bbox[0], bbox[1], bbox[2], bbox[3]))
            true
        } catch (e: OverpassFailure) {
            lastFailure = e
            logger?.log("FETCH", "Overpass fallita (${e.message}) — si usa la cache (${pois.size} POI)")
            false
        } catch (e: Exception) {
            lastFailure = OverpassFailure(mapOf("?" to (e.message ?: e.javaClass.simpleName)))
            logger?.log("FETCH", "Overpass fallita (${e.message}) — si usa la cache (${pois.size} POI)")
            false
        }
    }

    /** false when the consent was withdrawn during the download: the answer is dropped. */
    private fun merge(bbox: DoubleArray, fetched: List<Poi>): Boolean = synchronized(fileLock) {
        if (!allowed()) return@synchronized false
        reloadIfChanged()   // the other instance's areas, saved meanwhile, stay
        fetched.forEach { pois[it.id] = it }
        areas.add(Area(bbox[0], bbox[1], bbox[2], bbox[3], System.currentTimeMillis()))
        // Le aree più vecchie escono per prime; i POI restano (dedup per id)
        while (areas.size > MAX_AREAS) areas.removeAt(0)
        save()
        listCache = null
        true
    }

    /** Deletes the cache file and empties memory: the location was turned off. */
    fun clear() = synchronized(fileLock) {
        file.delete()
        File(file.parent, file.name + ".tmp").delete()
        pois.clear()
        areas.clear()
        listCache = null
        logger?.log("CACHE", "Cache cancellata (posizione disattivata)")
    }

    private fun load() {
        runCatching {
            if (!file.exists()) return
            val root = JSONObject(file.readText())
            val ja = root.optJSONArray("areas") ?: JSONArray()
            for (i in 0 until ja.length()) {
                val a = ja.getJSONObject(i)
                areas.add(Area(a.getDouble("s"), a.getDouble("w"),
                    a.getDouble("n"), a.getDouble("e"), a.getLong("ts")))
            }
            val jp = root.optJSONArray("pois") ?: JSONArray()
            for (i in 0 until jp.length()) {
                val p = jp.getJSONObject(i)
                val poi = Poi(p.getString("id"), p.getDouble("lat"), p.getDouble("lng"),
                    p.optString("name").takeIf { it.isNotBlank() })
                pois[poi.id] = poi
            }
            loadedStamp = file.lastModified()
            loadedGen = saveGen
        }.onFailure { logger?.logError("CACHE", "Cache illeggibile — si riparte vuoti", it) }
    }

    private fun save() {   // under fileLock (merge)
        // Areas are evicted FIFO but POIs never were, so the file grew without
        // bound. A POI outside every retained area can no longer be served
        // (isCovered would trigger a refetch there anyway), so drop it here.
        val orphans = pois.values.filter { p ->
            areas.none { a -> p.lat in a.s..a.n && p.lng in a.w..a.e }
        }
        if (orphans.isNotEmpty()) {
            orphans.forEach { pois.remove(it.id) }
            logger?.log("CACHE", "Rimossi ${orphans.size} POI fuori da ogni area conservata (restano ${pois.size})")
        }
        runCatching {
            val root = JSONObject()
            root.put("areas", JSONArray().apply {
                areas.forEach { a ->
                    put(JSONObject().put("s", a.s).put("w", a.w)
                        .put("n", a.n).put("e", a.e).put("ts", a.ts))
                }
            })
            root.put("pois", JSONArray().apply {
                pois.values.forEach { p ->
                    put(JSONObject().put("id", p.id).put("lat", p.lat)
                        .put("lng", p.lng).put("name", p.name ?: ""))
                }
            })
            // Atomic: the other instance (app or extension) may read while we write, and a
            // half-written file would load as "cache illeggibile" there.
            val tmp = File(file.parent, file.name + ".tmp")
            tmp.writeText(root.toString())
            if (!tmp.renameTo(file)) { file.writeText(root.toString()); tmp.delete() }
            loadedStamp = file.lastModified()
            loadedGen = ++saveGen
        }.onFailure { logger?.logError("CACHE", "Salvataggio cache fallito", it) }
    }
}
