package com.k450.remote

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Un réglage complet du son : mode de la barre, niveau du caisson et égaliseur 7 bandes. */
data class Preset(
    val name: String,
    val mode: SoundMode,
    val woofer: Int,
    val eq: List<Int>,
    val custom: Boolean = false,
) {
    init {
        require(name.isNotBlank())
        require(woofer == -12 || woofer in -6..6)
        require(eq.size == 7 && eq.all { it in -6..6 })
    }

    fun matches(s: UiState) = s.mode == mode && s.woofer == woofer && s.eq == eq
}

object Presets {
    const val MAX_NAME = 24

    /** Bandes : 150, 300, 600 Hz, 1,2, 2,5, 5, 10 kHz. */
    val builtIn = listOf(
        Preset("Film", SoundMode.MOVIE, 2, listOf(1, 0, 0, 0, 1, 1, 1)),
        Preset("Séries et dialogues", SoundMode.VOICE, -2, listOf(-2, -1, 0, 2, 3, 2, 0)),
        Preset("Match", SoundMode.SPORTS, 0, listOf(0, -1, 0, 1, 2, 1, 1)),
        Preset("Jeux vidéo", SoundMode.STANDARD, 2, listOf(1, 0, 0, 1, 2, 2, 1)),
        Preset("Rap et électro", SoundMode.MUSIC, 4, listOf(3, 1, -1, 0, 0, 1, 2)),
        Preset("Pop et rock", SoundMode.MUSIC, 2, listOf(2, 1, -1, 0, 1, 2, 2)),
        Preset("Jazz et classique", SoundMode.STANDARD, 0, listOf(0, 0, 0, 0, 0, 1, 1)),
        Preset("Podcast et radio", SoundMode.VOICE, -4, listOf(-3, -1, 0, 2, 2, 1, 0)),
        Preset("Soirée discrète", SoundMode.NIGHT, -4, listOf(-2, -1, 0, 1, 2, 1, 0)),
    )

    /** Message d'erreur, ou null si le nom convient. */
    fun nameError(name: String, custom: List<Preset>): String? = when {
        name.isBlank() -> "Donnez un nom au preset."
        (builtIn + custom).any { it.name.equals(name.trim(), ignoreCase = true) } -> "Ce nom est déjà pris."
        else -> null
    }

    fun encode(presets: List<Preset>): String = JSONArray(
        presets.map {
            JSONObject().put("name", it.name).put("mode", it.mode.name)
                .put("woofer", it.woofer).put("eq", JSONArray(it.eq))
        }
    ).toString()

    /** Une entrée illisible est ignorée sans perdre les autres. */
    fun decode(json: String?): List<Preset> {
        val array = try {
            JSONArray(json ?: return emptyList())
        } catch (_: JSONException) {
            return emptyList()
        }
        return (0 until array.length()).mapNotNull { i ->
            try {
                val o = array.getJSONObject(i)
                val eq = o.getJSONArray("eq")
                Preset(
                    o.getString("name"), SoundMode.valueOf(o.getString("mode")), o.getInt("woofer"),
                    List(eq.length()) { eq.getInt(it) }, custom = true,
                )
            } catch (_: JSONException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }
}
