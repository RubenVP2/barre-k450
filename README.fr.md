<h1 align="center">Barre K450</h1>

<p align="center">
  Une télécommande Android libre pour la barre de son Samsung HW-K450, avec l'<b>ID SET</b> (jumelage du caisson) qui manque à l'application officielle.<br>
  <a href="README.md">Read in English</a>
</p>

<p align="center">
  <a href="https://github.com/RubenVP2/barre-k450/releases/latest"><img src="https://img.shields.io/github/v/release/RubenVP2/barre-k450?label=t%C3%A9l%C3%A9charger&color=B8274A" alt="Dernière version"></a>
  <a href="https://github.com/RubenVP2/barre-k450/actions/workflows/ci.yml"><img src="https://github.com/RubenVP2/barre-k450/actions/workflows/ci.yml/badge.svg" alt="État des tests"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/licence-MIT-3D0A20" alt="Licence MIT"></a>
</p>

<p align="center">
  <img src="docs/fr/home.png" width="30%" alt="Accueil : le volume occupe l'écran, l'ID SET est juste en dessous">
  <img src="docs/fr/sound.png" width="30%" alt="Presets de son et égaliseur">
  <img src="docs/fr/idset.png" width="30%" alt="Lancement de l'ID SET">
</p>

## Ce qu'elle fait

- **Un volume immanquable** : touchez le haut pour monter, le bas pour baisser, ou glissez la ligne.
- **Des presets de son** pour les films, les dialogues, le sport, les jeux, la musique, et les vôtres.
- **Tout le reste** : sources, lecture, modes sonores, niveau du caisson, égaliseur 7 bandes.
- **L'ID SET** : rejumelle le caisson sans fil quand sa LED clignote vite en bleu.
- **Rien sur vous** : ni publicité, ni compte, ni autorisation d'accès à Internet.

En français et en anglais, selon la langue du téléphone.

## Installer

Il faut Android 8 ou plus.

1. Téléchargez `Barre-K450.apk` depuis la [dernière version](https://github.com/RubenVP2/barre-k450/releases/latest) et ouvrez-le sur le téléphone. Android demandera d'autoriser l'installation.
2. Allumez la barre, choisissez la source **BT**, puis associez-la dans les réglages Bluetooth du téléphone.
3. Ouvrez l'application. Elle se connecte seule ; sinon, touchez le haut de l'écran pour choisir la barre.

Pour recevoir les mises à jour, ajoutez l'adresse de ce dépôt à [Obtainium](https://github.com/ImranR98/Obtainium).

## Barres compatibles

| Modèle | État |
|---|---|
| HW-K450 | Fonctionne en Bluetooth, testé sur une vraie barre |
| Autres barres Samsung | Non testées. [Dites-nous ce que ça donne](https://github.com/RubenVP2/barre-k450/issues/new?template=compatibility.yml) |

## À propos de l'ID SET

La K450 n'accepte l'ID SET que par un appui long sur Muet, reçu **en infrarouge**, barre en veille. En Bluetooth, Muet compte toujours comme un appui court.

| Votre téléphone | Ce qui se passe |
|---|---|
| Sans infrarouge (la plupart) | L'app éteint la barre, puis vous guide avec la télécommande Samsung |
| Avec émetteur infrarouge intégré | Une touche suffit. Conçu d'après le firmware, **pas encore confirmé sur une vraie barre** |
| Adaptateur infrarouge passif sur prise casque ou USB-C | Expérimental |

Si votre téléphone a l'infrarouge, votre retour serait précieux.

## Contribuer

Problèmes, autres modèles et traductions sont bienvenus : voir [CONTRIBUTING.md](CONTRIBUTING.md) (en anglais, mais écrivez en français si vous préférez). Les commandes Bluetooth et infrarouges sont décrites dans [docs/PROTOCOL.md](docs/PROTOCOL.md).

## Remerciements et licence

- [samsung-hw-h600-firmware](https://github.com/phystechalbert/samsung-hw-h600-firmware), analyse d'un modèle voisin
- [Flipper-IRDB](https://github.com/Lucaslhm/Flipper-IRDB), captures infrarouges de référence
- Polices [Anybody](https://github.com/Etcetera-Type-Co/Anybody) et [Hanken Grotesk](https://github.com/marcologous/hanken-grotesk), sous [licence SIL Open Font 1.1](app/src/main/assets/licences)

Le code est sous [licence MIT](LICENSE). Projet indépendant, sans lien avec Samsung. Samsung est une marque de son propriétaire.
