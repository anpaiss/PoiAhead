package com.anpaiss.poiahead

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.anpaiss.karooswitches.popupturn.PopupTurn

/**
 * Popup overlay "Water in XXX m" con NAVIGATE / DISMISS.
 *
 * Tecnica overlay già provata sul k24 (AxsRatio + bottone AutoLoop beta2).
 * Posizionato in fascia alta: la fascia bassa è coperta dal banner "next cue".
 * Un solo popup alla volta; auto-dismiss dopo AUTO_DISMISS_MS.
 *
 * La riga della distanza è viva: [onPosition] la ricalcola a ogni fix GPS finché
 * il popup è a schermo, e dice quando la fontana è ormai alle spalle
 * (vedi [PopupDistance]).
 *
 * Un popup alla volta fra le estensioni ([PopupTurn]): se un altro è a schermo
 * aspetta, ricalcolando la distanza a ogni controllo; se la fontana resta alle
 * spalle intanto, non esce più. Bip (onShown di [show]) e timeout quando si vede.
 */
class PopupController(
    private val context: Context,
    private val logger: PoiAheadLogger,
    private val onNavigate: (Poi) -> Unit,
    /** secondo parametro: true se auto-dismiss per timeout, false se tap utente */
    private val onDismiss: (Poi, Boolean) -> Unit,
) {

    private val handler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null
    private var currentView: View? = null
    // Letto anche dal thread dei fix GPS (onPosition): scritto solo sul main
    @Volatile private var currentPoi: Poi? = null
    private var currentSubtitle: TextView? = null
    private var minSeenM = Double.MAX_VALUE
    private var lastLabel = ""
    private var awayLogged = false
    private val turn = PopupTurn(context, "poiahead.poi") { logger.log("POPUP", it) }
    // Ultimo fix GPS, per ricalcolare la distanza di un popup in attesa del turno: lat e lng insieme (Gemini 5.A.5)
    @Volatile private var lastPos: Pair<Double, Double>? = null
    private var autoDismissTask: Runnable? = null

    companion object {
        private const val AUTO_DISMISS_MS = 25_000L
        private const val COLOR_APPROACHING = "#90CAF9"   // azzurro chiaro su #1A1A1A = 10:1
        private const val COLOR_AWAY        = "#FFB74D"   // ambra = 10:1: "l'hai passata", senza allarmare
        // The Karoo's radar bar on the left edge (cars behind) stays visible (Andrea, 8/12/2026)
        private const val RADAR_STRIP = 0.12f
    }

    fun canShow(): Boolean = Settings.canDrawOverlays(context)

    /**
     * Mostra il popup per [poi], poi [onShown]; [onDropped] se la fontana resta alle spalle mentre aspetta il turno
     * (il popup non si vedrà). Chiamabile da qualsiasi thread.
     */
    fun show(poi: Poi, distanceM: Double, onShown: () -> Unit = {}, onDropped: () -> Unit = {}) {
        var nowM = distanceM
        var minM = distanceM
        turn.request(PopupTurn.PRIORITY_POI, AUTO_DISMISS_MS, stillWanted = {
            lastPos?.let { (lat, lng) -> nowM = GeoUtils.haversineM(lat, lng, poi.lat, poi.lng) }
            if (nowM < minM) minM = nowM
            (!PopupDistance.movingAway(nowM, minM)).also { if (!it) onDropped() }
        }) { showOnMain(poi, nowM, onShown) }
    }

    fun hide() {
        handler.post { removeCurrent() }
    }

    /**
     * Nuovo fix GPS: aggiorna la distanza del popup a schermo. Senza popup costa
     * una lettura volatile. Chiamabile da qualsiasi thread.
     */
    fun onPosition(lat: Double, lng: Double) {
        lastPos = lat to lng
        val poi = currentPoi ?: return
        val d = GeoUtils.haversineM(lat, lng, poi.lat, poi.lng)
        handler.post { updateDistanceOnMain(poi, d) }
    }

    private fun updateDistanceOnMain(poi: Poi, distanceM: Double) {
        val tv = currentSubtitle ?: return
        if (currentPoi?.id != poi.id) return
        if (distanceM < minSeenM) minSeenM = distanceM
        val label = PopupDistance.label(distanceM, minSeenM)
        if (label == lastLabel) return      // stessi metri arrotondati: niente ridisegno
        lastLabel = label
        tv.text = label
        val away = PopupDistance.movingAway(distanceM, minSeenM)
        tv.setTextColor(Color.parseColor(if (away) COLOR_AWAY else COLOR_APPROACHING))
        if (away && !awayLogged) {
            awayLogged = true
            logger.log("POPUP", "POI ${poi.id} superato: minimo ${minSeenM.toInt()}m, ora ${distanceM.toInt()}m")
        }
    }

    private fun showOnMain(poi: Poi, distanceM: Double, onShown: () -> Unit) {
        if (!canShow()) { turn.done(); return }
        removeView()

        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val dist = PopupDistance.format(distanceM)
        // Ombra sul testo chiaro per la leggibilità in pieno sole (lezione AxsRatio:
        // il popup sta sopra la mappa, come i tile)
        val title = TextView(context).apply {
            text = poi.name ?: "Water fountain"
            setTextColor(Color.WHITE)
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER
            maxLines = 1
            setShadowLayer(dp(2f), 0f, dp(1f), 0xB3000000.toInt())
        }
        val subtitle = TextView(context).apply {
            text = PopupDistance.label(distanceM, distanceM)
            setTextColor(Color.parseColor(COLOR_APPROACHING))
            textSize = 18f
            gravity = Gravity.CENTER
            setShadowLayer(dp(2f), 0f, dp(1f), 0xB3000000.toInt())
        }

        val btnNavigate = Button(context).apply {
            text = context.getString(R.string.popup_navigate)
            setTextColor(Color.WHITE)
            textSize = 16f
            setShadowLayer(dp(2f), 0f, dp(1f), 0xB3000000.toInt())
            background = GradientDrawable().apply {
                cornerRadius = dp(6f)
                // #1565C0: bianco su questo blu = 5.8:1 (il #1976D2 era 4.6:1, borderline)
                setColor(Color.parseColor("#1565C0"))
            }
            setOnClickListener {
                val p = currentPoi ?: return@setOnClickListener
                removeCurrent()
                onNavigate(p)
            }
        }
        val btnDismiss = Button(context).apply {
            text = context.getString(R.string.popup_dismiss)
            setTextColor(Color.WHITE)
            textSize = 16f
            background = GradientDrawable().apply {
                cornerRadius = dp(6f)
                // Rosso: leggibile come "chiudi" a colpo d'occhio; bianco su #C62828 = 5.6:1
                setColor(Color.parseColor("#C62828"))
            }
            setOnClickListener {
                val p = currentPoi ?: return@setOnClickListener
                removeCurrent()
                onDismiss(p, false)
            }
        }

        val buttons = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            lp.setMargins(dp(4f).toInt(), dp(8f).toInt(), dp(4f).toInt(), 0)
            addView(btnNavigate, lp)
            addView(btnDismiss, LinearLayout.LayoutParams(lp))
        }

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val pad = dp(12f).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                cornerRadius = dp(10f)
                setColor(Color.parseColor("#EE1A1A1A"))
                setStroke(dp(2f).toInt(), Color.parseColor("#2196F3"))
            }
            addView(title)
            addView(subtitle)
            addView(buttons)
        }

        // Right of the radar strip, with the 4 % margin kept on the right
        val width = context.resources.displayMetrics.widthPixels
        val params = WindowManager.LayoutParams(
            width - (width * (RADAR_STRIP + 0.04f)).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // NOT_FOCUSABLE: i tocchi fuori dal popup passano al ride-app;
            // i bottoni dentro restano cliccabili
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = 0
            y = dp(40f).toInt()
            horizontalMargin = 0.04f
        }

        runCatching { wm.addView(root, params) }
            .onSuccess {
                currentView     = root
                currentSubtitle = subtitle
                minSeenM        = distanceM
                lastLabel       = subtitle.text.toString()
                awayLogged      = false
                currentPoi      = poi
                logger.log("POPUP", "Mostrato: POI ${poi.id} a ${dist}")
                // its own timer: a popup that replaced another one (TEST POPUP twice) must not go with the first's
                val task = Runnable { autoDismiss(poi) }
                autoDismissTask = task
                handler.postDelayed(task, AUTO_DISMISS_MS)
                onShown()
            }
            .onFailure { e ->
                logger.logError("POPUP", "addView fallita per POI ${poi.id}", e)
                turn.done()
            }
    }

    private fun autoDismiss(poi: Poi) {
        if (currentPoi?.id == poi.id) {
            removeCurrent()
            onDismiss(poi, true)
        }
    }

    private fun removeCurrent() {
        removeView()
        turn.done()
    }

    private fun removeView() {
        autoDismissTask?.let { handler.removeCallbacks(it) }
        autoDismissTask = null
        currentView?.let { v -> runCatching { windowManager?.removeView(v) } }
        currentView = null
        currentPoi  = null
        currentSubtitle = null
    }

    private fun dp(v: Float): Float = v * context.resources.displayMetrics.density
}
