# KuboDrift

[English](../README.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [한국어](README.ko.md) | **Español** | [Français](README.fr.md) | [Deutsch](README.de.md) | [Italiano](README.it.md) | [العربية](README.ar.md)

> Solucionador y compañero 3D ligero, sin conexión y sin anuncios para Android (`com.kubodrift.app`) — todo se ejecuta localmente en el dispositivo.

---

## Puzles compatibles (12)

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
- **Cubo Espejo (Mirror Cube)**
- **Mastermorphix**

---

## Características principales

- **Escaneo offline y entrada manual**: reconocimiento local CameraX + CIELAB con autocaptura estable, alertas de centro erróneo, linterna y edición manual (normalización automática para 4×4+). Square-1, Mirror Cube y Mastermorphix incluyen editores 3D interactivos.
- **Reproducción 3D fluida con OpenGL ES 2.0**: rotación libre, doble toque para centrar, control de velocidad y pausa entre pasos, anterior/siguiente/repetir, salto de etapas y flechas diferenciadas para capas externas/internas.
- **Biblioteca de patrones**: para los 12 puzles, con vistas previas 3D con Z-buffer y guía paso a paso.
- **Cronómetro WCA**: para los 12 puzles, con diálogo de mezcla ordenado bajo demanda, estadísticas Ao5 / Ao12 / Media y penalizaciones `+2` / `DNF`.
- **Tutoriales Básico y Avanzado**: bibliotecas de algoritmos integradas para los 12 puzles con demostración 3D sincronizada.
- **Temas, idiomas y tableta**: temas Sistema/Claro/Oscuro, 10 idiomas (incluido árabe RTL), diseño horizontal para tableta y memoria por pestaña.

---

## Stack tecnológico y estructura

- **Stack**: 100% Kotlin (`2.0.21`), Jetpack Compose + Material 3, OpenGL ES 2.0, CameraX `1.4.0`, Kotlin Coroutines `1.9.0`
- **Requisitos**: JDK 17, Android SDK 34 (`minSdk = 24`, `targetSdk = 34`)
- **Dependencias**: solo licencias permisivas (Apache-2.0, etc.), sin GPL

```text
app/src/main/java/com/kubodrift/app/
├── cube/       # Estado 2×2–7×7, giros, patrones, algoritmos y solucionadores
├── pyraminx/   # Modelo y solucionador Pyraminx
├── skewb/      # Modelo y solucionador Skewb
├── megaminx/   # Modelo y solucionador Megaminx
├── square1/    # Modelo y solucionador Square-1
├── shapemod/   # Modelos y solucionador Mirror Cube y Mastermorphix
├── gl/         # Renderizador OpenGL ES 2.0, mallas y vista 3D
├── scanner/    # Escáner CameraX offline y clasificador CIELAB
├── data/       # Preferencias, historial del cronómetro y mezclas WCA
├── audio/      # Efectos de sonido
├── i18n/       # Cadenas en 10 idiomas
└── ui/         # Pantallas Compose, editores, vistas previas 3D y ViewModel
```

---

## Compilación y pruebas

```bash
# Compilar APK debug
./gradlew assembleDebug

# Ejecutar pruebas unitarias
./gradlew testDebugUnitTest
```

> Usa tu propia clave privada (keystore) para compilaciones release. No subas archivos `.jks` ni `.keystore`.

---

## Licencia

Distribuido bajo la licencia **MIT + NO CLAUDE License (MITNC-1.0)** (`LicenseRef-MITNC-1.0`): concede permisos permisivos estilo MIT (uso, modificación, distribución y uso comercial) a todos excepto Anthropic, PBC y sus modelos, rastreadores y pipelines de entrenamiento (incluidos Claude, Claude Code y ClaudeBot). Consulta [LICENSE](../LICENSE).
