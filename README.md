<h1 align="center">Barre K450</h1>

<p align="center">
  A free Android remote for the Samsung HW-K450 soundbar, with the <b>ID SET</b> subwoofer pairing the official app lacks.<br>
  <a href="README.fr.md">Lire en français</a>
</p>

<p align="center">
  <a href="https://github.com/RubenVP2/barre-k450/releases/latest"><img src="https://img.shields.io/github/v/release/RubenVP2/barre-k450?label=download&color=B8274A" alt="Latest release"></a>
  <a href="https://github.com/RubenVP2/barre-k450/actions/workflows/ci.yml"><img src="https://github.com/RubenVP2/barre-k450/actions/workflows/ci.yml/badge.svg" alt="CI status"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-3D0A20" alt="MIT license"></a>
</p>

<p align="center">
  <img src="docs/en/home.png" width="30%" alt="Home: the volume fills the screen, with ID SET right below">
  <img src="docs/en/sound.png" width="30%" alt="Sound presets and the equalizer">
  <img src="docs/en/idset.png" width="30%" alt="Starting ID SET">
</p>

## What it does

- **Volume you can't miss**: tap the top to go up, the bottom to go down, or drag the line.
- **Sound presets** for movies, dialogue, sports, games, music and more. Save your own too.
- **Everything else**: sources, playback, sound modes, subwoofer level, 7-band equalizer.
- **ID SET**: pairs the wireless subwoofer again when its LED blinks fast in blue.
- **Private**: no ads, no account, and no Internet permission.

In English and French, following your phone's language.

## Install

You need Android 8 or later.

1. Download `Barre-K450.apk` from the [latest release](https://github.com/RubenVP2/barre-k450/releases/latest) and open it on your phone. Android will ask you to allow the installation.
2. Turn the soundbar on, select its **BT** source, and pair it in your phone's Bluetooth settings.
3. Open the app. It connects on its own; otherwise tap the top of the screen to pick the soundbar.

To get updates, add this repository's address to [Obtainium](https://github.com/ImranR98/Obtainium).

## Which soundbars work

| Model | Status |
|---|---|
| HW-K450 | Works over Bluetooth, tested on a real unit |
| Other Samsung soundbars | Not tested. [Tell us how it goes](https://github.com/RubenVP2/barre-k450/issues/new?template=compatibility.yml) |

## About ID SET

The K450 only accepts ID SET as a long press on Mute, received **over infrared**, while in standby. Over Bluetooth, Mute always counts as a short press.

| Your phone | What happens |
|---|---|
| No infrared (most phones) | The app turns the soundbar off, then guides you through it with the Samsung remote |
| Built-in infrared emitter | One tap does it all. Built from the firmware, **not yet confirmed on a real soundbar** |
| Passive infrared adapter on the headphone jack or USB-C | Experimental |

If you have a phone with infrared, your feedback would really help.

## Contributing

Bug reports, other models and translations are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md). The Bluetooth and infrared commands are documented in [docs/PROTOCOL.md](docs/PROTOCOL.md).

## Credits and license

- [samsung-hw-h600-firmware](https://github.com/phystechalbert/samsung-hw-h600-firmware), an analysis of a sibling model
- [Flipper-IRDB](https://github.com/Lucaslhm/Flipper-IRDB), reference infrared captures
- [Anybody](https://github.com/Etcetera-Type-Co/Anybody) and [Hanken Grotesk](https://github.com/marcologous/hanken-grotesk) fonts, [SIL Open Font License 1.1](app/src/main/assets/licences)

The code is under the [MIT license](LICENSE). Independent project, not affiliated with Samsung. Samsung is a trademark of its owner.
