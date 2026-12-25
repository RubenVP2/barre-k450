package com.k450.remote

import android.content.Context
import android.hardware.ConsumerIrManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

interface IrEmitter {
    fun isAvailable(): Boolean
    suspend fun send(key: IrKey, frames: Int, onProgress: (Float) -> Unit = {})
}

/** Émetteur infrarouge intégré (Xiaomi, Redmi, Poco, certains Huawei/Honor…). */
class BuiltInIr(context: Context) : IrEmitter {
    private val ir = context.getSystemService(ConsumerIrManager::class.java)

    override fun isAvailable() = ir?.hasIrEmitter() == true

    override suspend fun send(key: IrKey, frames: Int, onProgress: (Float) -> Unit) =
        withContext(Dispatchers.IO) {
            val manager = checkNotNull(ir) { "Pas d'émetteur infrarouge" }
            val batches = IrFrames.batches(key, frames)
            batches.forEachIndexed { i, pattern ->
                val start = SystemClock.elapsedRealtime()
                manager.transmit(IrFrames.CARRIER_HZ, pattern)
                // Certains téléphones rendent la main avant la fin de l'émission.
                val left = pattern.sum() / 1000 - (SystemClock.elapsedRealtime() - start)
                if (left > 0) delay(left)
                onProgress((i + 1f) / batches.size)
            }
        }
}

/**
 * Petit adaptateur infrarouge passif sur prise casque : deux LED tête-bêche entre les canaux
 * gauche et droit. Un signal de 19 kHz en opposition de phase produit une porteuse de 38 kHz.
 */
class AudioIr(context: Context) : IrEmitter {
    private val audio = context.getSystemService(AudioManager::class.java)

    private fun wiredOutput() = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull {
        it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_USB_DEVICE
    }

    override fun isAvailable() = wiredOutput() != null

    override suspend fun send(key: IrKey, frames: Int, onProgress: (Float) -> Unit) =
        withContext(Dispatchers.IO) {
            val device = checkNotNull(wiredOutput()) { "Adaptateur infrarouge débranché" }
            val pcm = pcm(IrFrames.batch(key, frames))
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
                )
                .setAudioFormat(
                    AudioFormat.Builder().setSampleRate(RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(pcm.size * 2)
                .build()
            val stream = AudioManager.STREAM_MUSIC
            val previousVolume = audio.getStreamVolume(stream)
            try {
                track.preferredDevice = device
                track.write(pcm, 0, pcm.size)
                audio.setStreamVolume(stream, audio.getStreamMaxVolume(stream), 0)
                track.play()
                val totalMs = pcm.size / 2 * 1000L / RATE + 150
                val start = SystemClock.elapsedRealtime()
                while (true) {
                    val elapsed = SystemClock.elapsedRealtime() - start
                    if (elapsed >= totalMs) break
                    onProgress(elapsed.toFloat() / totalMs)
                    delay(100)
                }
                onProgress(1f)
            } finally {
                track.release()
                audio.setStreamVolume(stream, previousVolume, 0)
            }
        }

    companion object {
        const val RATE = 48_000

        fun pcm(pattern: IntArray): ShortArray {
            val total = (pattern.sumOf { it.toLong() } * RATE / 1_000_000).toInt()
            val out = ShortArray(total * 2)
            var edgeUs = 0L
            var from = 0
            pattern.forEachIndexed { i, us ->
                edgeUs += us
                val to = minOf((edgeUs * RATE / 1_000_000).toInt(), total)
                if (i % 2 == 0) for (n in from until to) {
                    val s = (sin(2 * PI * 19_000 * n / RATE) * Short.MAX_VALUE).toInt()
                    out[2 * n] = s.toShort()
                    out[2 * n + 1] = (-s).toShort()
                }
                from = to
            }
            return out
        }
    }
}
