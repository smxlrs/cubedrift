# KuboDrift

[English](../README.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [한국어](README.ko.md) | [Español](README.es.md) | [Français](README.fr.md) | **Deutsch** | [Italiano](README.it.md) | [العربية](README.ar.md)

> Schlanker, werbefreier Offline-3D-Löser und Begleiter für Android (`com.kubodrift.app`) — alles läuft lokal auf dem Gerät.

---

## Unterstützte Puzzles (12)

- **2×2** Cube
- **3×3** Cube
- **4×4** Cube
- **5×5** Cube
- **6×6** Cube
- **7×7** Cube
- **Pyraminx**
- **Skewb**
- **Megaminx**
- **Square-1 (SQ-1)**
- **Mirror Cube**
- **Mastermorphix**

---

## Funktionen

- **Offline-Kamera-Scan & manuelle Eingabe**: Lokale CameraX- + CIELAB-Erkennung mit Auto-Scan, Warnung bei falschem Zentrum, Taschenlampe und manueller Netzeingabe (automatische Normalisierung ab 4×4). Square-1, Mirror Cube und Mastermorphix bieten interaktive 3D-Editoren.
- **Flüssige OpenGL ES 2.0 3D-Anleitung**: Freie Drehung, Doppeltipp zum Zentrieren, Tempo- & Pausensteuerung, Vor/Zurück/Wiederholen, Phasensprünge und klare Innen-/Mehrschichtpfeile.
- **Musterbibliothek**: Für alle 12 Puzzles mit Z-Buffer-3D-Vorschau und Schritt-für-Schritt-Anleitung.
- **WCA-Timer**: Für alle 12 Puzzles mit übersichtlich formatiertem Scramble-Dialog auf Abruf, Ao5 / Ao12 / Mittelwert-Statistiken und `+2` / `DNF`-Strafen.
- **Einsteiger- & Fortgeschrittenen-Tutorials**: Integrierte Algorithmen für alle 12 Puzzles mit synchronisierter 3D-Demo.
- **Design, Sprachen & Tablet-Modus**: System/Hell/Dunkel-Themes, 10 Sprachen (inkl. RTL-Arabisch), Tablet-Querformat-Layout und gespeicherte Puzzle-Auswahl pro Tab.

---

## Tech-Stack & Projektstruktur

- **Stack**: 100 % Kotlin (`2.0.21`), Jetpack Compose + Material 3, OpenGL ES 2.0, CameraX `1.4.0`, Kotlin Coroutines `1.9.0`
- **Voraussetzungen**: JDK 17, Android SDK 34 (`minSdk = 24`, `targetSdk = 34`)
- **Abhängigkeiten**: Ausschließlich freizügige Lizenzen (Apache-2.0 usw.), kein GPL

```text
app/src/main/java/com/kubodrift/app/
├── cube/       # 2×2–7×7 Zustand, Züge, Muster, Algorithmen & Löser
├── pyraminx/   # Pyraminx-Modell & Löser
├── skewb/      # Skewb-Modell & Löser
├── megaminx/   # Megaminx-Modell & Löser
├── square1/    # Square-1-Modell & Löser
├── shapemod/   # Mirror Cube & Mastermorphix Modelle & Löser
├── gl/         # OpenGL ES 2.0 Renderer, Meshes & 3D-View
├── scanner/    # Offline CameraX-Scanner & CIELAB-Klassifizierer
├── data/       # Einstellungen, Timer-Speicher & WCA-Scrambles
├── audio/      # Soundeffekte
├── i18n/       # 10 Sprachen
└── ui/         # Compose-Screens, Editoren, 3D-Vorschauen & ViewModel
```

---

## Build & Tests

```bash
# Debug-APK bauen
./gradlew assembleDebug

# Unit-Tests ausführen
./gradlew testDebugUnitTest
```

> Verwende für Release-Builds deinen eigenen privaten Keystore. Committe niemals `.jks`- oder `.keystore`-Dateien.

---

## Lizenz

Veröffentlicht unter der **MIT + NO CLAUDE License (MITNC-1.0)** (`LicenseRef-MITNC-1.0`): volle MIT-ähnliche Nutzungsrechte für alle außer Anthropic, PBC und deren Modellen, Crawlern und Trainingspipelines (einschließlich Claude, Claude Code und ClaudeBot). Details siehe [LICENSE](../LICENSE).
