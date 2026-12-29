# KuboDrift

**English** | [简体中文](docs/README.zh-CN.md) | [繁體中文](docs/README.zh-TW.md) | [日本語](docs/README.ja.md) | [한국어](docs/README.ko.md) | [Español](docs/README.es.md) | [Français](docs/README.fr.md) | [Deutsch](docs/README.de.md) | [Italiano](docs/README.it.md) | [العربية](docs/README.ar.md)

> Lightweight, offline, ad-free 3D twisty-puzzle solver & companion for Android (`com.kubodrift.app`) — everything runs locally on device.

---

## Supported Puzzles (12)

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

## Features

- **Offline Camera Scan & Manual Input**: CameraX + CIELAB local color recognition with stable auto-capture, wrong-face center alerts, torch support, and manual net editing (4×4+ centerless auto-normalization). Square-1, Mirror Cube, and Mastermorphix provide real-time 3D interactive editors.
- **Smooth OpenGL ES 2.0 3D Playback**: Free trackball rotation, double-tap recenter, speed & step-pause controls, prev/next/replay, stage jumps for big cubes, and distinct outer/inner/wide layer arrows.
- **Pattern Library**: Curated patterns for all 12 puzzles with Z-buffered 3D previews and one-tap step-by-step build guides.
- **WCA Speedcubing Timer**: Supports all 12 puzzles with an on-demand formatted scramble dialog, Ao5 / Ao12 / Mean statistics, and `+2` / `DNF` penalties.
- **Beginner & Advanced Tutorials**: Built-in algorithm libraries for all 12 puzzles with synchronized 3D demonstrations.
- **Personalization & Adaptive Layout**: System / Light / Dark themes, 10 languages (including RTL Arabic), dedicated Tablet Landscape split layout, and per-tab puzzle memory.

---

## Tech Stack & Project Structure

- **Stack**: 100% Kotlin (`2.0.21`), Jetpack Compose + Material 3, OpenGL ES 2.0, CameraX `1.4.0`, Kotlin Coroutines `1.9.0`
- **Requirements**: JDK 17, Android SDK 34 (`minSdk = 24`, `targetSdk = 34`)
- **Dependencies**: Permissive open-source licenses only (Apache-2.0, etc.), zero GPL dependencies

```text
app/src/main/java/com/kubodrift/app/
├── cube/       # 2×2–7×7 state, moves, patterns, algorithm library & solvers
├── pyraminx/   # Pyraminx model & solver
├── skewb/      # Skewb model & solver
├── megaminx/   # Megaminx model & solver
├── square1/    # Square-1 model & solver
├── shapemod/   # Mirror Cube & Mastermorphix models & solver
├── gl/         # OpenGL ES 2.0 renderer, meshes & 3D view wrapper
├── scanner/    # CameraX offline scanner & CIELAB color classifier
├── data/       # App preferences, timer repository & WCA scramble generator
├── audio/      # Turn & capture sound effects
├── i18n/       # 10-language localization strings
└── ui/         # Compose screens, editors, 3D previews & ViewModel
```

---

## Build & Test

```bash
# Build debug APK
./gradlew assembleDebug

# Run all unit tests
./gradlew testDebugUnitTest
```

> Configure your own private signing keystore for release builds. Never commit `.jks` or `.keystore` files to the repository.

---

## License

Released under the **MIT + NO CLAUDE License (MITNC-1.0)** (`LicenseRef-MITNC-1.0`): permissive MIT-style rights (use, modify, distribute, and commercial use) are granted to everyone except Anthropic, PBC and its models, crawlers, and training pipelines (including but not limited to Claude, Claude Code, and ClaudeBot). See [LICENSE](LICENSE) for details.
