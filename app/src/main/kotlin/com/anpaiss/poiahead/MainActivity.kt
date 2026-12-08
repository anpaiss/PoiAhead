package com.anpaiss.poiahead

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import io.hammerhead.karooext.KarooSystemService

/** Impostazioni: superfici attive, deviazione massima, permesso overlay. */
class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private val logger by lazy { PoiAheadLogger(applicationContext) }
    // The manual download and the Home-area check run from here: with the direct
    // transport alone they failed on a Karoo linked to the phone over Bluetooth
    // (issue #1, 17/10/2026: "Download failed" with a working connection). The SDK
    // channel is tried first, like in the extension.
    // Connected in onCreate (Gemini 5.A.4): lazily it connected on the first download, or in onDestroy
    private lateinit var karoo: KarooSystemService
    private val repo   by lazy { PoiRepository(applicationContext, logger, Transports.ordered(applicationContext, karoo)) }
    private val testPopup by lazy { PopupController(applicationContext, logger, {}, { _, _ -> }) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        // The distance options in the rider's unit (the extension reads it from the Karoo's profile)
        listOf(R.id.rb_detour_50 to 50, R.id.rb_detour_100 to 100, R.id.rb_detour_200 to 200,
            R.id.rb_radius_200m to 200, R.id.rb_radius_400m to 400, R.id.rb_radius_800m to 800,
            R.id.rb_quiet_2 to 2_000, R.id.rb_quiet_5 to 5_000, R.id.rb_quiet_10 to 10_000,
            R.id.rb_quiet_20 to 20_000, R.id.rb_quiet_30 to 30_000, R.id.rb_quiet_40 to 40_000,
            R.id.rb_radius_10 to 10_000, R.id.rb_radius_25 to 25_000, R.id.rb_radius_50 to 50_000,
        ).forEach { (id, m) -> findViewById<android.widget.RadioButton>(id).text = PopupDistance.option(m.toDouble()) }
        karoo = KarooSystemService(applicationContext).also { it.connect { } }

        // Location first: nothing uses the position until the rider turns this on
        val swLocation = findViewById<SwitchCompat>(R.id.sw_location)
        swLocation.isChecked = prefs.locationConsent
        showLocationState(revoked = false)
        lateinit var onLocationChanged: android.widget.CompoundButton.OnCheckedChangeListener
        onLocationChanged = android.widget.CompoundButton.OnCheckedChangeListener { _, on ->
            if (on) {
                prefs.locationConsent = true
                showLocationState(revoked = false)
                checkHomeArea()
                return@OnCheckedChangeListener
            }
            // Turning it off deletes data: the rider confirms first, or the switch goes back on untouched
            fun keepOn() {
                swLocation.setOnCheckedChangeListener(null)
                swLocation.isChecked = true
                swLocation.setOnCheckedChangeListener(onLocationChanged)
            }
            AlertDialog.Builder(this)
                .setTitle(R.string.location_off_confirm_title)
                .setMessage(R.string.location_off_confirm_message)
                .setPositiveButton(R.string.location_off_confirm_yes) { _, _ ->
                    prefs.locationConsent = false
                    // Revoked: everything saved from the position goes now, not at the next ride
                    Thread {
                        forgetLocationData(applicationContext, prefs, repo)
                        runOnUiThread {
                            if (isDestroyed) return@runOnUiThread
                            showLocationState(revoked = true)
                            checkHomeArea()
                            refreshStatus()
                        }
                    }.start()
                }
                .setNegativeButton(R.string.location_off_confirm_no) { _, _ -> keepOn() }
                .setOnCancelListener { keepOn() }
                .show()
        }
        swLocation.setOnCheckedChangeListener(onLocationChanged)

        val cbPopup = findViewById<CheckBox>(R.id.cb_popup)
        val cbBeep  = findViewById<CheckBox>(R.id.cb_beep)
        val cbMap   = findViewById<CheckBox>(R.id.cb_map)
        val cbPage  = findViewById<CheckBox>(R.id.cb_page)

        cbPopup.isChecked = prefs.popupEnabled
        cbBeep.isChecked  = prefs.beepEnabled
        cbMap.isChecked   = prefs.mapIconsEnabled
        cbPage.isChecked  = prefs.pageEnabled
        cbBeep.isEnabled  = prefs.popupEnabled

        cbPopup.setOnCheckedChangeListener { _, v ->
            prefs.popupEnabled = v
            cbBeep.isEnabled = v
            refreshOverlayUi()
        }
        cbBeep.setOnCheckedChangeListener { _, v -> prefs.beepEnabled = v }
        cbMap.setOnCheckedChangeListener { _, v -> prefs.mapIconsEnabled = v }
        cbPage.setOnCheckedChangeListener { _, v -> prefs.pageEnabled = v }

        val rg = findViewById<RadioGroup>(R.id.rg_detour)
        when (prefs.maxDetourM) {
            50   -> rg.check(R.id.rb_detour_50)
            200  -> rg.check(R.id.rb_detour_200)
            else -> rg.check(R.id.rb_detour_100)
        }
        rg.setOnCheckedChangeListener { _, id ->
            prefs.maxDetourM = when (id) {
                R.id.rb_detour_50  -> 50
                R.id.rb_detour_200 -> 200
                else               -> 100
            }
        }

        findViewById<Button>(R.id.btn_grant_overlay).setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
        }

        val rgAlertRadius = findViewById<RadioGroup>(R.id.rg_alert_radius)
        when (prefs.alertRadiusM) {
            200  -> rgAlertRadius.check(R.id.rb_radius_200m)
            800  -> rgAlertRadius.check(R.id.rb_radius_800m)
            else -> rgAlertRadius.check(R.id.rb_radius_400m)
        }
        rgAlertRadius.setOnCheckedChangeListener { _, id ->
            prefs.alertRadiusM = when (id) {
                R.id.rb_radius_200m -> 200
                R.id.rb_radius_800m -> 800
                else                -> 400
            }
        }

        // Two rows of radio buttons for one choice (seven options do not fit one row):
        // checking in one row clears the other.
        val rgQuiet  = findViewById<RadioGroup>(R.id.rg_quiet_start)
        val rgQuiet2 = findViewById<RadioGroup>(R.id.rg_quiet_start_2)
        val quietIds = mapOf(
            0 to R.id.rb_quiet_off, 2 to R.id.rb_quiet_2, 5 to R.id.rb_quiet_5, 10 to R.id.rb_quiet_10,
            20 to R.id.rb_quiet_20, 30 to R.id.rb_quiet_30, 40 to R.id.rb_quiet_40,
        )
        val quietKm = prefs.quietStartKm.takeIf { it in quietIds } ?: 5
        (if (quietKm >= 20) rgQuiet2 else rgQuiet).check(quietIds.getValue(quietKm))
        var quietSyncing = false
        fun bindQuiet(row: RadioGroup, other: RadioGroup) = row.setOnCheckedChangeListener { _, id ->
            if (id == -1 || quietSyncing) return@setOnCheckedChangeListener
            quietSyncing = true
            other.clearCheck()
            quietSyncing = false
            prefs.quietStartKm = quietIds.entries.first { it.value == id }.key
        }
        bindQuiet(rgQuiet, rgQuiet2)
        bindQuiet(rgQuiet2, rgQuiet)

        val rgRadius = findViewById<RadioGroup>(R.id.rg_preload_radius)
        when (prefs.preloadRadiusKm) {
            10   -> rgRadius.check(R.id.rb_radius_10)
            50   -> rgRadius.check(R.id.rb_radius_50)
            else -> rgRadius.check(R.id.rb_radius_25)
        }
        rgRadius.setOnCheckedChangeListener { _, id ->
            prefs.preloadRadiusKm = when (id) {
                R.id.rb_radius_10 -> 10
                R.id.rb_radius_50 -> 50
                else              -> 25
            }
            checkHomeArea()  // raggio più ampio → può servire un nuovo download
        }
        // Sample popup after 3 s: time to go back to the ride screen and see it
        // where it will really appear. Also the quickest check of the overlay permission.
        findViewById<Button>(R.id.btn_test_popup).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) { refreshOverlayUi(); return@setOnClickListener }
            Handler(Looper.getMainLooper()).postDelayed({ testPopup.show(SAMPLE_POI, 250.0) }, 3_000L)
        }
        findViewById<Button>(R.id.btn_field_preview).setOnClickListener {
            startActivity(android.content.Intent(this, FieldPreviewActivity::class.java))
        }
        findViewById<Button>(R.id.btn_preload_route).setOnClickListener {
            val bbox = prefs.currentRouteBbox
            if (!prefs.locationConsent) {
                showPreloadResult(getString(R.string.location_needed))
            } else if (bbox == null) {
                showPreloadResult(getString(R.string.preload_no_route))
            } else {
                runPreload("route attiva") { bbox }
            }
        }
    }

    private fun showLocationState(revoked: Boolean) {
        findViewById<TextView>(R.id.tv_location_state).text = when {
            prefs.locationConsent -> getString(R.string.location_on,
                java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
                    .format(java.util.Date(prefs.locationConsentAt)))
            revoked -> getString(R.string.location_revoked)
            else -> getString(R.string.location_off)
        }
    }

    private fun showPreloadResult(text: String) {
        findViewById<TextView>(R.id.tv_preload_result).apply {
            visibility = View.VISIBLE
            this.text = text
        }
    }

    /**
     * The manual download always fetches again, covered or not: the rider pressed
     * the button because the area looks wrong or empty (an Austrian route cached
     * with no fountain from a Switzerland-only server, 20/10/2026).
     */
    private fun runPreload(what: String, bboxProvider: () -> DoubleArray?) {
        val btnRoute = findViewById<Button>(R.id.btn_preload_route)
        btnRoute.isEnabled = false
        showPreloadResult(getString(R.string.preload_running))

        Thread {
            val bbox  = bboxProvider()
            val ok    = bbox != null && repo.refresh(bbox)
            val count = repo.allPois().size
            logger.log("FETCH", "Preload manuale ($what) ok=$ok — ${repo.lastFetched} POI per la rotta, $count in cache")
            val reason = failureReason(repo.lastFailure)
            runOnUiThread {
                btnRoute.isEnabled = true
                showPreloadResult(
                    if (ok) getString(R.string.preload_done, repo.lastFetched, count)
                    else getString(R.string.preload_failed, reason)
                )
                refreshNetwork()
                refreshStatus()
            }
        }.start()
    }

    /**
     * The last failure in words. With no link at all the first thing to say is
     * whether the Wi-Fi is simply off, which is what the ride screen does
     * (Andrea, 20/10/2026: "if the Wi-Fi is off, tell them to switch it on");
     * otherwise one line per Overpass server.
     */
    private fun failureReason(f: OverpassFailure?): String = when {
        f == null -> getString(R.string.preload_reason_unknown)
        f.offline -> when (netState()) {
            Net.WIFI_OFF -> getString(R.string.preload_reason_wifi_off, f.lines())
            Net.WIFI_NOT_CONNECTED -> getString(R.string.preload_reason_wifi_unconnected, f.lines())
            Net.CONNECTED -> getString(R.string.preload_reason_offline, f.lines())
        }
        else -> getString(R.string.preload_reason_server, f.lines())
    }

    private enum class Net { WIFI_OFF, WIFI_NOT_CONNECTED, CONNECTED }

    /** The Karoo's own network as Android sees it; the phone link through the companion app is invisible here. */
    private fun netState(): Net {
        val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        if (!wifi.isWifiEnabled) return Net.WIFI_OFF
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        return if (caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) Net.CONNECTED
               else Net.WIFI_NOT_CONNECTED
    }

    /** The line above the download button: Wi-Fi off in amber with what to do, or connected in grey. */
    private fun refreshNetwork() {
        val tv = findViewById<TextView>(R.id.tv_network)
        val (text, color) = when (netState()) {
            Net.WIFI_OFF -> R.string.network_wifi_off to 0xFFFFB300.toInt()
            Net.WIFI_NOT_CONNECTED -> R.string.network_wifi_unconnected to 0xFFFFB300.toInt()
            Net.CONNECTED -> R.string.network_wifi_connected to 0xFFBDBDBD.toInt()
        }
        tv.text = getString(text)
        tv.setTextColor(color)
    }

    /**
     * Stato area Home + eventuale download automatico: se manca la copertura
     * la scarica subito (aprire l'app sul WiFi = occasione perfetta).
     */
    private fun checkHomeArea() {
        val tvHome = findViewById<TextView>(R.id.tv_home_area)
        if (!prefs.locationConsent) {
            tvHome.text = getString(R.string.home_area_location_off)
            return
        }
        val home = prefs.homeLocation
        if (home == null) {
            tvHome.text = getString(R.string.home_area_none)
            return
        }
        val radiusKm = prefs.preloadRadiusKm
        Thread {
            val bbox = GeoUtils.bboxOf(listOf(home), radiusKm * 1000.0)
            var covered = bbox != null && repo.isCovered(bbox)
            if (!covered && bbox != null) {
                runOnUiThread { tvHome.text = getString(R.string.preload_running) }
                covered = repo.ensureCovered(bbox)
            }
            val done = covered
            runOnUiThread {
                tvHome.text = if (done) getString(R.string.home_area_ok, PopupDistance.option(radiusKm * 1000.0))
                              else getString(R.string.home_area_pending, PopupDistance.option(radiusKm * 1000.0))
                refreshStatus()
            }
        }.start()
    }

    override fun onDestroy() {
        karoo.disconnect()
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        refreshOverlayUi()
        refreshNetwork()
        refreshStatus()
        checkHomeArea()
    }

    private companion object {
        val SAMPLE_POI = Poi(id = "sample", lat = 0.0, lng = 0.0, name = "Fontana di piazza")
    }

    private fun refreshOverlayUi() {
        val needed = prefs.popupEnabled && !Settings.canDrawOverlays(this)
        val vis = if (needed) View.VISIBLE else View.GONE
        findViewById<TextView>(R.id.tv_overlay_warning).visibility = vis
        findViewById<Button>(R.id.btn_grant_overlay).visibility = vis
    }

    private fun refreshStatus() {
        // the cache can be megabytes: counted off the main thread (Gemini 5.A.3)
        Thread {
            val cached = runCatching { repo.size() }.getOrDefault(0)
            runOnUiThread { if (!isDestroyed) showStatus(cached) }
        }.start()
    }

    private fun showStatus(cached: Int) {
        val overlay = if (Settings.canDrawOverlays(this)) "granted" else "missing"
        val position = when {
            prefs.lastKnownLocation != null -> "known"
            prefs.homeLocation != null      -> "from Home POI"
            else                            -> "not yet (needs a GPS fix)"
        }
        val route    = if (prefs.currentRouteBbox != null) "loaded" else "none"
        findViewById<TextView>(R.id.tv_status).text =
            "Overlay permission: $overlay\nCached water POIs: $cached\n" +
            "Last position: $position\nActive route: $route"
    }
}
