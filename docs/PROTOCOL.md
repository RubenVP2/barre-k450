# HW-K450 protocol

Taken from the official firmware (HMS-K450WWM-1006.0) and Samsung's Android app. The code is in [`Protocol.kt`](../app/src/main/java/com/k450/remote/Protocol.kt).

## Bluetooth

Classic Bluetooth, serial port profile (SPP). If the service lookup fails, the app tries RFCOMM channels 1 and 2.

Each frame is `FF group length command parameters…`, where the length covers the command and its parameters. Values are in hexadecimal.

| Action | Frame |
|---|---|
| App opened / closed | `FF 08 02 01 01` / `FF 08 02 01 00` |
| Power | `FF 0B 02 20 01` |
| Mute (always a short press) | `FF 0B 02 74 00` |
| Volume up / down | `FF 0B 03 7F 01 01` / `FF 0B 03 7F 01 00` |
| Read volume, mute, source | `FF 0B 02 7F 00`, `FF 0B 03 74 10 00`, `FF 0B 03 67 A0 00` |
| Select a source | `FF 0B 02 67 xx`: optical `01`, USB `03`, HDMI `04`, Bluetooth `06`, TV `07`, AUX `13` |
| Play or pause, next, previous | `FF 0B 02 04 00`, `FF 0B 02 05 00`, `FF 0B 02 06 00` |
| Sound mode | `FF 0A 03 DA 20 xx`: standard `10`, music `11`, clear voice `12`, movie `13`, sports `14` |
| Night mode | `FF 0A 04 DA 25 01 01` |
| Toggle surround | `FF 0A 03 DA 30 00` |
| Subwoofer level | `FF 0A 04 DA 24 01 xx`: signed byte, -6 to +6, or -12 for off |
| Equalizer band | `FF 0A 04 73 01 band gain`: band 0 to 6, gain 0 to 12 (6 is flat) |
| Reset the equalizer | `FF 0A 02 73 03` |

Equalizer bands: 150, 300, 600 Hz, 1.2, 2.5, 5 and 10 kHz.

Good to know:

- Volume goes from 0 to 50, and there is no command to set it directly: only up and down.
- The soundbar doesn't report its sound mode, subwoofer level or equalizer.
- Its command queue is short. The app leaves 400 ms after a sound mode and 120 ms after other settings.

### How sound settings add up

Read from the firmware tables, not measured:

- Each equalizer band is a narrow bell (Q = 3) with 1 dB per step. Raising neighbouring bands creates bumps rather than a smooth curve.
- Some sound modes have their own equalizer in a separate filter bank, so its effect most likely adds to yours:

| Mode | Built-in correction |
|---|---|
| Music | +3 dB at 2 kHz |
| Clear voice | Cuts below 180 Hz and above 10 kHz |
| Movie | +2.5 dB at 200 Hz, +2 dB above 12 kHz |
| Standard, Sports, Night | None found (Sports and Night turn on processing we haven't identified) |

- Changing the sound mode turns surround off, and turning surround on switches the mode back to Standard.

This is why the app's presets make small corrections and leave bass to the subwoofer level.

## Infrared

38 kHz carrier, 36-bit frames, least significant bit first, one frame every 108 ms.

| Part | Timing or value |
|---|---|
| Start | 4500 µs on, 4500 µs off |
| Customer code | 16 bits, `0x0F30` |
| Separator | 500 µs on, 4500 µs off |
| Zeros | 4 bits |
| Key, then its complement | 8 + 8 bits |
| End | 500 µs on |

A bit is 500 µs on, followed by 500 µs off for 0 or 1500 µs off for 1. Key codes are listed in `IrKey`.

## ID SET

With the soundbar in standby, hold Mute (`0x71`) over infrared. The firmware triggers ID SET on the 42nd uninterrupted frame, then again around the 79th; the app sends 60. The soundbar then has to be turned on while the subwoofer LED is blinking.

There is no Bluetooth equivalent: the firmware treats the Bluetooth Mute command as a short press only.

> [!WARNING]
> In standby, holding other keys such as Play (`0x8A`) or Stop (`0x8D`) can reset soundbars of this family.
