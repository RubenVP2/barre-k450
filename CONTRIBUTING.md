# Contributing

Thanks for helping! Issues and pull requests are welcome in English or French.

## The most useful contributions

- **Try it on your soundbar** and [report the result](https://github.com/RubenVP2/barre-k450/issues/new?template=compatibility.yml), especially with a phone that has an infrared emitter.
- **Translate it**: copy `app/src/main/res/values/strings.xml` to `values-<language>/strings.xml` and translate the text. Android picks the language automatically.
- **Improve the presets** in [`Preset.kt`](app/src/main/java/com/k450/remote/Preset.kt). Say what you listened to and what changed.

## Build

You need JDK 17 or later and the Android SDK 35.

```sh
./gradlew assembleRelease                  # APK
./gradlew testDebugUnitTest lintDebug      # tests and checks
./gradlew recordRoborazziDebug             # screenshots in app/build/shots
```

Tests run without a phone or a soundbar. If you change a screen, look at the screenshots too.

## Where things are

| File | Role |
|---|---|
| `Protocol.kt` | Infrared frames and Bluetooth commands ([explained here](docs/PROTOCOL.md)) |
| `BtClient.kt`, `IrEmitter.kt` | Sending |
| `RemoteViewModel.kt` | State, command pacing and the ID SET sequence |
| `Preset.kt` | Built-in and saved presets |
| `Ui.kt`, `Panels.kt`, `IdSetScreen.kt`, `Theme.kt` | Screens |

Comments and test names are in French; either language is fine for new ones.

> [!WARNING]
> Never add a long press other than Mute in standby. On this family of soundbars, holding Play or Stop can reset the unit.

## Releasing (maintainer)

Without setup, APKs are signed with your machine's debug key. To use your own key, create `signing.properties` at the root (ignored by git):

```properties
storeFile=/path/to/key.keystore
storePassword=…
keyAlias=…
keyPassword=…
```

Every release must use the **same key**, or phones will refuse the update.

To publish, bump `versionCode` and `versionName`, update the changelog, merge, then push a matching tag (`v2.1`). GitHub Actions builds, signs and publishes the APK if these repository secrets exist: `KEYSTORE_BASE64` (output of `base64 -w0 key.keystore`), `STORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Without them, attach `Barre-K450.apk` to the release by hand.
