package com.k450.remote

import androidx.annotation.StringRes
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
    /** Nom traduit d'un preset fourni ; `name` n'est alors que son identifiant. */
    @StringRes val label: Int? = null,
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

    /**
     * Bandes : 150, 300, 600 Hz, 1,2, 2,5, 5, 10 kHz.
     *
     * Le mode sonore a déjà son égaliseur, auquel ces valeurs s'ajoutent (voir docs/PROTOCOL.md) :
     * on corrige donc peu, et les basses viennent du caisson plutôt que de la bande 150 Hz.
     */
    val builtIn = listOf(
        Preset("builtin.movie", SoundMode.MOVIE, 1, listOf(-1, -1, 0, 0, 1, 0, -1), label = R.string.preset_movie),
        Preset("builtin.dialogue", SoundMode.VOICE, -2, listOf(0, -1, 0, 1, 2, 1, 0), label = R.string.preset_dialogue),
        Preset("builtin.match", SoundMode.SPORTS, 0, listOf(0, -1, 0, 1, 1, 0, 0), label = R.string.preset_match),
        Preset("builtin.games", SoundMode.STANDARD, 2, listOf(0, -1, 0, 0, 1, 1, 0), label = R.string.preset_games),
        Preset("builtin.rap", SoundMode.STANDARD, 4, listOf(0, -1, -1, 0, 0, 0, 1), label = R.string.preset_rap),
        Preset("builtin.rock", SoundMode.MUSIC, 1, listOf(0, 0, 0, -1, -1, 0, 1), label = R.string.preset_rock),
        Preset("builtin.jazz", SoundMode.STANDARD, 0, listOf(0, 0, 0, 0, 0, 0, 0), label = R.string.preset_jazz),
        Preset("builtin.podcast", SoundMode.VOICE, -4, listOf(0, 0, 0, 1, 1, 0, 0), label = R.string.preset_podcast),
        Preset("builtin.quiet", SoundMode.NIGHT, -3, listOf(0, 0, 0, 0, 1, 0, 0), label = R.string.preset_quiet),
    )

    /** Message d'erreur, ou null si le nom convient. */
    @StringRes
    fun nameError(name: String, taken: List<String>): Int? = when {
        name.isBlank() -> R.string.error_name_blank
        taken.any { it.equals(name.trim(), ignoreCase = true) } -> R.string.error_name_taken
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
