package com.k450.remote

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

enum class Link { OFFLINE, CONNECTING, CONNECTED }
enum class IrSource { NONE, BUILT_IN, AUDIO }

sealed interface IdSet {
    data object Ready : IdSet
    data object TurningOff : IdSet
    data class Holding(val progress: Float) : IdSet
    data object PoweringOn : IdSet
    data object Confirm : IdSet
    data object Linked : IdSet
    data object Failed : IdSet
}

data class UiState(
    val link: Link = Link.OFFLINE,
    val ir: IrSource = IrSource.NONE,
    val needsPermission: Boolean = false,
    val devices: List<PairedDevice> = emptyList(),
    val volume: Int? = null,
    val muted: Boolean = false,
    val source: Source? = null,
    val mode: SoundMode? = null,
    val woofer: Int = 0,
    val eq: List<Int> = List(7) { 0 },
    val customPresets: List<Preset> = emptyList(),
    /** Nom du dernier preset appliqué. */
    val preset: String? = null,
    val idSet: IdSet = IdSet.Ready,
    val message: String? = null,
) {
    val canControl get() = link == Link.CONNECTED || ir != IrSource.NONE
}

class RemoteViewModel(private val app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("k450", 0)
    private val builtIn = BuiltInIr(app)
    private val audio = AudioIr(app)
    private val irBusy = Mutex()
    private var connectJob: Job? = null
    private var idSetJob: Job? = null
    private var presetJob: Job? = null

    private val _state = MutableStateFlow(
        UiState(
            woofer = prefs.getInt("woofer", 0),
            eq = prefs.getString("eq", null)?.split(",")?.map { it.toInt() } ?: List(7) { 0 },
            customPresets = Presets.decode(prefs.getString("presets", null)),
        )
    )
    val state = _state.asStateFlow()

    private val bt = BtClient(
        app, viewModelScope,
        onEvent = { e ->
            _state.update {
                when (e) {
                    is BtEvent.Volume -> it.copy(volume = e.level)
                    is BtEvent.Mute -> it.copy(muted = e.on)
                    is BtEvent.SourceChanged -> it.copy(source = e.source)
                    BtEvent.PoweredOff -> it
                }
            }
            if (e == BtEvent.PoweredOff) disconnect()
        },
        onClosed = { _state.update { it.offline() } },
    )

    private fun UiState.offline() =
        copy(link = Link.OFFLINE, volume = null, muted = false, source = null, mode = null, preset = null)

    private fun hasPermission() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        app.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    /** Appelé à chaque retour au premier plan. */
    fun refresh() {
        val ir = when {
            builtIn.isAvailable() -> IrSource.BUILT_IN
            audio.isAvailable() && prefs.getBoolean("audioIr", false) -> IrSource.AUDIO
            else -> IrSource.NONE
        }
        val granted = hasPermission()
        val devices = if (granted) bt.pairedDevices() else emptyList()
        _state.update { it.copy(ir = ir, needsPermission = !granted, devices = devices) }
        if (granted && _state.value.link == Link.OFFLINE && idSetJob?.isActive != true) {
            val target = prefs.getString("device", null)?.takeIf { a -> devices.any { it.address == a } }
                ?: devices.firstOrNull { it.looksLikeSoundbar() }?.address
            if (target != null && bt.isEnabled()) connect(target, silent = true)
        }
    }

    fun connect(address: String, silent: Boolean = false) {
        if (connectJob?.isActive == true) return
        connectJob = viewModelScope.launch {
            _state.update { it.copy(link = Link.CONNECTING) }
            try {
                bt.connect(address)
                prefs.edit().putString("device", address).apply()
                _state.update { it.copy(link = Link.CONNECTED) }
                delay(600)
                bt.send(BtCommands.appStart)
                delay(300)
                bt.send(BtCommands.askVolume, BtCommands.askMute, BtCommands.askSource)
            } catch (_: Exception) {
                bt.close()
                _state.update { it.offline() }
                if (!silent) say("La barre ne répond pas. Allumez-la, choisissez la source BT, puis réessayez.")
            }
        }
    }

    fun disconnect() {
        connectJob?.cancel()
        bt.close()
        _state.update { it.offline() }
    }

    fun useAudioAdapter() {
        if (!audio.isAvailable()) {
            say("Aucun adaptateur détecté sur la prise casque ou USB-C.")
            return
        }
        prefs.edit().putBoolean("audioIr", true).apply()
        refresh()
    }

    private fun say(text: String) = _state.update { it.copy(message = text) }
    fun messageShown() = _state.update { it.copy(message = null) }

    private suspend fun irSend(key: IrKey, frames: Int, onProgress: (Float) -> Unit = {}) {
        val emitter = if (_state.value.ir == IrSource.AUDIO) audio else builtIn
        emitter.send(key, frames, onProgress)
    }

    /** Bluetooth si la barre est connectée, infrarouge sinon. */
    private fun send(command: ByteArray?, key: IrKey?) {
        viewModelScope.launch {
            val s = _state.value
            when {
                s.link == Link.CONNECTED && command != null ->
                    if (!bt.send(command)) say("Commande non envoyée : liaison Bluetooth perdue.")
                s.ir != IrSource.NONE && key != null -> if (irBusy.tryLock()) try {
                    irSend(key, IrFrames.TAP_FRAMES)
                } catch (_: Exception) {
                    say("L'émetteur infrarouge n'a pas répondu.")
                } finally {
                    irBusy.unlock()
                }
                else -> say("Connectez la barre en Bluetooth pour cette commande.")
            }
        }
    }

    fun power() = send(BtCommands.power, IrKey.POWER)
    fun mute() = send(BtCommands.mute, IrKey.MUTE)
    fun volumeUp() = send(BtCommands.volumeUp, IrKey.VOL_UP)
    fun volumeDown() = send(BtCommands.volumeDown, IrKey.VOL_DOWN)
    fun nextSource() = send(BtCommands.nextSource, IrKey.SOURCE)
    fun playPause() = send(BtCommands.playPause, IrKey.PLAY_PAUSE)
    fun next() = send(BtCommands.next, IrKey.NEXT)
    fun previous() = send(BtCommands.previous, IrKey.PREVIOUS)
    fun surround() = send(BtCommands.surround, IrKey.SURROUND)
    fun source(s: Source) = send(BtCommands.source(s), s.ir)
    fun cycleMode() = send(null, IrKey.SOUND_EFFECT)
    fun wooferStep(up: Boolean) = send(null, if (up) IrKey.WOOFER_UP else IrKey.WOOFER_DOWN)

    fun mode(m: SoundMode) {
        _state.update { it.copy(mode = m) }
        send(BtCommands.soundMode(m), null)
    }

    fun woofer(level: Int) {
        setWoofer(level)
        send(BtCommands.woofer(level), null)
    }

    private fun setWoofer(level: Int) {
        _state.update { it.copy(woofer = level) }
        prefs.edit().putInt("woofer", level).apply()
    }

    fun eq(band: Int, gain: Int) {
        setEq(_state.value.eq.toMutableList().also { it[band] = gain })
        send(BtCommands.eq(band, gain), null)
    }

    fun eqReset() {
        setEq(List(7) { 0 })
        send(BtCommands.eqReset, null)
    }

    /**
     * Mode d'abord, puis caisson et bandes, espacés : la file de commandes de la barre est courte.
     * Les valeurs sont relues à chaque envoi, pour qu'un curseur bougé entre-temps l'emporte.
     */
    fun applyPreset(p: Preset) {
        if (_state.value.link != Link.CONNECTED) return
        presetJob?.cancel()
        _state.update { it.copy(mode = p.mode, preset = p.name) }
        setWoofer(p.woofer)
        setEq(p.eq)
        presetJob = viewModelScope.launch {
            val commands = buildList<() -> ByteArray> {
                add { BtCommands.soundMode(_state.value.mode ?: p.mode) }
                add { BtCommands.woofer(_state.value.woofer) }
                repeat(7) { band -> add { BtCommands.eq(band, _state.value.eq[band]) } }
            }
            commands.forEachIndexed { i, command ->
                if (!bt.send(command())) {
                    say("Preset non appliqué en entier : liaison Bluetooth perdue.")
                    return@launch
                }
                delay(if (i == 0) 400L else 120L)
            }
        }
    }

    /** Enregistre les réglages affichés ; un preset personnel du même nom est remplacé. */
    fun savePreset(name: String) {
        val s = _state.value
        val saved = Preset(name.trim(), s.mode ?: return, s.woofer, s.eq, custom = true)
        val known = s.customPresets.any { it.name == saved.name }
        setPresets(
            if (known) s.customPresets.map { if (it.name == saved.name) saved else it }
            else s.customPresets + saved
        )
        _state.update { it.copy(preset = saved.name) }
    }

    fun deletePreset(name: String) {
        setPresets(_state.value.customPresets.filter { it.name != name })
        _state.update { it.copy(preset = null) }
    }

    private fun setPresets(list: List<Preset>) {
        _state.update { it.copy(customPresets = list) }
        prefs.edit().putString("presets", Presets.encode(list)).apply()
    }

    private fun setEq(values: List<Int>) {
        _state.update { it.copy(eq = values) }
        prefs.edit().putString("eq", values.joinToString(",")).apply()
    }

    private fun step(s: IdSet) = _state.update { it.copy(idSet = s) }

    /**
     * Procédure du manuel : barre en veille, maintien de Mute 5 s (« ID SET » s'affiche),
     * puis mise en marche pendant que la LED du caisson clignote.
     */
    fun startIdSet() {
        if (idSetJob?.isActive == true || _state.value.ir == IrSource.NONE) return
        idSetJob = viewModelScope.launch {
            irBusy.lock()
            try {
                if (_state.value.link == Link.CONNECTED) {
                    // Liaison Bluetooth active = barre allumée : on l'éteint d'abord.
                    step(IdSet.TurningOff)
                    bt.send(BtCommands.power)
                    delay(1500)
                    disconnect()
                    delay(4500)
                }
                step(IdSet.Holding(0f))
                irSend(IrKey.MUTE, IrFrames.HOLD_FRAMES) { step(IdSet.Holding(it)) }
                step(IdSet.PoweringOn)
                delay(3000)
                irSend(IrKey.POWER, IrFrames.TAP_FRAMES)
                delay(6000)
                step(IdSet.Confirm)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                step(IdSet.Ready)
                say("L'émetteur infrarouge n'a pas répondu.")
            } finally {
                irBusy.unlock()
            }
        }
    }

    fun cancelIdSet() {
        idSetJob?.cancel()
        step(IdSet.Ready)
    }

    fun idSetResult(linked: Boolean) = step(if (linked) IdSet.Linked else IdSet.Failed)
    fun idSetReset() = step(IdSet.Ready)

    override fun onCleared() = bt.close()
}
