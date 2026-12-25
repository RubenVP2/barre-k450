package com.k450.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolTest {
    private fun hex(b: ByteArray) = b.joinToString(" ") { "%02X".format(it) }

    /** Décodeur IR avec les fenêtres de tolérance relevées dans le firmware MICOM. */
    private fun decode(p: IntArray, at: Int = 0): Pair<Int, Int> {
        var i = at
        fun interval() = (p[i] + p[i + 1]).also { i += 2 }
        fun bits(n: Int): Int = (0 until n).fold(0) { acc, k ->
            when (interval()) {
                in 800..1200 -> acc
                in 1800..2200 -> acc or (1 shl k)
                else -> error("bit hors tolérance")
            }
        }
        assertTrue(interval() in 8601..9401)
        val customer = bits(16)
        assertTrue(interval() in 4600..5401)
        bits(4)
        val code = bits(8)
        assertEquals(0xFF, code xor bits(8))
        return customer to code
    }

    @Test fun `chaque touche se decode comme dans le firmware`() {
        IrKey.entries.forEach { assertEquals(0x0F30 to it.code, decode(IrFrames.frame(it))) }
    }

    /** Trame Mute réelle (AH59-02692H, Flipper-IRDB). */
    @Test fun `mute correspond a une capture reelle`() {
        val captured = MUTE_CAPTURE.trim().split(Regex("\\s+")).map { it.toInt() }
        val ours = IrFrames.frame(IrKey.MUTE)
        ours.indices.forEach { assertEquals("impulsion $it", ours[it].toFloat(), captured[it].toFloat(), 100f) }
    }

    @Test fun `le maintien respecte le firmware et la limite Android`() {
        val batches = IrFrames.batches(IrKey.MUTE, IrFrames.HOLD_FRAMES)
        assertTrue("limite Android de 2 s", batches.all { it.sum() < 2_000_000 })
        assertTrue(batches.all { it.size % 2 == 0 && it.all { us -> us > 0 } })
        val frames = batches.sumOf { it.size / 78 }
        assertEquals(IrFrames.HOLD_FRAMES, frames)
        assertTrue("déclenche (42) sans relancer (79)", frames in 46..75)
        batches.forEach { b -> (0 until b.size / 78).forEach { assertEquals(0x71, decode(b, it * 78).second) } }
        // La barre relâche la touche après 160 ms de silence.
        assertTrue(batches.all { b -> b.filterIndexed { i, _ -> i % 78 == 77 }.max() < 60_000 })
    }

    @Test fun `signal audio en opposition de phase`() {
        val pcm = AudioIr.pcm(intArrayOf(4500, 4500, 500, 500))
        assertEquals(480 * 2, pcm.size)
        assertTrue((0 until 216).any { pcm[2 * it] > 20_000 })
        assertTrue((0 until 480).all { pcm[2 * it] + pcm[2 * it + 1] == 0 })
        assertTrue((216 until 432).all { pcm[2 * it] == 0.toShort() })
    }

    @Test fun `commandes bluetooth`() {
        assertEquals("FF 0B 02 74 00", hex(BtCommands.mute))
        assertEquals("FF 0B 02 20 01", hex(BtCommands.power))
        assertEquals("FF 0B 03 7F 01 01", hex(BtCommands.volumeUp))
        assertEquals("FF 0B 02 67 13", hex(BtCommands.source(Source.AUX)))
        assertEquals("FF 0A 04 DA 24 01 F4", hex(BtCommands.woofer(-12)))
        assertEquals("FF 0A 04 DA 24 01 06", hex(BtCommands.woofer(6)))
        assertEquals("FF 0A 04 73 01 06 00", hex(BtCommands.eq(6, -6)))
        assertEquals("FF 0A 04 DA 25 01 01", hex(BtCommands.soundMode(SoundMode.NIGHT)))
    }

    @Test fun `lecture des etats fragmentes et bruites`() {
        fun b(vararg v: Int) = v.map { it.toByte() }.toByteArray()
        val p = BtParser()
        assertTrue(p.feed(b(0x00, 0x12, 0xFF, 0x0B, 0x04, 0x7F)).isEmpty())
        assertEquals(listOf(BtEvent.Volume(12)), p.feed(b(0x00, 12, 80)))
        assertEquals(
            listOf(BtEvent.Mute(true), BtEvent.SourceChanged(Source.HDMI), BtEvent.PoweredOff),
            p.feed(b(0xFF, 0x0B, 0x03, 0x74, 0, 1, 0xFF, 0x0B, 0x02, 0x67, 4, 0xFF, 0x08, 0x02, 0x01, 0)),
        )
        assertEquals(listOf(BtEvent.Volume(5)), p.feed(b(0xFF, 0xFF, 0x0B, 0x04, 0x7F, 0, 5, 80)))
    }

    private companion object {
        @Suppress("MaxLineLength")
        const val MUTE_CAPTURE = "4501 4435 517 504 486 510 490 505 485 510 490 1475 516 1475 516 506 484 511 489 1476 515 1476 515 1476 515 1477 514 507 483 512 488 507 483 513 487 4451 511 510 490 479 511 484 516 506 484 1481 510 511 489 506 484 511 489 1476 515 1476 515 1477 514 507 483 512 488 1477 514 1477 514 1478 513 508 482 513 487 508 482 1484 517"
    }
}
