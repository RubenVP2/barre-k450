package com.k450.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    @Test fun `noms integres uniques et reserves`() {
        assertEquals(Presets.builtIn.size, Presets.builtIn.map { it.name.lowercase() }.toSet().size)
        assertNotNull(Presets.nameError(" FILM ", emptyList()))
        assertNotNull(Presets.nameError(" ", emptyList()))
        assertNotNull(Presets.nameError("nuit", listOf(b)))
        assertNull(Presets.nameError("Nuit", emptyList()))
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
