package com.example.launcher

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class Profile(val id: String, val name: String, val mods: Set<String>, val game: Boolean)

object Profiles {

    private fun defaults(): List<Profile> = listOf(
        Profile("p_jeu", "Jeu", setOf("tabs", "game", "shortcuts", "profiles"), true),
        Profile("p_travail", "Travail", setOf("tabs", "shortcuts", "profiles"), false),
        Profile("p_nuit", "Nuit", setOf("tabs", "profiles"), true)
    )

    fun load(p: SharedPreferences): List<Profile> {
        val raw = p.getString("profiles_json", null) ?: return defaults()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<Profile>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val m = o.getJSONArray("mods")
                val set = HashSet<String>()
                for (j in 0 until m.length()) set.add(m.getString(j))
                out.add(Profile(o.getString("id"), o.getString("name"), set, o.optBoolean("game", false)))
            }
            out
        } catch (e: Exception) {
            defaults()
        }
    }

    fun save(p: SharedPreferences, list: List<Profile>) {
        val arr = JSONArray()
        list.forEach { pr ->
            arr.put(
                JSONObject()
                    .put("id", pr.id)
                    .put("name", pr.name)
                    .put("game", pr.game)
                    .put("mods", JSONArray(pr.mods.toList()))
            )
        }
        p.edit().putString("profiles_json", arr.toString()).apply()
    }

    fun snapshot(p: SharedPreferences, id: String, name: String): Profile {
        val mods = Modules.all
            .filter { it.available && Modules.isOn(p, it.id) }
            .map { it.id }
            .toSet()
        return Profile(id, name, mods, GameMode.isOn(p))
    }

    fun apply(ctx: Context, pr: Profile) {
        val p = prefs(ctx)
        val light = p.getBoolean("light", false)
        Modules.all.filter { it.available && it.id != "profiles" }.forEach { m ->
            var on = m.id in pr.mods
            if (m.id == "float" && light) on = false
            Modules.set(p, m.id, on)
        }
        if (Modules.isOn(p, "game") && pr.game) GameMode.enable(ctx) else GameMode.disable(ctx)
        FloatService.sync(ctx)
    }
}
