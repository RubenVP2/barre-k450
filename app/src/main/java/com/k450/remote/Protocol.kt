package com.k450.remote

import androidx.annotation.StringRes

/**
 * Trames infrarouges de la télécommande Samsung (code client 0x0F30, 36 bits).
 * Les codes proviennent de la table IR du firmware officiel HMS-K450WWM-1006.0 (0x1EF22).
 *
 * Attention : en veille, le MAINTIEN de 0x8A (lecture) ou 0x8D (stop) peut réinitialiser
 * les barres de cette famille. Seul Mute doit être émis en maintien.
 */
enum class IrKey(val code: Int) {
    POWER(0x70), MUTE(0x71), SOURCE(0x75), VOL_UP(0x77), VOL_DOWN(0x78),
    SOUND_EFFECT(0x7B), SURROUND(0x81), WOOFER_UP(0x82), WOOFER_DOWN(0x83),
    PLAY_PAUSE(0x8A), PREVIOUS(0x8B), NEXT(0x8C),
    SRC_TV(0x91), SRC_DIN(0x93), SRC_AUX(0x94), SRC_USB(0x95), SRC_BT(0x96),
}

object IrFrames {
    const val CARRIER_HZ = 38_000
    private const val CUSTOMER = 0x0F30
    private const val LEAD = 4500
    private const val MARK = 500
    private const val ONE = 1500
    private const val PERIOD_US = 108_000

    /** Silence en fin de lot : court, pour absorber la latence d'Android entre deux lots. */
    private const val BATCH_TAIL_US = 25_000

    /** 1 à 3 trames sont lues comme un seul appui. */
    const val TAP_FRAMES = 2

    /**
     * Le firmware déclenche ID SET à la 42e trame d'un appui ininterrompu, puis de nouveau
     * vers la 79e. 60 laisse de la marge sans jamais relancer la fonction.
     */
    const val HOLD_FRAMES = 60

    /** ConsumerIrManager refuse les motifs de plus de 2 s : on découpe le maintien. */
    const val FRAMES_PER_BATCH = 10

    /** Durées alternées émission/silence (µs) pour une trame, sans le silence final. */
    fun frame(key: IrKey): IntArray {
        val out = ArrayList<Int>(77)
        fun bits(value: Int, count: Int) = repeat(count) { i ->
            out += MARK
            out += if ((value shr i) and 1 == 1) ONE else MARK
        }
        out += LEAD; out += LEAD
        bits(CUSTOMER, 16)
        out += MARK; out += LEAD
        bits(0, 4)
        bits(key.code, 8)
        bits(key.code.inv() and 0xFF, 8)
        out += MARK
        return out.toIntArray()
    }

    fun batch(key: IrKey, frames: Int): IntArray {
        val one = frame(key)
        val gap = PERIOD_US - one.sum()
        val out = ArrayList<Int>((one.size + 1) * frames)
        repeat(frames) { i ->
            one.forEach { out += it }
            out += if (i == frames - 1) BATCH_TAIL_US else gap
        }
        return out.toIntArray()
    }

    fun batches(key: IrKey, frames: Int): List<IntArray> =
        (0 until frames step FRAMES_PER_BATCH).map { batch(key, minOf(FRAMES_PER_BATCH, frames - it)) }
}

enum class Source(@StringRes val label: Int, val btCode: Int, val ir: IrKey?) {
    DIN(R.string.source_optical, 0x01, IrKey.SRC_DIN),
    HDMI(R.string.source_hdmi, 0x04, null),
    BT(R.string.source_bluetooth, 0x06, IrKey.SRC_BT),
    TV(R.string.source_tv, 0x07, IrKey.SRC_TV),
    AUX(R.string.source_aux, 0x13, IrKey.SRC_AUX),
    USB(R.string.source_usb, 0x03, IrKey.SRC_USB);

    companion object {
        fun fromBt(code: Int): Source? = when (code) {
            0x00 -> AUX
            0x0A -> DIN
            0x40 -> BT
            else -> entries.firstOrNull { it.btCode == code }
        }
    }
}

enum class SoundMode(@StringRes val label: Int) {
    STANDARD(R.string.mode_standard), MUSIC(R.string.mode_music), VOICE(R.string.mode_voice),
    SPORTS(R.string.mode_sports), MOVIE(R.string.mode_movie), NIGHT(R.string.mode_night),
}

/** Commandes Bluetooth SPP : FF, groupe, longueur, commande, paramètres. */
object BtCommands {
    private fun cmd(group: Int, vararg body: Int): ByteArray =
        (intArrayOf(0xFF, group, body.size) + body).map { it.toByte() }.toByteArray()

    val appStart = cmd(0x08, 0x01, 0x01)
    val appEnd = cmd(0x08, 0x01, 0x00)
    val power = cmd(0x0B, 0x20, 0x01)
    val mute = cmd(0x0B, 0x74, 0x00)
    val volumeUp = cmd(0x0B, 0x7F, 0x01, 0x01)
    val volumeDown = cmd(0x0B, 0x7F, 0x01, 0x00)
    val playPause = cmd(0x0B, 0x04, 0x00)
    val next = cmd(0x0B, 0x05, 0x00)
    val previous = cmd(0x0B, 0x06, 0x00)
    val nextSource = cmd(0x0B, 0x67, 0x90, 0x00)
    val surround = cmd(0x0A, 0xDA, 0x30, 0x00)
    val eqReset = cmd(0x0A, 0x73, 0x03)

    val askVolume = cmd(0x0B, 0x7F, 0x00)
    val askMute = cmd(0x0B, 0x74, 0x10, 0x00)
    val askSource = cmd(0x0B, 0x67, 0xA0, 0x00)

    fun source(s: Source) = cmd(0x0B, 0x67, s.btCode)

    fun soundMode(m: SoundMode) = when (m) {
        SoundMode.STANDARD -> cmd(0x0A, 0xDA, 0x20, 0x10)
        SoundMode.MUSIC -> cmd(0x0A, 0xDA, 0x20, 0x11)
        SoundMode.VOICE -> cmd(0x0A, 0xDA, 0x20, 0x12)
        SoundMode.MOVIE -> cmd(0x0A, 0xDA, 0x20, 0x13)
        SoundMode.SPORTS -> cmd(0x0A, 0xDA, 0x20, 0x14)
        SoundMode.NIGHT -> cmd(0x0A, 0xDA, 0x25, 0x01, 0x01)
    }

    /** Niveau du caisson : -12 (coupé) ou -6..+6. */
    fun woofer(level: Int): ByteArray {
        require(level == -12 || level in -6..6)
        return cmd(0x0A, 0xDA, 0x24, 0x01, level and 0xFF)
    }

    /** Égaliseur : bande 0..6, gain -6..+6. */
    fun eq(band: Int, gain: Int): ByteArray {
        require(band in 0..6 && gain in -6..6)
        return cmd(0x0A, 0x73, 0x01, band, gain + 6)
    }
}

sealed interface BtEvent {
    data class Volume(val level: Int) : BtEvent
    data class Mute(val on: Boolean) : BtEvent
    data class SourceChanged(val source: Source) : BtEvent
    data object PoweredOff : BtEvent
}

/** Découpe le flux SPP en trames et n'en garde que les états utiles. */
class BtParser {
    private val buf = ArrayDeque<Int>()

    fun feed(data: ByteArray, count: Int = data.size): List<BtEvent> {
        for (i in 0 until count) buf += data[i].toInt() and 0xFF
        val events = mutableListOf<BtEvent>()
        while (true) {
            while (buf.isNotEmpty() && buf.first() != 0xFF) buf.removeFirst()
            if (buf.size < 3) return events
            val group = buf[1]
            val len = buf[2]
            if (group !in 0x06..0x0D || len == 0) {
                buf.removeFirst()
                continue
            }
            if (buf.size < 3 + len) return events
            repeat(3) { buf.removeFirst() }
            decode(group, List(len) { buf.removeFirst() })?.let { events += it }
        }
    }

    private fun decode(group: Int, b: List<Int>): BtEvent? = when {
        group == 0x0B && b[0] == 0x7F && b.size >= 3 -> BtEvent.Volume(b[2])
        group == 0x0B && b[0] == 0x74 && b.size >= 3 -> BtEvent.Mute(b[2] == 1)
        group == 0x0B && b[0] == 0x67 && b.size >= 2 -> Source.fromBt(b[1])?.let { BtEvent.SourceChanged(it) }
        group == 0x08 && b[0] == 0x01 && b.size >= 2 && b[1] == 0 -> BtEvent.PoweredOff
        else -> null
    }
}
