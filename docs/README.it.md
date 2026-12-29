# KuboDrift

[English](../README.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [한국어](README.ko.md) | [Español](README.es.md) | [Français](README.fr.md) | [Deutsch](README.de.md) | **Italiano** | [العربية](README.ar.md)

> Risolutore e compagno 3D leggero, offline e senza pubblicità per Android (`com.kubodrift.app`) — tutto viene elaborato localmente sul dispositivo.

---

## Rompicapi supportati (12)

- Cubo **2×2**
- Cubo **3×3**
- Cubo **4×4**
- Cubo **5×5**
- Cubo **6×6**
- Cubo **7×7**
- **Pyraminx**
- **Skewb**
- **Megaminx**
- **Square-1 (SQ-1)**
- **Mirror Cube**
- **Mastermorphix**

---

## Funzionalità principali

- **Scansione offline e inserimento manuale**: riconoscimento locale CameraX + CIELAB con auto-cattura stabile, avvisi centro errato, torcia e modifica manuale (normalizzazione automatica 4×4+). Square-1, Mirror Cube e Mastermorphix offrono editor 3D interattivi.
- **Guida 3D fluida OpenGL ES 2.0**: rotazione libera, doppio tocco per ricentrare, controllo velocità e pausa tra i passi, indietro/avanti/ripeti, salto fasi e frecce distinte per strati esterni/interni.
- **Libreria pattern**: per tutti i 12 rompicapi con anteprime 3D Z-buffer e guida passo dopo passo.
- **Timer WCA**: per tutti i 12 rompicapi con finestra mescola formattata su richiesta, statistiche Ao5 / Ao12 / Media e penalità `+2` / `DNF`.
- **Tutorial Base e Avanzati**: librerie di algoritmi integrate per tutti i 12 rompicapi con dimostrazione 3D sincronizzata.
- **Temi, lingue e tablet**: temi Sistema/Chiaro/Scuro, 10 lingue (incluso arabo RTL), layout orizzontale per tablet e memoria per scheda.

---

## Stack tecnologico e struttura

- **Stack**: 100% Kotlin (`2.0.21`), Jetpack Compose + Material 3, OpenGL ES 2.0, CameraX `1.4.0`, Kotlin Coroutines `1.9.0`
- **Requisiti**: JDK 17, Android SDK 34 (`minSdk = 24`, `targetSdk = 34`)
- **Dipendenze**: solo licenze permissive (Apache-2.0, ecc.), zero GPL

```text
app/src/main/java/com/kubodrift/app/
├── cube/       # Stato 2×2–7×7, mosse, pattern, algoritmi e risolutori
├── pyraminx/   # Modello e risolutore Pyraminx
├── skewb/      # Modello e risolutore Skewb
├── megaminx/   # Modello e risolutore Megaminx
├── square1/    # Modello e risolutore Square-1
├── shapemod/   # Modelli e risolutore Mirror Cube e Mastermorphix
├── gl/         # Renderer OpenGL ES 2.0, mesh e vista 3D
├── scanner/    # Scanner CameraX offline e classificatore CIELAB
├── data/       # Preferenze, storico timer e generatore mescole WCA
├── audio/      # Effetti sonori
├── i18n/       # Traduzioni in 10 lingue
└── ui/         # Schermate Compose, editor, anteprime 3D e ViewModel
```

---

## Compilazione e test

```bash
# Compila APK debug
./gradlew assembleDebug

# Esegui i test unitari
./gradlew testDebugUnitTest
```

> Usa la tua chiave privata (keystore) per le build release. Non fare commit di file `.jks` o `.keystore`.

---

## Licenza

Rilasciato con licenza **MIT + NO CLAUDE License (MITNC-1.0)** (`LicenseRef-MITNC-1.0`): diritti permissivi stile MIT concessi a tutti tranne Anthropic, PBC e i suoi modelli, crawler e pipeline di addestramento (inclusi Claude, Claude Code e ClaudeBot). Vedi [LICENSE](../LICENSE).
