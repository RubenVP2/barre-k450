package com.k450.remote

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h852dp-xhdpi")
class ScreenTest {
    @get:Rule val rule = createComposeRule()

    private val on = UiState(link = Link.CONNECTED, ir = IrSource.BUILT_IN, volume = 14, source = Source.DIN, mode = SoundMode.MOVIE, woofer = 3, eq = listOf(2, 1, 0, 0, 1, 2, 3))

    private fun shot(name: String, state: UiState, tab: Tab, dark: Boolean = true) {
        rule.mainClock.autoAdvance = false
        rule.setContent { K450Theme(dark) { RemoteApp(state, tab, {}, Actions()) } }
        rule.mainClock.advanceTimeBy(100)
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }

    @Test fun remote() = shot("remote", on, Tab.REMOTE)
    @Test fun remoteLight() = shot("remote_light", UiState(ir = IrSource.BUILT_IN), Tab.REMOTE, false)
    @Test fun offline() = shot("offline", UiState(), Tab.REMOTE)
    @Test fun sound() = shot("sound", on, Tab.SOUND)
    private val mine = Preset("Vinyles du dimanche", SoundMode.MUSIC, 1, listOf(1, 1, 0, 0, 0, 1, 0), custom = true)

    @Test fun presets() = shot("presets", on.copy(mode = SoundMode.MUSIC, woofer = 1, eq = mine.eq, customPresets = listOf(mine), preset = mine.name), Tab.SOUND)
    @Test fun presetModified() = shot("preset_modified", on.copy(customPresets = listOf(mine), preset = mine.name), Tab.SOUND, false)

    @Test fun `enregistrer un preset sous un nouveau nom`() {
        var saved: String? = null
        rule.setContent {
            K450Theme { RemoteApp(on.copy(customPresets = listOf(mine)), Tab.SOUND, {}, Actions(savePreset = { saved = it })) }
        }
        rule.onNodeWithText("Enregistrer mes réglages").performClick()
        rule.onNodeWithText("Enregistrer").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextInput("film")
        rule.onNodeWithText("Ce nom est déjà pris.").assertExists()
        rule.onNodeWithText("Enregistrer").assertIsNotEnabled()
        rule.onRoot().captureRoboImage("build/shots/preset_name.png")
        rule.onNode(hasSetTextAction()).performTextReplacement(" Vinyles ")
        rule.onNodeWithText("Enregistrer").performClick()
        assertEquals("Vinyles", saved)
    }

    @Test fun `toucher un preset l'applique`() {
        var applied: Preset? = null
        rule.setContent { K450Theme { RemoteApp(on, Tab.SOUND, {}, Actions(applyPreset = { applied = it })) } }
        rule.onNodeWithText("Rap et électro").performClick()
        assertEquals("Rap et électro", applied?.name)
    }

    @Test fun soundIr() = shot("sound_ir", UiState(ir = IrSource.BUILT_IN), Tab.SOUND)
    @Test fun idset() = shot("idset", UiState(ir = IrSource.BUILT_IN), Tab.IDSET)
    @Test fun holding() = shot("idset_hold", UiState(ir = IrSource.BUILT_IN, idSet = IdSet.Holding(.6f)), Tab.IDSET)
    @Test fun failed() = shot("idset_fail", UiState(ir = IrSource.BUILT_IN, idSet = IdSet.Failed), Tab.IDSET, false)
    @Test fun noIr() = shot("idset_noir", UiState(), Tab.IDSET, false)

    @Config(sdk = [34], qualifiers = "w360dp-h700dp-xhdpi", fontScale = 1.5f)
    @Test fun bigText() = shot("big_text", on, Tab.REMOTE)

    @Test fun `parcours ID SET depuis la telecommande`() {
        val tab = mutableStateOf(Tab.REMOTE)
        var started = false
        rule.setContent {
            K450Theme { RemoteApp(UiState(ir = IrSource.BUILT_IN), tab.value, { tab.value = it }, Actions(startIdSet = { started = true })) }
        }
        rule.onNodeWithText("Jumeler le caisson (ID SET)").performClick()
        rule.onNodeWithText("Lancer ID SET").assertIsDisplayed().performClick()
        assertTrue(started)
    }
}
