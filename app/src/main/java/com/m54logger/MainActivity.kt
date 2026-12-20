package com.m54logger

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import androidx.core.content.FileProvider
import java.io.File

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var hud: LinearLayout
    private lateinit var e85Bar: TextView
    private lateinit var est: TextView
    private lateinit var btnConnect: Button
    private lateinit var btnLog: Button
    private lateinit var btnMode: Button
    private lateinit var btnChoix: Button
    private lateinit var btnStyle: Button
    private lateinit var btnRAZ: Button
    private lateinit var btnDiag: Button
    private lateinit var btnShare: Button
    private lateinit var warn: TextView

    private val cards = LinkedHashMap<String, Pair<TextView, TextView>>()
    private val gauges = LinkedHashMap<String, Gauge>()
    @Volatile private var running = false
    @Volatile private var logging = false
    @Volatile private var lastFile: File? = null
    @Volatile private var dtcCount = -1
    @Volatile private var litresCumules = 0.0
    @Volatile private var e85Mode = false
    private var worker: Thread? = null
    private lateinit var prefs: Prefs

    /** Valeurs actuellement suivies : choix utilisateur, sinon mode par defaut. */
    private fun pids(): List<Pid> {
        val sel = prefs.selected() ?: return when (prefs.mode()) {
            1 -> Pids.E85
            2 -> Pids.EXTENDED
            else -> Pids.BASIC
        }
        val out = ArrayList<Pid>()
        for (k in sel) Pids.byKey(k)?.takeIf { it.key != "lit" }?.let { out.add(it) }
        return if (out.isEmpty()) Pids.BASIC else out
    }

    private fun modeLabel(): String =
        if (prefs.selected() != null) "Perso" else listOf("Basique", "E85", "Étendu")[prefs.mode()]

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        prefs = Prefs(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        requestPermissions(arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.ACCESS_FINE_LOCATION), 1)
        setContentView(buildUi())
        rebuildCards()
    }

    override fun onResume() { super.onResume(); if (::hud.isInitialized) rebuildCards() }

    // ---------- UI ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun card(p: Pid): View {
        val style = prefs.style()
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener { toggle(p) }
        }

        if (style == 1 || (style == 2 && p.key in listOf("rpm", "spd", "load", "lhk"))) {
            // compteur a graduation
            val g = Gauge(this)
            val (mn, mx, zones) = ranges(p)
            g.label = p.label
            g.unit = p.unit
            g.min = mn
            g.max = mx
            g.zones = zones
            box.addView(g, LinearLayout.LayoutParams(-1, -1))
            gauges[p.key] = g
            return box
        }

        box.background = GradientDrawable().apply {
            cornerRadius = dp(10).toFloat()
            setColor(0xFF13161A.toInt())
            setStroke(dp(1), 0xFF2A3038.toInt())
        }
        val titre = TextView(this).apply {
            text = p.label; setTextColor(0xFF8A939E.toInt()); textSize = 11f
            gravity = Gravity.CENTER; letterSpacing = 0.06f
        }
        val v = TextView(this).apply {
            text = "--"; setTextColor(Color.WHITE); textSize = 26f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            gravity = Gravity.CENTER
        }
        val u = TextView(this).apply {
            text = p.unit; setTextColor(0xFF5C6672.toInt()); textSize = 10f; gravity = Gravity.CENTER
        }
        box.addView(titre); box.addView(v); box.addView(u)
        cards[p.key] = v to titre
        return box
    }

    /** Plage et zones colorees par parametre. */
    private fun ranges(p: Pid): Triple<Double, Double, List<Triple<Double, Double, Int>>> =
        when (p.key) {
            "rpm"  -> Triple(0.0, 7000.0, listOf(
                Triple(0.0, 4500.0, 0xFF4CAF50.toInt()),
                Triple(4500.0, 6000.0, 0xFFFFB300.toInt()),
                Triple(6000.0, 7000.0, 0xFFFF5252.toInt())))
            "lhk"  -> Triple(0.0, 30.0, listOf(
                Triple(0.0, 12.0, 0xFF4CAF50.toInt()),
                Triple(12.0, 20.0, 0xFFFFB300.toInt()),
                Triple(20.0, 30.0, 0xFFFF5252.toInt())))
            "lit"  -> Triple(0.0, 60.0, listOf(Triple(0.0, 60.0, 0xFFFF6D00.toInt())))
            "fp"   -> Triple(0.0, 600.0, listOf(
                Triple(0.0, 250.0, 0xFFFF5252.toInt()),
                Triple(250.0, 450.0, 0xFF4CAF50.toInt()),
                Triple(450.0, 600.0, 0xFFFFB300.toInt())))
            "spd"  -> Triple(0.0, 240.0, listOf(
                Triple(0.0, 130.0, 0xFF4CAF50.toInt()),
                Triple(130.0, 180.0, 0xFFFFB300.toInt()),
                Triple(180.0, 240.0, 0xFFFF5252.toInt())))
            "load" -> Triple(0.0, 100.0, listOf(Triple(0.0, 100.0, 0xFFFF6D00.toInt())))
            "ect"  -> Triple(0.0, 120.0, listOf(
                Triple(0.0, 70.0, 0xFF29B6F6.toInt()),
                Triple(70.0, 105.0, 0xFF4CAF50.toInt()),
                Triple(105.0, 120.0, 0xFFFF5252.toInt())))
            "iat"  -> Triple(-20.0, 80.0, listOf(Triple(-20.0, 80.0, 0xFF29B6F6.toInt())))
            "maf"  -> Triple(0.0, 120.0, listOf(Triple(0.0, 120.0, 0xFFFF6D00.toInt())))
            "tps"  -> Triple(0.0, 100.0, listOf(Triple(0.0, 100.0, 0xFFFF6D00.toInt())))
            "thr"  -> Triple(0.0, 100.0, listOf(Triple(0.0, 100.0, 0xFFFF6D00.toInt())))
            "adv"  -> Triple(-10.0, 50.0, listOf(Triple(-10.0, 50.0, 0xFFFF6D00.toInt())))
            "map"  -> Triple(0.0, 250.0, listOf(Triple(0.0, 250.0, 0xFFFF6D00.toInt())))
            "lamb" -> Triple(0.7, 1.3, listOf(
                Triple(0.7, 0.98, 0xFF29B6F6.toInt()),
                Triple(0.98, 1.02, 0xFF4CAF50.toInt()),
                Triple(1.02, 1.3, 0xFFFFB300.toInt())))
            "stft", "ltft" -> Triple(-40.0, 40.0, listOf(
                Triple(-40.0, -10.0, 0xFF29B6F6.toInt()),
                Triple(-10.0, 12.0, 0xFF4CAF50.toInt()),
                Triple(12.0, 25.0, 0xFFFFB300.toInt()),
                Triple(25.0, 40.0, 0xFFFF5252.toInt())))
            else -> Triple(0.0, 100.0, listOf(Triple(0.0, 100.0, 0xFFFF6D00.toInt())))
        }

    private fun toggle(p: Pid) {
        val sel = (prefs.selected() ?: pids().map { it.key }).toMutableList()
        if (p.key in sel) sel.remove(p.key) else sel.add(p.key)
        if (sel.isEmpty()) {
            Toast.makeText(this, "Il faut garder au moins une valeur", Toast.LENGTH_SHORT).show()
        } else { prefs.save(sel); rebuildCards() }
    }

    private fun clay(t: String, bg: Int, fg: Int, size: Float = 14f): Button =
        Button(this).apply {
            text = t; setTextColor(fg); textSize = size; isAllCaps = false
            background = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setColor(bg) }
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }

    private fun buildUi(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0A0C0F.toInt())
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        status = TextView(this).apply {
            text = "Déconnecté"; setTextColor(0xFF8A939E.toInt()); textSize = 13f
            typeface = Typeface.MONOSPACE
        }
        top.addView(status, LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(TextView(this).apply {
            text = "M54"; setTextColor(0xFFFF6D00.toInt()); textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); letterSpacing = 0.1f
        })
        root.addView(top)

        warn = TextView(this).apply {
            text = ""; setTextColor(0xFFFF5252.toInt()); textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            visibility = View.GONE; setPadding(0, dp(4), 0, dp(4))
        }
        root.addView(warn)

        hud = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(hud, LinearLayout.LayoutParams(-1, 0, 1f))

        e85Bar = TextView(this).apply {
            text = "Adaptations : --"; setTextColor(0xFF8A939E.toInt()); textSize = 13f
            typeface = Typeface.MONOSPACE
            setPadding(dp(8), dp(5), dp(8), dp(5))
            background = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setColor(0xFF13161A.toInt()) }
        }
        root.addView(e85Bar, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })

        est = TextView(this).apply {
            text = "ESTIMATION  -- Nm   -- ch   (modèle, non mesuré)"
            setTextColor(0xFFFFB300.toInt()); textSize = 14f
            typeface = Typeface.MONOSPACE; gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(4))
        }
        root.addView(est)

        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnConnect = clay("Connecter", 0xFFFF6D00.toInt(), Color.BLACK, 15f)
        btnLog   = clay("Log OFF", 0xFF1E2429.toInt(), 0xFFB8C1CC.toInt())
        btnMode  = clay("Mode : ${modeLabel()}", 0xFF1E2429.toInt(), 0xFFB8C1CC.toInt())
        btnChoix = clay("Valeurs", 0xFF1E2429.toInt(), 0xFFB8C1CC.toInt())
        btnStyle = clay(stStyle(), 0xFF1E2429.toInt(), 0xFFB8C1CC.toInt())
        btnDiag  = clay("Diagnostic", 0xFF1E2429.toInt(), 0xFFB8C1CC.toInt())
        btnShare = clay("Envoyer", 0xFF1E2429.toInt(), 0xFFB8C1CC.toInt())
        btnRAZ   = clay("RAZ L", 0xFF1E2429.toInt(), 0xFFB8C1CC.toInt())
        for (v in listOf(btnConnect, btnLog, btnStyle, btnChoix, btnDiag, btnShare, btnRAZ))
            bar.addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) })
        root.addView(bar)

        btnConnect.setOnClickListener { if (running) stop() else pickDevice() }
        btnLog.setOnClickListener {
            logging = !logging
            btnLog.text = if (logging) "Log ON" else "Log OFF"
            btnLog.bg(if (logging) 0xFFD32F2F.toInt() else 0xFF1E2429.toInt())
        }
        btnMode.setOnClickListener {
            val m = (prefs.mode() + 1) % 3
            prefs.saveMode(m)
            // Revenir a un mode = on efface le choix perso
            prefs.save(emptyList())
            prefs.editClear()
            btnMode.text = "Mode : ${modeLabel()}"
            rebuildCards()
        }
        btnChoix.setOnClickListener { startActivity(Intent(this, PickerActivity::class.java)) }
        btnStyle.setOnClickListener {
            val s = (prefs.style() + 1) % 3
            prefs.saveStyle(s)
            btnStyle.text = stStyle()
            rebuildCards()
        }
        btnDiag.setOnClickListener {
            if (!running) Toast.makeText(this, "Connecte-toi d'abord", Toast.LENGTH_SHORT).show()
            else startActivity(Intent(this, DiagActivity::class.java))
        }
        btnShare.setOnClickListener { shareLast() }
        btnRAZ.setOnClickListener {
            litresCumules = 0.0
            Toast.makeText(this, "Compteur de litres remis à zéro", Toast.LENGTH_SHORT).show()
        }
        return root
    }

    private fun stStyle(): String = when (prefs.style()) {
        1 -> "Compteurs"
        2 -> "Mixte"
        else -> "Chiffres"
    }

    private fun Button.bg(c: Int) {
        background = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setColor(c) }
    }

    private fun rebuildCards() {
        hud.removeAllViews(); cards.clear(); gauges.clear()
        val list = pids()
        for (p in list) hud.addView(card(p),
            LinearLayout.LayoutParams(0, -1, 1f).apply { marginEnd = dp(4) })
        btnMode.text = "Mode : ${modeLabel()}"
        val showE85 = list.any { it.key == "ltft" || it.key == "stft" || it.key == "lamb" }
        e85Bar.visibility = if (showE85) View.VISIBLE else View.GONE
    }

    // ---------- partage ----------
    private fun shareLast() {
        val f = lastFile
        if (f == null || !f.exists()) {
            Toast.makeText(this, "Aucun log enregistré", Toast.LENGTH_LONG).show(); return
        }
        try {
            val uri: Uri = FileProvider.getUriForFile(this, "com.m54logger.fileprovider", f)
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, "Log M54 - ${f.name}")
                putExtra(Intent.EXTRA_TEXT, "Log de roulage M54 Logger.\nRégime, charge, adaptations lambda, températures.")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(i, "Envoyer le log via"))
        } catch (e: Exception) {
            Toast.makeText(this, "Partage impossible : ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // ---------- connexion ----------
    private fun pickDevice() {
        val ad = BluetoothAdapter.getDefaultAdapter()
        if (ad == null || !ad.isEnabled) { status.text = "Active le Bluetooth"; return }
        val devs = try { ad.bondedDevices.toList() } catch (e: SecurityException) {
            status.text = "Permission Bluetooth refusée"; return
        }
        if (devs.isEmpty()) {
            status.text = "Appaire l'ELM327 dans les réglages Bluetooth (code 1234 ou 0000)"
            return
        }
        val names = devs.map { (it.name ?: "?") + "   " + it.address }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Choisis l'ELM327").setItems(names) { _, i -> start(devs[i]) }.show()
    }

    private fun start(d: BluetoothDevice) {
        running = true; btnConnect.text = "Déconnecter"
        worker = Thread { loop(d) }.also { it.start() }
    }

    private fun stop() { running = false; btnConnect.text = "Connecter" }

    private fun ui(f: () -> Unit) = runOnUiThread(f)

    // ---------- boucle ----------
    private fun loop(d: BluetoothDevice) {
        var attempt = 0
        while (running) {
            val elm = ElmClient(d)
            var csv: CsvLogger? = null
            try {
                ui { status.text = "Connexion à l'ELM327..." }
                elm.connect()
                attempt = 0
                DiagActivity.device = d
                ui { status.text = "Connecté" }
                try { dtcCount = Dtc.parse(elm.cmd("03", 3000)).size } catch (_: Exception) {}

                val last = HashMap<String, Double>()
                var fails = 0; var idx = 0; var count = 0
                var t0 = System.currentTimeMillis(); var hz = 0.0
                var curKeys = ""

                while (running) {
                    val list = pids()
                    val key = list.joinToString(",") { it.key }
                    if (key != curKeys) {
                        csv?.close()
                        curKeys = key
                        ui { rebuildCards() }
                        csv = CsvLogger(this, list.map { it.key }, list.map { it.label })
                        lastFile = csv.file
                        idx = 0
                    }
                    val p = list[idx % list.size]; idx++
                    val v = Pids.parse(p, elm.cmd(p.cmd, 600))
                    if (v != null) { last[p.key] = v; fails = 0 }
                    else if (++fails > 20) throw RuntimeException("Pas de réponse du boîtier")

                    count++
                    if (idx % list.size == 0) {
                        val rpm = last["rpm"]; val ld = last["load"]
                        var nm: Double? = null; var ch: Double? = null
                        if (rpm != null && ld != null) {
                            nm = TorqueModel.nm(rpm, ld); ch = TorqueModel.ch(rpm, nm)
                        }
                        if (logging) csv.write(last, nm, ch)

                        val now = System.currentTimeMillis()
                        if (now - t0 > 2000) {
                            hz = count * 1000.0 / (now - t0); count = 0
                            Conso.lh(last["maf"], e85Mode)?.let { litresCumules += it / 1800.0 }
                            t0 = now
                        }

                        val ltft = last["ltft"]
                        val (msg, col) = E85.verdict(ltft)
                        val barTxt = buildString {
                            append("STFT ").append(last["stft"]?.let { "%+.1f%%".format(it) } ?: "--")
                            append("   LTFT ").append(ltft?.let { "%+.1f%%".format(it) } ?: "--")
                            last["lamb"]?.let { append("   λ %.3f".format(it)) }
                            append("   ·   ").append(msg)
                        }
                        val snap = HashMap(last).toMutableMap()
                        // Consommation ESTIMEE : MAF + vitesse. Jamais presentee comme une mesure.
                        val mafV = last["maf"]
                        val spdV = last["spd"]
                        val l100 = Conso.l100(mafV, spdV, e85Mode)
                        val lhV  = Conso.lh(mafV, e85Mode)
                        l100?.let { snap["lhk"] = it }
                        lhV?.let { snap["lit"] = litresCumules + it / 3600.0 * 2.0 }
                        val litresV = litresCumules
                        val nmV = nm; val chV = ch
                        ui {
                            for ((k, pair) in cards)
                                pair.first.setText(snap[k]?.let { "%.1f".format(it) } ?: "--")
                            for ((k, g) in gauges) g.set(snap[k])
                            if (e85Bar.visibility == View.VISIBLE) {
                                e85Bar.setText(barTxt); e85Bar.setTextColor(col)
                            }
                            if (ltft != null && ltft > 32) {
                                warn.visibility = View.VISIBLE
                                warn.text = "⚠ LTFT > +32 % : la correction sature, mélange non compensé"
                            } else warn.visibility = View.GONE
                            val consoTxt = if (l100 != null)
                                "   ·   conso %.1f L/100 (estim.)".format(l100)
                            else if (litresV > 0.0) "   ·   %.2f L brûlés (estim.)".format(litresV) else ""
                            est.setText(if (nmV != null && chV != null)
                                "ESTIMATION  %.0f Nm   %.0f ch  (modèle, non mesuré)".format(nmV, chV) + consoTxt
                            else "ESTIMATION  -- Nm   -- ch  (modèle, non mesuré)" + consoTxt)
                            status.setText("Connecté · %.1f req/s".format(hz) +
                                (if (dtcCount > 0) "  ·  ⚠ $dtcCount défaut(s)" else "") +
                                (if (logging) "  ·  ● REC" else ""))
                        }
                    }
                }
            } catch (e: Exception) {
                attempt++
                val wait = minOf(10, 2 * attempt)
                val m = e.message ?: "erreur inconnue"
                ui { status.text = "Erreur : $m — nouvelle tentative dans ${wait}s" }
                try { Thread.sleep(wait * 1000L) } catch (_: InterruptedException) {}
            } finally { csv?.close(); elm.close() }
        }
        ui { status.text = "Déconnecté" }
    }
}

private fun TextView.setTextColorValue(c: Int) { this.setTextColor(c) }
