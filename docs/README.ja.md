# KuboDrift

[English](../README.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | **日本語** | [한국어](README.ko.md) | [Español](README.es.md) | [Français](README.fr.md) | [Deutsch](README.de.md) | [Italiano](README.it.md) | [العربية](README.ar.md)

> 軽量・オフライン・広告ゼロの Android 向け 3D パズル解法＆練習アプリ（`com.kubodrift.app`）— すべて端末内で完結します。

---

## 対応パズル（12 種）

- **2×2 キューブ**
- **3×3 キューブ**
- **4×4 キューブ**
- **5×5 キューブ**
- **6×6 キューブ**
- **7×7 キューブ**
- **ピラミンクス（Pyraminx）**
- **スキューブ（Skewb）**
- **メガミンクス（Megaminx）**
- **スクエアワン（Square-1 / SQ-1）**
- **ミラーキューブ（Mirror Cube）**
- **マスターモーフィックス（Mastermorphix）**

---

## 主な機能

- **オフラインカメラ読取＆手動入力**：CameraX と CIELAB 色空間によるローカル認識。自動撮影、センター色不一致警告、ライト切替、手動入力（4×4 以上は固定センターなしの自動正規化）に対応。SQ-1・ミラー・マスターモーフィックスはリアルタイム 3D 入力を備えています。
- **滑らかな OpenGL ES 2.0 3D ガイド**：自由回転、ダブルタップリセット、再生速度・間隔調整、前へ/次へ/リプレイ、高次キューブの段階ジャンプ、外層/内層/多層矢印表示に対応。
- **模様集（パターンライブラリ）**：全 12 種対応。Z バッファ 3D プレビューとワンタップ手順ガイドを搭載。
- **WCA 競速タイマー**：全 12 種対応。整列表示のスクランブルポップアップ、Ao5 / Ao12 / 平均統計、`+2` / `DNF` ペナルティに対応。
- **初級＆上級手順チュートリアル**：全 12 種に初級・上級の手順集を内蔵し、3D 同期デモに対応。
- **カスタマイズ＆タブレット対応**：システム/ライト/ダークテーマ、10 言語（アラビア語 RTL 対応）、タブレット横画面レイアウト、画面ごとのパズル種別記憶。

---

## 技術スタックと構成

- **スタック**：100% Kotlin（`2.0.21`）、Jetpack Compose + Material 3、OpenGL ES 2.0、CameraX `1.4.0`、Kotlin Coroutines `1.9.0`
- **動作環境**：JDK 17、Android SDK 34（`minSdk = 24`、`targetSdk = 34`）
- **依存関係**：Apache-2.0 等の寛容なライセンスのみ（GPL 依存ゼロ）

```text
app/src/main/java/com/kubodrift/app/
├── cube/       # 2×2–7×7 状態・手順・模様集・チュートリアル・ソルバー
├── pyraminx/   # ピラミンクスモデル・ソルバー
├── skewb/      # スキューブモデル・ソルバー
├── megaminx/   # メガミンクスモデル・ソルバー
├── square1/    # SQ-1 モデル・ソルバー
├── shapemod/   # ミラー＆マスターモーフィックスモデル・ソルバー
├── gl/         # OpenGL ES 2.0 レンダラー・メッシュ・3D ビュー
├── scanner/    # CameraX オフライン読取＆CIELAB 色分類
├── data/       # 設定・タイマー記録・WCA スクランブル生成
├── audio/      # 回転・撮影効果音
├── i18n/       # 10 言語ローカライズ
└── ui/         # Compose 画面・エディタ・3D プレビュー・ViewModel
```

---

## ビルド＆テスト

```bash
# デバッグ APK ビルド
./gradlew assembleDebug

# 単体テスト実行
./gradlew testDebugUnitTest
```

> リリースビルドには独自の署名キー（keystore）を使用してください。`.jks` や `.keystore` をリポジトリにコミットしないでください。

---

## ライセンス

**MIT + NO CLAUDE License (MITNC-1.0)**（`LicenseRef-MITNC-1.0`）の下で公開されています。Anthropic, PBC およびそのモデル・クローラー・学習パイプライン（Claude、Claude Code、ClaudeBot を含む）を除くすべての個人・組織に対し、MIT 相当の寛容な利用許諾（使用・改変・配布・商用利用）を付与します。詳細は [LICENSE](../LICENSE) を参照してください。
