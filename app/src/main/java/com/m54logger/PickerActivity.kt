package com.m54logger

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.WindowManager
import android.widget.*

/** Ecran de selection : valeurs suivies + style d'affichage. */
class PickerActivity : Activity() {

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private val boxes = LinkedHashMap<String, CheckBox>()

    private fun fond(bg: Int, fg: Int, r: Int, b: Button): Button {
        b.setTextColor(fg)
        b.background = GradientDrawable().apply { cornerRadius = r.toFloat(); setColor(bg) }
        return b
    }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val prefs = Prefs(this)
        val current = prefs.selected() ?: Pids.BASIC.map { it.key }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF0A0C0F.toInt())
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }

        root.addView(TextView(this).apply {
            text = "Valeurs à suivre"
            setTextColor(Color.WHITE); textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        })
        root.addView(TextView(this).apply {
            text = "Coche ce que tu veux voir en temps réel sur l'écran d'accueil. Ton choix est conservé."
            setTextColor(0xFF8A939E.toInt()); textSize = 13f
            setPadding(0, dp(6), 0, dp(10))
        })

        val grille = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (p in Pids.ALL) {
            val cb = CheckBox(this).apply {
                text = "${p.label}   (${p.unit})"
                setTextColor(0xFFCED6DF.toInt()); textSize = 17f
                isChecked = p.key in current
                buttonTintList = ColorStateList.valueOf(0xFFFF6D00.toInt())
                setPadding(0, dp(4), 0, dp(4))
            }
            boxes[p.key] = cb
            grille.addView(cb)
        }
        val sc = ScrollView(this).apply { setBackgroundColor(0xFF0A0C0F.toInt()) }
        sc.addView(grille)
        root.addView(sc, LinearLayout.LayoutParams(-1, 0, 1f))

        root.addView(TextView(this).apply {
            text = "Affichage"
            setTextColor(Color.WHITE); textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setPadding(0, dp(12), 0, dp(8))
        })

        val bar2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(bar2, LinearLayout.LayoutParams(-1, -2))

        val bChiffres  = fond(0xFF1E2429.toInt(), 0xFFB8C1CC.toInt(), dp(8), Button(this).apply { text = "Chiffres"; textSize = 15f; isAllCaps = false })
        val bCompteurs = fond(0xFF1E2429.toInt(), 0xFFB8C1CC.toInt(), dp(8), Button(this).apply { text = "Compteurs"; textSize = 15f; isAllCaps = false })
        val bMixte     = fond(0xFF1E2429.toInt(), 0xFFB8C1CC.toInt(), dp(8), Button(this).apply { text = "Mixte"; textSize = 15f; isAllCaps = false })
        for (v in listOf(bChiffres, bCompteurs, bMixte))
            bar2.addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })

        val majStyle = {
            val st = prefs.style()
            fond(if (st == 0) 0xFFFF6D00.toInt() else 0xFF1E2429.toInt(),
                 if (st == 0) Color.BLACK else 0xFFB8C1CC.toInt(), dp(8), bChiffres)
            fond(if (st == 1) 0xFFFF6D00.toInt() else 0xFF1E2429.toInt(),
                 if (st == 1) Color.BLACK else 0xFFB8C1CC.toInt(), dp(8), bCompteurs)
            fond(if (st == 2) 0xFFFF6D00.toInt() else 0xFF1E2429.toInt(),
                 if (st == 2) Color.BLACK else 0xFFB8C1CC.toInt(), dp(8), bMixte)
        }
        bChiffres.setOnClickListener  { prefs.saveStyle(0); majStyle() }
        bCompteurs.setOnClickListener { prefs.saveStyle(1); majStyle() }
        bMixte.setOnClickListener     { prefs.saveStyle(2); majStyle() }
        majStyle()

        val bar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        root.addView(bar, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        fun bt(t: String, bg: Int, fg: Int) = fond(bg, fg, dp(8), Button(this).apply {
            text = t; textSize = 16f; isAllCaps = false
            setPadding(dp(16), dp(10), dp(16), dp(10))
        })
        val ok    = bt("Valider", 0xFFFF6D00.toInt(), Color.BLACK)
        val tout  = bt("Tout", 0xFF1E2429.toInt(), 0xFFB8C1CC.toInt())
        val base  = bt("Basique", 0xFF1E2429.toInt(), 0xFFB8C1CC.toInt())
        val aucun = bt("Aucun", 0xFF1E2429.toInt(), 0xFFB8C1CC.toInt())
        for (v in listOf(ok, tout, base, aucun))
            bar.addView(v, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })

        ok.setOnClickListener {
            val sel = boxes.filterValues { it.isChecked }.keys.toList()
            if (sel.isEmpty()) Toast.makeText(this, "Coche au moins une valeur", Toast.LENGTH_SHORT).show()
            else { prefs.save(sel); finish() }
        }
        tout.setOnClickListener { boxes.values.forEach { it.isChecked = true } }
        base.setOnClickListener {
            boxes.values.forEach { it.isChecked = false }
            Pids.BASIC.forEach { boxes[it.key]?.isChecked = true }
        }
        aucun.setOnClickListener { boxes.values.forEach { it.isChecked = false } }

        setContentView(root)
    }
}
