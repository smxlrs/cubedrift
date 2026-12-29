# KuboDrift

[English](../README.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [한국어](README.ko.md) | [Español](README.es.md) | **Français** | [Deutsch](README.de.md) | [Italiano](README.it.md) | [العربية](README.ar.md)

> Solveur et compagnon 3D léger, hors ligne et sans publicité pour Android (`com.kubodrift.app`) — tout fonctionne localement sur l'appareil.

---

## Casse-têtes pris en charge (12)

- Cube **2×2**
- Cube **3×3**
- Cube **4×4**
- Cube **5×5**
- Cube **6×6**
- Cube **7×7**
- **Pyraminx**
- **Skewb**
- **Megaminx**
- **Square-1 (SQ-1)**
- **Cube Miroir (Mirror Cube)**
- **Mastermorphix**

---

## Fonctionnalités principales

- **Scan caméra hors ligne et saisie manuelle** : reconnaissance locale CameraX + CIELAB avec capture automatique stable, alertes de centre erroné, lampe torche et édition manuelle (normalisation automatique pour 4×4+). Square-1, Cube Miroir et Mastermorphix disposent d'éditeurs 3D interactifs.
- **Animation 3D fluide OpenGL ES 2.0** : rotation libre, double appui pour recentrer, réglage de la vitesse et de la pause entre coups, précédent/suivant/rejouer, saut d'étapes et flèches distinctes pour couches externes/internes.
- **Bibliothèque de motifs** : pour les 12 casse-têtes avec aperçus 3D à Z-buffer et guide pas à pas.
- **Chronomètre WCA** : pour les 12 casse-têtes avec fenêtre de mélange formatée à la demande, statistiques Ao5 / Ao12 / Moyenne et pénalités `+2` / `DNF`.
- **Tutoriels Débutant et Avancé** : algorithmes intégrés pour les 12 casse-têtes avec démonstration 3D synchronisée.
- **Personnalisation et tablette** : thèmes Système/Clair/Sombre, 10 langues (dont arabe RTL), mise en page paysage pour tablette et mémorisation par onglet.

---

## Stack technique et structure

- **Stack** : 100 % Kotlin (`2.0.21`), Jetpack Compose + Material 3, OpenGL ES 2.0, CameraX `1.4.0`, Kotlin Coroutines `1.9.0`
- **Prérequis** : JDK 17, Android SDK 34 (`minSdk = 24`, `targetSdk = 34`)
- **Dépendances** : licences permissives uniquement (Apache-2.0, etc.), sans GPL

```text
app/src/main/java/com/kubodrift/app/
├── cube/       # État 2×2–7×7, mouvements, motifs, algorithmes et solveurs
├── pyraminx/   # Modèle et solveur Pyraminx
├── skewb/      # Modèle et solveur Skewb
├── megaminx/   # Modèle et solveur Megaminx
├── square1/    # Modèle et solveur Square-1
├── shapemod/   # Modèles et solveur Cube Miroir et Mastermorphix
├── gl/         # Moteur OpenGL ES 2.0, maillages et vue 3D
├── scanner/    # Scanner CameraX hors ligne et classifieur CIELAB
├── data/       # Préférences, historique et générateur de mélanges WCA
├── audio/      # Effets sonores
├── i18n/       # Traductions en 10 langues
└── ui/         # Écrans Compose, éditeurs, aperçus 3D et ViewModel
```

---

## Compilation et tests

```bash
# Compiler l'APK debug
./gradlew assembleDebug

# Lancer les tests unitaires
./gradlew testDebugUnitTest
```

> Utilisez votre propre clé privée (keystore) pour les builds release. Ne validez jamais de fichiers `.jks` ou `.keystore`.

---

## Licence

Publié sous **MIT + NO CLAUDE License (MITNC-1.0)** (`LicenseRef-MITNC-1.0`) : droits permissifs de type MIT accordés à tous sauf Anthropic, PBC et ses modèles, robots et pipelines d'entraînement (y compris Claude, Claude Code et ClaudeBot). Voir [LICENSE](../LICENSE).
