package com.example.launcher

import android.content.Context
import android.content.SharedPreferences

data class ModuleDef(
    val id: String,
    val title: String,
    val desc: String,
    val available: Boolean,
    val warn: String? = null
)

object Modules {
    val all = listOf(
        ModuleDef("tabs", "Accueil à onglets", "Onglets d'apps sur l'écran d'accueil", true),
        ModuleDef("agenda", "Agenda", "Tâches et événements dans un onglet", true),
        ModuleDef(
            "float", "Bouton flottant", "Panneau rapide par-dessus toutes les apps", true,
            "Peut être bloqué par certains téléphones (tourne en continu)"
        ),
        ModuleDef("game", "Mode jeu", "Ne pas déranger, luminosité, rotation", true),
        ModuleDef("shortcuts", "Raccourcis de réglages", "Lampe, luminosité, rotation, données", true),
        ModuleDef("profiles", "Profils", "Jeu, Travail, Nuit : un appui pour tout régler", true),
        ModuleDef("clean", "Nettoyage (Shizuku)", "Arrêt des apps en arrière-plan", false),
        ModuleDef("monitor", "Surveillance", "RAM, stockage, apps gourmandes", false)
    )

    fun isOn(p: SharedPreferences, id: String): Boolean =
        p.getBoolean("mod_$id", id == "tabs" || id == "agenda")

    fun set(p: SharedPreferences, id: String, on: Boolean) {
        p.edit().putBoolean("mod_$id", on).apply()
    }
}

val ACCENT_LIST = listOf(
    0xFF7C9CFFL, 0xFFB388FFL, 0xFFFF7EB6L,
    0xFF6EE7A8L, 0xFFFFB066L, 0xFFFF6B6BL
)

fun prefs(c: Context): SharedPreferences =
    c.getSharedPreferences("launcher", Context.MODE_PRIVATE)
