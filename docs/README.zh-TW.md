# KuboDrift

[English](../README.md) | [简体中文](README.zh-CN.md) | **繁體中文** | [日本語](README.ja.md) | [한국어](README.ko.md) | [Español](README.es.md) | [Français](README.fr.md) | [Deutsch](README.de.md) | [Italiano](README.it.md) | [العربية](README.ar.md)

> 輕量、離線、零廣告的 Android 多階/異形魔方 3D 求解與練習工具（`com.kubodrift.app`）——所有辨識、求解與渲染皆在本地完成。

---

## 支援的 12 種魔方

- **二階魔方（2×2）**
- **三階魔方（3×3）**
- **四階魔方（4×4）**
- **五階魔方（5×5）**
- **六階魔方（6×6）**
- **七階魔方（7×7）**
- **金字塔（Pyraminx）**
- **斜轉（Skewb）**
- **五魔方（Megaminx）**
- **SQ-1（Square-1）**
- **鏡面魔方（Mirror Cube）**
- **魔粽（Mastermorphix）**

---

## 主要功能

- **離線相機掃色與手動錄入**：基於 CameraX 與 CIELAB 色彩空間的本地辨識，支援穩定自動擷取、中心色錯面提醒、補光燈與手動填色核對（4×4+ 無固定中心自動正規化）。SQ-1、鏡面與魔粽提供即時 3D 互動錄入介面。
- **絲滑 OpenGL ES 2.0 3D 分步引導**：支援自由拖曳旋轉、雙擊回正、倍速與步間停頓調節、上一步/下一步/重播、高階分階段跳轉，以及外層/內層/寬層差異指示箭頭。
- **花式圖案庫**：涵蓋全部 12 種魔方，支援深度緩衝 3D 預覽與一鍵進入拼圖引導。
- **WCA 競速計時器**：涵蓋全部 12 種魔方，支援按需彈出整齊排版的打亂公式視窗、Ao5 / Ao12 / 均值統計與 `+2` / `DNF` 罰時記錄。
- **入門 & 進階公式教學**：全部 12 種魔方均內建入門與進階公式庫，支援 3D 同步演示。
- **個人化與多端適配**：跟隨系統 / 淺色 / 深色主題，10 種語言（含阿拉伯語 RTL 適配），平板橫屏分欄版面，各頁面獨立記憶魔方形態。

---

## 技術堆疊與專案結構

- **語言與框架**：100% Kotlin（`2.0.21`）、Jetpack Compose + Material 3、OpenGL ES 2.0、CameraX `1.4.0`、Kotlin Coroutines `1.9.0`
- **環境需求**：JDK 17、Android SDK 34（`minSdk = 24`、`targetSdk = 34`）
- **相依授權**：全部相依皆為 Apache-2.0 等寬鬆開源授權，無 GPL 相依

```text
app/src/main/java/com/kubodrift/app/
├── cube/       # 2×2–7×7 狀態、轉動、圖案庫、公式庫與求解器
├── pyraminx/   # 金字塔模型與求解器
├── skewb/      # 斜轉模型與求解器
├── megaminx/   # 五魔方模型與求解器
├── square1/    # SQ-1 模型與求解器
├── shapemod/   # 鏡面魔方與魔粽模型與求解器
├── gl/         # OpenGL ES 2.0 渲染器、網格與 3D 檢視封裝
├── scanner/    # CameraX 離線掃色與 CIELAB 顏色分類器
├── data/       # 偏好設定、計時紀錄與 WCA 打亂產生
├── audio/      # 轉動與擷取音效
├── i18n/       # 10 國語言本地化字串
└── ui/         # Compose 頁面、編輯器、3D 預覽與 ViewModel
```

---

## 建置與測試

```bash
# 建置偵錯安裝包
./gradlew assembleDebug

# 執行全部單元測試
./gradlew testDebugUnitTest
```

> Release 打包請自行設定私有簽章金鑰（keystore），請勿將 `.jks` / `.keystore` 檔案提交至儲存庫。

---

## 開源授權條款

本專案依據 **MIT + NO CLAUDE License (MITNC-1.0)**（`LicenseRef-MITNC-1.0`）釋出：除 Anthropic, PBC 及其相關模型、爬蟲與訓練管線（包括但不限於 Claude、Claude Code、ClaudeBot）外，向所有其他個人與組織授予完整 MIT 風格寬鬆授權（含使用、修改、散布與商用）。詳情請參閱 [LICENSE](../LICENSE)。
