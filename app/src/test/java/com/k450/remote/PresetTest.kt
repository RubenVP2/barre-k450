package com.k450.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PresetTest {
    private val a = Preset("Été 🎧 \"live\"", SoundMode.MUSIC, -12, listOf(-6, 0, 1, 2, 3, 4, 6), custom = true)
    private val b = Preset("Nuit", SoundMode.NIGHT, 0, List(7) { 0 }, custom = true)

    @Test fun `aller-retour JSON`() = assertEquals(listOf(a, b), Presets.decode(Presets.encode(listOf(a, b))))

    @Test fun `une entree abimee ne fait pas perdre les autres`() {
        val json = Presets.encode(listOf(a, b)).replaceFirst("\"MUSIC\"", "\"INCONNU\"")
        assertEquals(listOf(b), Presets.decode(json))
        assertEquals(emptyList<Preset>(), Presets.decode("pas du json"))
        assertEquals(emptyList<Preset>(), Presets.decode(null))
    }

    @Test fun `identifiants integres uniques, noms deja pris refuses`() {
        assertEquals(Presets.builtIn.size, Presets.builtIn.map { it.name }.toSet().size)
        assertNotNull(Presets.nameError(" FILM ", listOf("Film")))
        assertNotNull(Presets.nameError(" ", emptyList()))
        assertNull(Presets.nameError("Nuit", listOf("Film")))
    }

    @Test fun `les presets fournis ne cumulent pas les basses et restent sobres`() = Presets.builtIn.forEach {
        assertTrue(it.name, it.eq[0] <= 0)
        assertTrue(it.name, it.eq.max() <= 2)
        // Le mode Musique ajoute déjà 3 dB à 2 kHz.
        if (it.mode == SoundMode.MUSIC) assertTrue(it.name, it.eq[3] <= 0 && it.eq[4] <= 0)
    }

    @Test fun `les presets personnels survivent au redemarrage`() {
        val app = RuntimeEnvironment.getApplication()
        val vm = RemoteViewModel(app)
        vm.mode(SoundMode.MOVIE); vm.woofer(5); vm.eq(listOf(0, 0, 0, 0, 0, 0, -3))
        vm.savePreset(" Salon ")
        vm.woofer(-1)
        vm.savePreset("Salon")
        vm.savePreset("Autre")
        vm.deletePreset("Autre")
        val again = RemoteViewModel(app).state.value.customPresets
        assertEquals(listOf(Preset("Salon", SoundMode.MOVIE, -1, listOf(0, 0, 0, 0, 0, 0, -3), custom = true)), again)
    }
}
