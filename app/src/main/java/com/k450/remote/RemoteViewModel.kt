package com.k450.remote

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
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
    /** Compte à rebours annulable : un appui par mégarde n'éteint pas la barre. */
    data class Arming(val seconds: Int) : IdSet
    data object TurningOff : IdSet
    data class Holding(val progress: Float) : IdSet
    data object PoweringOn : IdSet
    /** Téléphone sans infrarouge : la personne tient Muet sur la télécommande Samsung. */
    data object ManualHold : IdSet
    data object ManualPower : IdSet
    data object Confirm : IdSet
    data object Linked : IdSet
    data object Failed : IdSet
}

val IdSet.isRunning
    get() = this is IdSet.Arming || this is IdSet.TurningOff || this is IdSet.Holding || this is IdSet.PoweringOn

/** Volume maximal de la barre, lu dans son firmware. */
const val MAX_VOLUME = 50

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
    @StringRes val message: Int? = null,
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
    private var volumeJob: Job? = null
    private var volumeTarget = 0

    /** Réglages de son à envoyer : 0 = mode, 1 = caisson, 2 à 8 = bandes de l'égaliseur. */
    private val pendingSound = sortedSetOf<Int>()
    private var soundJob: Job? = null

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
                    // Pendant un glissé, les volumes intermédiaires feraient reculer la ligne.
                    is BtEvent.Volume -> if (volumeJob?.isActive == true) it else it.copy(volume = e.level)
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
                if (!silent) say(R.string.error_no_answer)
            }
        }
    }

    fun disconnect() {
        connectJob?.cancel()
        volumeJob?.cancel()
        bt.close()
        _state.update { it.offline() }
    }

    fun useAudioAdapter() {
        if (!audio.isAvailable()) {
            say(R.string.error_no_adapter)
            return
        }
        prefs.edit().putBoolean("audioIr", true).apply()
        refresh()
    }

    private fun say(@StringRes text: Int) = _state.update { it.copy(message = text) }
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
                    if (!bt.send(command)) say(R.string.error_not_sent)
                s.ir != IrSource.NONE && key != null -> if (irBusy.tryLock()) try {
                    irSend(key, IrFrames.TAP_FRAMES)
                } catch (_: Exception) {
                    say(R.string.error_infrared)
                } finally {
                    irBusy.unlock()
                }
                else -> say(R.string.error_needs_bluetooth)
            }
        }
    }

    fun power() = send(BtCommands.power, IrKey.POWER)
    fun mute() = send(BtCommands.mute, IrKey.MUTE)
    fun volumeUp() = volumeStep(1, BtCommands.volumeUp, IrKey.VOL_UP)
    fun volumeDown() = volumeStep(-1, BtCommands.volumeDown, IrKey.VOL_DOWN)

    private fun volumeStep(delta: Int, command: ByteArray, key: IrKey) {
        val s = _state.value
        if (s.link == Link.CONNECTED && s.volume != null) volumeTo(s.volume + delta) else send(command, key)
    }

    /** La barre ne connaît que « plus » et « moins » : on avance cran par cran jusqu'à la cible. */
    fun volumeTo(level: Int) {
        val s = _state.value
        if (s.link != Link.CONNECTED || s.volume == null) return
        volumeTarget = level.coerceIn(0, MAX_VOLUME)
        _state.update { it.copy(volume = volumeTarget, muted = false) }
        if (volumeJob?.isActive == true) return
        volumeJob = viewModelScope.launch {
            var sent: Int = s.volume
            while (sent != volumeTarget) {
                val up = volumeTarget > sent
                if (!bt.send(if (up) BtCommands.volumeUp else BtCommands.volumeDown)) {
                    say(R.string.error_volume)
                    return@launch
                }
                sent += if (up) 1 else -1
                delay(VOLUME_STEP_MS)
            }
        }.also { job ->
            // La barre a le dernier mot sur le volume réel.
            job.invokeOnCompletion { cause ->
                if (cause == null) viewModelScope.launch {
                    delay(300)
                    if (volumeJob?.isActive != true) bt.send(BtCommands.askVolume)
                }
            }
        }
    }

    fun nextSource() = send(BtCommands.nextSource, IrKey.SOURCE)
    fun playPause() = send(BtCommands.playPause, IrKey.PLAY_PAUSE)
    fun next() = send(BtCommands.next, IrKey.NEXT)
    fun previous() = send(BtCommands.previous, IrKey.PREVIOUS)

    /** Le surround et les modes sonores s'excluent : la barre repasse en Standard. */
    fun surround() {
        if (_state.value.link == Link.CONNECTED) _state.update { it.copy(mode = SoundMode.STANDARD, preset = null) }
        send(BtCommands.surround, IrKey.SURROUND)
    }

    fun source(s: Source) = send(BtCommands.source(s), s.ir)
    fun cycleMode() = send(null, IrKey.SOUND_EFFECT)
    fun wooferStep(up: Boolean) = send(null, if (up) IrKey.WOOFER_UP else IrKey.WOOFER_DOWN)

    fun mode(m: SoundMode) {
        _state.update { it.copy(mode = m) }
        push(MODE)
    }

    fun woofer(level: Int) {
        setWoofer(level)
        push(WOOFER)
    }

    private fun setWoofer(level: Int) {
        _state.update { it.copy(woofer = level) }
        prefs.edit().putInt("woofer", level).apply()
    }

    fun eq(values: List<Int>) {
        val before = _state.value.eq
        setEq(values)
        push(*values.indices.filter { values[it] != before[it] }.map { BAND + it }.toIntArray())
    }

    fun eqReset() {
        setEq(List(7) { 0 })
        push(*IntArray(7) { BAND + it })
    }

    fun applyPreset(p: Preset) {
        if (_state.value.link != Link.CONNECTED) return
        _state.update { it.copy(mode = p.mode, preset = p.name) }
        setWoofer(p.woofer)
        setEq(p.eq)
        push(MODE, WOOFER, *IntArray(7) { BAND + it })
    }

    /**
     * Envoi espacé, car la file de commandes de la barre est courte : mode, caisson, puis bandes.
     * Chaque valeur est lue au moment de l'envoi, la dernière demandée l'emporte donc toujours.
     */
    private fun push(vararg keys: Int) {
        if (_state.value.link != Link.CONNECTED) return
        pendingSound += keys.toList()
        if (soundJob?.isActive == true) return
        soundJob = viewModelScope.launch {
            while (pendingSound.isNotEmpty()) {
                val key = pendingSound.first()
                pendingSound -= key
                val s = _state.value
                val command = when (key) {
                    MODE -> s.mode?.let(BtCommands::soundMode) ?: continue
                    WOOFER -> BtCommands.woofer(s.woofer)
                    else -> BtCommands.eq(key - BAND, s.eq[key - BAND])
                }
                if (!bt.send(command)) {
                    pendingSound.clear()
                    say(R.string.error_partial)
                    return@launch
                }
                delay(if (key == MODE) 400L else 120L)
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
        if (idSetJob?.isActive == true) return
        if (_state.value.ir == IrSource.NONE) return startManualIdSet()
        idSetJob = viewModelScope.launch {
            for (n in ARMING_SECONDS downTo 1) {
                step(IdSet.Arming(n))
                delay(1000)
            }
            irBusy.lock()
            try {
                turnOffIfConnected()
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
                say(R.string.error_infrared)
            } finally {
                irBusy.unlock()
            }
        }
    }

    /** Sans infrarouge, l'app éteint la barre si elle le peut, puis guide geste par geste. */
    private fun startManualIdSet() {
        idSetJob = viewModelScope.launch {
            turnOffIfConnected()
            step(IdSet.ManualHold)
        }
    }

    /** Liaison Bluetooth active = barre allumée, alors que l'ID SET exige la veille. */
    private suspend fun turnOffIfConnected() {
        if (_state.value.link != Link.CONNECTED) return
        step(IdSet.TurningOff)
        bt.send(BtCommands.power)
        delay(1500)
        disconnect()
        delay(4500)
    }

    fun idSetNext() = step(if (_state.value.idSet == IdSet.ManualHold) IdSet.ManualPower else IdSet.Confirm)

    fun cancelIdSet() {
        idSetJob?.cancel()
        step(IdSet.Ready)
    }

    fun idSetResult(linked: Boolean) = step(if (linked) IdSet.Linked else IdSet.Failed)
    fun idSetReset() {
        step(IdSet.Ready)
        refresh()
    }

    override fun onCleared() = bt.close()

    private companion object {
        const val MODE = 0
        const val WOOFER = 1
        const val BAND = 2
        const val VOLUME_STEP_MS = 90L
        const val ARMING_SECONDS = 3
    }
}
