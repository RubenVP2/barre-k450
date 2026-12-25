# Barre K450

Télécommande Android libre pour la barre de son Samsung HW-K450, avec la fonction **ID SET** (jumelage du caisson de basses) absente de l'application officielle.

<p>
  <img src="docs/controle.png" width="24%" alt="Onglet Contrôle">
  <img src="docs/presets.png" width="24%" alt="Presets de son">
  <img src="docs/idset.png" width="24%" alt="Onglet ID SET">
</p>

> **État :** l'application n'a pas encore été validée sur une vraie barre. Les commandes viennent de l'analyse du firmware 1006.0 et de l'application officielle. Vos retours sont bienvenus dans les issues.

## Fonctions

- **Presets de son** selon l'écoute (film, dialogues, match, jeux, rap, rock, jazz, podcast, soirée), et vos propres presets.
- **Bluetooth** : marche, volume, source, lecture, modes sonores, niveau du caisson, égaliseur 7 bandes.
- **Infrarouge** (téléphone équipé d'un émetteur) : télécommande et ID SET en une touche.

## ID SET

La K450 n'accepte l'ID SET que par un appui long sur Mute, reçu en infrarouge, barre en veille. En Bluetooth, Mute compte toujours comme un appui court. Il faut donc un téléphone avec émetteur infrarouge, ou la télécommande d'origine. Les adaptateurs infrarouges passifs pour prise casque sont pris en charge à titre expérimental.

## Compiler

Il faut un JDK 17 ou plus et le SDK Android 35.

```sh
./gradlew assembleRelease        # APK
./gradlew testDebugUnitTest      # tests
./gradlew recordRoborazziDebug   # captures d'écran dans app/build/shots
```

### Signature

Sans configuration, l'APK est signé avec la clé de débogage de votre machine. Pour utiliser votre clé, créez `signing.properties` à la racine (ignoré par git) :

```properties
storeFile=/chemin/vers/cle.keystore
storePassword=…
keyAlias=…
keyPassword=…
```

## Protocole

Tout est dans [`Protocol.kt`](app/src/main/java/com/k450/remote/Protocol.kt).

- **Infrarouge** : porteuse 38 kHz, code client `0x0F30`, trame de 36 bits toutes les 108 ms. L'ID SET part à la 42ᵉ trame d'un appui ininterrompu ; l'app en envoie 60.
- **Bluetooth** : SPP, trames `FF groupe longueur commande paramètres`.

En veille, ne simulez pas d'appui long sur d'autres touches : sur cette famille de barres, certains réinitialisent l'appareil.

## Remerciements

- [samsung-hw-h600-firmware](https://github.com/phystechalbert/samsung-hw-h600-firmware), analyse d'un modèle voisin
- [Flipper-IRDB](https://github.com/Lucaslhm/Flipper-IRDB), capture infrarouge de référence

## Licence

[MIT](LICENSE). Projet indépendant, sans lien avec Samsung. Samsung est une marque de son propriétaire.
