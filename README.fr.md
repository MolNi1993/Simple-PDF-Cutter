<p align="center">
  <img src="docs/icon.png" width="112" alt="Icône de l'application PDF Cutter">
</p>

<h1 align="center">Simple PDF Cutter</h1>

<p align="center">
  <b>Transforme les doubles pages d'un livre numérisé en un PDF propre, page par page – hors ligne et sans perte.</b><br>
  Détection de la reliure · Sans perte · Traitement par lots · 11 langues
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 11+" src="https://img.shields.io/badge/Android-11%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 3.0" src="https://img.shields.io/badge/Version-3.0-success"></a>
  <img alt="Aucune autorisation Internet" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <b>Français</b> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Quand un livre est numérisé deux pages à la fois, chaque page du PDF montre une double page entière.
PDF Cutter trouve la reliure de chaque double page et la coupe en deux pages séparées. La couverture et
les autres pages en portrait restent telles quelles. Les numérisations ne sont pas recompressées : la
qualité reste exactement la même.

**Téléchargement :** l'APK se trouve sur la [page des versions](../../releases/latest). Android 11 ou plus récent requis.

## Captures d'écran

<p align="center">
  <img src="docs/screenshots/fr/1_main.png" width="260" alt="Écran principal avec progression">
  <img src="docs/screenshots/fr/2_settings.png" width="260" alt="Paramètres">
  <img src="docs/screenshots/fr/3_language.png" width="260" alt="Choix de la langue au premier démarrage">
</p>

## Fonctions

- **Détection automatique des doubles pages :** les pages en paysage sont des doubles pages, les pages
  en portrait restent simples. On peut aussi couper toutes les pages.
- **Détection de la reliure :** l'application cherche la ligne de pli, l'ombre du pli et la bande sans
  texte au milieu de la page, et apprend où se trouve habituellement la reliure dans le document. Elle
  n'a pas besoin d'être exactement au milieu. Sinon, coupe exactement au milieu.
- **Sans perte :** chaque moitié est une nouvelle page avec le même contenu et une autre zone visible.
  Chaque image n'est stockée qu'une fois, le fichier grossit à peine. La rotation des pages
  (0°/90°/180°/270°) est prise en compte.
- Les signets et les métadonnées sont conservés. Les PDF protégés par un mot de passe de droits sont
  enregistrés sans protection ; ceux qui exigent un mot de passe à l'ouverture sont ignorés avec un message.
- **Aperçu et correction :** l'icône en forme d'œil affiche toutes les pages avec la ligne de coupe
  prévue. Touchez une page pour activer ou désactiver la coupe ou pour déplacer la coupe.
- **Autres options :** sens de lecture de droite à gauche, listes de pages « ne jamais couper » et
  « toujours couper » (`1-2, 58`, `40-`, `-3`, `last`), rognage des bords sombres du scanner,
  suppression des pages vides, chevauchement à la reliure.

## Choisir les fichiers

- Un fichier, plusieurs fichiers, un dossier entier (avec ou sans sous-dossiers) ou une liste Markdown de chemins.
- Chaque nouvelle sélection **s'ajoute** à la liste ; les doublons n'apparaissent qu'une fois. La liste
  est conservée après un redémarrage.
- Les PDF peuvent aussi être envoyés depuis d'autres applications via « Partager » ou « Ouvrir avec ».

## Sortie

- Choisissez un dossier de sortie permanent ou enregistrez chaque nouveau fichier à côté de sa source.
- Nom du fichier : nom d'origine + suffixe (par défaut `_einseitig`, modifiable). Les fichiers existants
  ne sont jamais écrasés ; le nouveau fichier reçoit « (2) », « (3) », etc.

## Progression et arrière-plan

- Barre de progression avec **pourcentage, temps écoulé et temps restant estimé**. L'estimation est
  lissée et ne saute pas lorsque les fichiers ont des tailles différentes.
- Le traitement continue comme service de premier plan, écran éteint ou dans d'autres applications
  (dans la limite de 6 heures d'Android pour ces services). La notification affiche la progression et
  propose un bouton Arrêter.
- **Tâches interrompues :** si Android ferme l'application en pleine tâche, le démarrage suivant propose
  **Reprendre**. Les fichiers terminés sont ignorés et un fichier de sortie à moitié écrit est supprimé.
- **Réinitialiser** vide la liste, les résultats et les corrections. **Quitter** ferme complètement
  l'application après avoir arrêté proprement une tâche en cours.

## Langue

Au premier démarrage, un écran de choix de la langue s'affiche (l'anglais est présélectionné). Ensuite,
la langue se change dans **Paramètres → Langue** (la liste est repliée). Disponibles : anglais, allemand,
chinois (mandarin, simplifié), hindi, espagnol, français, arabe (standard moderne), bengali, portugais,
russe et ourdou. L'arabe et l'ourdou s'affichent de droite à gauche.

## Journal de débogage

Chaque démarrage écrit son propre fichier texte (menu ⋮ → Journaux de débogage : afficher, enregistrer,
partager, supprimer). La journalisation est active pendant les 24 premières heures après l'installation,
puis seulement pendant la première minute après chaque démarrage. Dans les **Paramètres**, vous pouvez
l'activer immédiatement, fixer le nombre de minutes après chaque démarrage ou journaliser en permanence.
Les plantages sont toujours journalisés. Le journal reste sur l'appareil tant que vous ne le partagez pas.

## Confidentialité

L'application n'a **aucune autorisation Internet**. Toutes les bibliothèques sont dans l'APK et rien ne
quitte l'appareil.

## Compilation

Prérequis : JDK 17 ou plus récent, Android SDK 35 avec Build-Tools 35.0.0. Indiquez `sdk.dir=…` dans
`local.properties` (Android Studio le fait automatiquement).

```
./gradlew assembleGithubRelease     # app/build/outputs/apk/github/release/
./gradlew testGithubDebugUnitTest   # tests unitaires
```

Pour signer, créez `signing/release-signing.properties` avec `storeFile`, `storePassword`, `keyAlias`
et `keyPassword` (PKCS12), ou définissez les variables d'environnement `PDFCUTTER_KEYSTORE`,
`PDFCUTTER_STORE_PASS`, `PDFCUTTER_KEY_ALIAS` et `PDFCUTTER_KEY_PASS`. Sans elles, l'APK de version
n'est pas signé.

## Logiciels tiers

PDFBox-Android 2.0.27.0 (Apache License 2.0) avec Bouncy Castle 1.72 (licence Bouncy Castle), AndroidX,
Jetpack Compose et Kotlin (Apache License 2.0), icônes Material Design (Apache License 2.0) et l'Octicon
« markdown » (MIT). Les mentions figurent dans l'APK sous `assets/licenses/THIRD_PARTY.txt`.

## Licence

PDF Cutter est distribué sous la [licence Apache 2.0](LICENSE).
