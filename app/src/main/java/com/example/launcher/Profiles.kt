package com.example.launcher

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class Profile(val id: String, val name: String, val o: JSONObject)

object Profiles {

    private fun obj(vararg pairs: Pair<String, Any>): JSONObject {
        val o = JSONObject()
        pairs.forEach { (k, v) -> o.put(k, v) }
        return o
    }

    fun defaults(): List<Profile> = listOf(
        Profile("p_jeu", "Jeu", obj("game" to true, "dnd" to 1, "rot" to false)),
        Profile("p_travail", "Travail", obj("game" to false, "dnd" to 0, "bright" to 0)),
        Profile("p_nuit", "Nuit", obj("dnd" to 2, "bright" to 30, "dark" to true))
    )

    fun load(p: SharedPreferences): List<Profile> {
        val raw = p.getString("profiles_json", null) ?: return defaults()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<Profile>()
            for (i in 0 until arr.length()) {
                val j = arr.getJSONObject(i)
                val o: JSONObject = if (j.has("o")) {
                    j.getJSONObject("o")
                } else {
                    val legacy = JSONObject()
                    if (j.has("game")) legacy.put("game", j.getBoolean("game"))
                    if (j.has("mods")) legacy.put("mods", j.getJSONArray("mods"))
                    legacy
                }
                out.add(Profile(j.getString("id"), j.getString("name"), o))
            }
            out
        } catch (e: Exception) {
            defaults()
        }
    }

    fun save(p: SharedPreferences, list: List<Profile>) {
        val arr = JSONArray()
        list.forEach { pr ->
            arr.put(JSONObject().put("id", pr.id).put("name", pr.name).put("o", pr.o))
        }
        p.edit().putString("profiles_json", arr.toString()).apply()
    }

    fun apply(ctx: Context, pr: Profile) {
        val p = prefs(ctx)
        val o = pr.o

        if (o.has("light")) {
            p.edit().putBoolean("light", o.optBoolean("light", false)).apply()
        }

        if (o.has("mods")) {
            val arr = o.optJSONArray("mods")
            val set = HashSet<String>()
            if (arr != null) {
                for (i in 0 until arr.length()) set.add(arr.getString(i))
            }
            val light = p.getBoolean("light", false)
            Modules.all.filter { it.available && it.id != "profiles" && it.id != "tabs" }.forEach { m ->
                var on = m.id in set
                if (m.id == "float" && light) on = false
                Modules.set(p, m.id, on)
            }
        } else if (o.optBoolean("light", false)) {
            Modules.set(p, "float", false)
        }

        if (o.has("game")) {
            if (o.optBoolean("game", false) && Modules.isOn(p, "game")) {
                GameMode.enable(ctx)
            } else {
                GameMode.disable(ctx)
            }
        }

        if (o.has("dnd")) Tools.setDnd(ctx, o.optInt("dnd", 0))

        if (o.has("bright")) {
            val v = o.optInt("bright", 0)
            if (v <= 0) Tools.setAutoBrightness(ctx) else Tools.setBrightness(ctx, v)
        }

        if (o.has("rot")) Tools.setAutoRotate(ctx, o.optBoolean("rot", true))
        if (o.has("vol")) Tools.setMediaVolume(ctx, o.optInt("vol", 50))
        if (o.has("timeout")) Tools.setScreenTimeout(ctx, o.optInt("timeout", 60000))

        if (o.has("torch")) {
            val on = o.optBoolean("torch", false)
            if (Tools.setTorch(ctx, on)) p.edit().putBoolean("torch_on", on).apply()
        }

        if (o.has("dark")) {
            p.edit().putBoolean("dark", o.optBoolean("dark", true)).apply()
        }

        if (o.has("tab")) {
            val id = o.optString("tab", "")
            val raw = p.getString("tabs_json", null)
            if (id.isNotEmpty() && raw != null) {
                try {
                    val arr = JSONArray(raw)
                    for (i in 0 until arr.length()) {
                        if (arr.getJSONObject(i).getString("id") == id) {
                            p.edit().putInt("activeTab", i).apply()
                        }
                    }
                } catch (e: Exception) {
                }
            }
        }

        FloatService.sync(ctx)

        if (o.has("apps")) {
            val arr = o.optJSONArray("apps")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val it = ctx.packageManager.getLaunchIntentForPackage(arr.getString(i))
                    if (it != null) {
                        try {
                            ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        } catch (e: Exception) {
                        }
                    }
                }
            }
        }
    }
}
