package com.k450.remote

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "fr-w384dp-h832dp-xhdpi")
class ScreenTest {
    @get:Rule val rule = createComposeRule()

    private val rap = Presets.builtIn.first { it.label == R.string.preset_rap }
    private val mine = Preset("Vinyles du dimanche", SoundMode.MUSIC, 1, listOf(1, 1, 0, 0, 0, 1, 0), custom = true)
    private val on = UiState(
        link = Link.CONNECTED, volume = 14, source = Source.DIN,
        mode = rap.mode, woofer = rap.woofer, eq = rap.eq, preset = rap.name, customPresets = listOf(mine),
    )
    private val ir = UiState(ir = IrSource.BUILT_IN)

    private fun shot(name: String, state: UiState, screen: Screen = Screen.HOME) {
        rule.mainClock.autoAdvance = false
        rule.setContent { K450Theme { RemoteApp(state, screen, {}, Actions()) } }
        rule.mainClock.advanceTimeBy(400)
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    private fun idset(name: String, s: IdSet, base: UiState = ir) = shot("idset_$name", base.copy(idSet = s), Screen.IDSET)

    @Test fun home() = shot("home", on)
    @Test fun homeLoud() = shot("home_fort", on.copy(volume = 43))
    @Test fun homeMuted() = shot("home_muet", on.copy(muted = true))
    @Test fun homeIr() = shot("home_infrarouge", ir)
    @Test fun homeOffline() = shot("home_hors_ligne", UiState())
    @Config(qualifiers = "en-w384dp-h832dp-xhdpi")
    @Test fun homeEnglish() = shot("en_home", on)

    @Config(qualifiers = "en-w384dp-h832dp-xhdpi")
    @Test fun soundEnglish() = shot("en_sound", on.copy(customPresets = listOf(mine.copy(name = "Sunday vinyl"))), Screen.SOUND)

    @Config(qualifiers = "en-w384dp-h832dp-xhdpi")
    @Test fun idSetEnglish() = idset("en", IdSet.Ready)

    @Test fun source() = shot("source", on, Screen.SOURCE)
    @Test fun sourceOffline() = shot("source_hors_ligne", UiState(devices = listOf(PairedDevice("[AV] Samsung Soundbar K450", "0"))), Screen.SOURCE)
    @Test fun sound() = shot("son", on, Screen.SOUND)
    @Test fun soundModified() = shot("son_modifie", on.copy(preset = mine.name), Screen.SOUND)
    @Test fun soundIr() = shot("son_infrarouge", ir, Screen.SOUND)
    @Test fun ready() = idset("pret", IdSet.Ready)
    @Test fun readyWithoutIr() = idset("pret_sans_ir", IdSet.Ready, on)
    @Test fun arming() = idset("compte", IdSet.Arming(3))
    @Test fun holding() = idset("envoi", IdSet.Holding(.6f))
    @Test fun manual() = idset("guide", IdSet.ManualHold, UiState())
    @Test fun confirm() = idset("led", IdSet.Confirm)
    @Test fun linked() = idset("ok", IdSet.Linked)
    @Test fun failed() = idset("echec", IdSet.Failed)

    @Config(sdk = [34], qualifiers = "fr-w360dp-h700dp-xhdpi", fontScale = 1.5f)
    @Test fun bigText() = shot("grand_texte", on)

    @Config(sdk = [34], qualifiers = "fr-w360dp-h700dp-xhdpi", fontScale = 1.5f)
    @Test fun bigTextSound() = shot("grand_texte_son", on, Screen.SOUND)

    @Config(sdk = [34], qualifiers = "fr-w360dp-h700dp-xhdpi", fontScale = 1.5f)
    @Test fun bigTextIdSet() = shot("grand_texte_idset", on.copy(idSet = IdSet.Confirm), Screen.IDSET)

    private fun app(state: UiState, actions: Actions, start: Screen = Screen.HOME) {
        val screen = mutableStateOf(start)
        rule.setContent { K450Theme { RemoteApp(state, screen.value, { screen.value = it }, actions) } }
    }

    @Test fun `ID SET part en un appui avec infrarouge`() {
        rule.mainClock.autoAdvance = false
        var started = false
        app(ir, Actions(startIdSet = { started = true }))
        rule.onNodeWithText("ID\u00a0SET").performClick()
        assertTrue(started)
    }

    @Test fun `sans infrarouge, ID SET explique avant d'agir`() {
        rule.mainClock.autoAdvance = false
        var started = false
        app(on, Actions(startIdSet = { started = true }))
        rule.onNodeWithText("ID\u00a0SET").performClick()
        rule.mainClock.advanceTimeBy(500)
        assertFalse(started)
        rule.onNodeWithText("Me guider").assertIsDisplayed().performClick()
        assertTrue(started)
    }

    @Test fun `le haut monte, le bas baisse, la ligne se glisse`() {
        var steps = ""
        var target = -1
        app(on, Actions(volumeUp = { steps += "+" }, volumeDown = { steps += "-" }, volumeTo = { target = it }))
        rule.onNodeWithContentDescription("Monter le volume").performClick()
        rule.onNodeWithContentDescription("Baisser le volume").performTouchInput { click(center) }
        assertEquals("+-", steps)
        val line = rule.onNode(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
        line.performTouchInput { down(center); moveBy(androidx.compose.ui.geometry.Offset(0f, -200f)); up() }
        assertTrue("cible $target", target in 18..40)
        line.performSemanticsAction(SemanticsActions.SetProgress) { it(30f) }
        assertEquals(30, target)
    }

    @Test fun `la ligne de volume ne bloque pas le bouton moins`() {
        var downs = 0
        app(on.copy(volume = 2), Actions(volumeDown = { downs++ }))
        rule.onNodeWithContentDescription("Baisser le volume").performTouchInput { click(bottomRight - androidx.compose.ui.geometry.Offset(60f, 60f)) }
        assertEquals(1, downs)
    }

    @Test fun `toucher un preset l'applique`() {
        var applied: Preset? = null
        app(on, Actions(applyPreset = { applied = it }), Screen.SOUND)
        rule.onNodeWithText("Match").performClick()
        assertEquals(R.string.preset_match, applied?.label)
    }

    @Test fun `dessiner l'egaliseur n'envoie qu'une fois, au lever du doigt`() {
        val sent = mutableListOf<List<Int>>()
        app(on, Actions(eq = { sent += it }), Screen.SOUND)
        rule.onNodeWithContentDescription("150 Hz").performTouchInput {
            down(topCenter); moveTo(bottomCenter); up()
        }
        assertEquals(listOf(listOf(-6) + rap.eq.drop(1)), sent)
    }

    @Test fun `enregistrer un preset sous un nouveau nom`() {
        var saved: String? = null
        app(on, Actions(savePreset = { saved = it }), Screen.SOUND)
        rule.onNodeWithText("Enregistrer ce son").performScrollTo().performClick()
        rule.onNodeWithText("Enregistrer").performScrollTo().assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("film")
        rule.onNodeWithText("Ce nom est déjà pris.").assertExists()
        rule.onNodeWithText("Enregistrer").assertIsNotEnabled()
        rule.onRoot().captureRoboImage("build/shots/son_nom.png")
        rule.onNode(hasSetTextAction()).performTextReplacement(" Vinyles ")
        rule.onNodeWithText("Enregistrer").performClick()
        assertEquals("Vinyles", saved)
    }
}
