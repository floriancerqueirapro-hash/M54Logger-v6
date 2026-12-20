package com.m54logger

import android.content.Context

/** Choix des valeurs suivies, memorise entre deux lancements. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("m54", Context.MODE_PRIVATE)

    /** Renvoie la liste cochee, ou null si l'utilisateur n'a rien choisi (=> mode par defaut). */
    fun selected(): List<String>? =
        sp.getString("pids", null)?.split(",")?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }

    fun save(keys: List<String>) =
        sp.edit().putString("pids", keys.joinToString(",")).apply()

    fun editClear() = sp.edit().remove("pids").apply()

    /** 0 = chiffres, 1 = compteurs a graduation, 2 = mixte */
    fun style(): Int = sp.getInt("style", 0)
    fun saveStyle(v: Int) = sp.edit().putInt("style", v).apply()

    fun mode(): Int = sp.getInt("mode", 0)
    fun saveMode(m: Int) = sp.edit().putInt("mode", m).apply()
}
