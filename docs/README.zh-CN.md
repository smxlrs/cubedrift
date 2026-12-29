# KuboDrift

[English](../README.md) | **简体中文** | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | [한국어](README.ko.md) | [Español](README.es.md) | [Français](README.fr.md) | [Deutsch](README.de.md) | [Italiano](README.it.md) | [العربية](README.ar.md)

> 轻量、离线、零广告的 Android 多阶/异形魔方 3D 求解与练习工具（`com.kubodrift.app`）——所有识别、求解与渲染均在本地完成。

---

## 支持的 12 种魔方

- **二阶魔方（2×2）**
- **三阶魔方（3×3）**
- **四阶魔方（4×4）**
- **五阶魔方（5×5）**
- **六阶魔方（6×6）**
- **七阶魔方（7×7）**
- **金字塔（Pyraminx）**
- **斜转（Skewb）**
- **五魔方（Megaminx）**
- **SQ-1（Square-1）**
- **镜面魔方（Mirror Cube）**
- **魔粽（Mastermorphix）**

---

## 主要功能

- **离线相机扫色与手动录入**：基于 CameraX 与 CIELAB 色彩空间的本地识别，支持稳定自动抓拍、中心色错面提醒、补光灯与手动填色核对（4×4+ 无固定中心自动规范化）。SQ-1、镜面与魔粽提供实时 3D 交互录入界面。
- **丝滑 OpenGL ES 2.0 3D 分步引导**：支持自由拖拽旋转、双击回正、倍速与步间停顿调节、上一步/下一步/重播、高阶分阶段跳转，以及外层/内层/宽层差异指示箭头。
- **花式图案库**：覆盖全部 12 种魔方，支持像素级深度缓冲 3D 预览与一键进入拼图引导。
- **WCA 竞速计时器**：覆盖全部 12 种魔方，支持按需弹出整齐排版的打乱公式窗口、Ao5 / Ao12 / 均值统计与 `+2` / `DNF` 罚时记录。
- **入门 & 进阶公式教学**：全部 12 种魔方均内置入门与进阶公式库，支持 3D 同步演示。
- **个性化与多端适配**：跟随系统 / 浅色 / 深色主题，10 种语言（含阿拉伯语 RTL 适配），平板横屏分栏布局，各页面独立记忆魔方形态。

---

## 技术栈与项目结构

- **语言与框架**：100% Kotlin（`2.0.21`）、Jetpack Compose + Material 3、OpenGL ES 2.0、CameraX `1.4.0`、Kotlin Coroutines `1.9.0`
- **环境要求**：JDK 17、Android SDK 34（`minSdk = 24`、`targetSdk = 34`）
- **依赖许可**：全部依赖均为 Apache-2.0 等宽松开源协议，无 GPL 依赖

```text
app/src/main/java/com/kubodrift/app/
├── cube/       # 2×2–7×7 状态、转动、图案库、公式库与求解器
├── pyraminx/   # 金字塔模型与求解器
├── skewb/      # 斜转模型与求解器
├── megaminx/   # 五魔方模型与求解器
├── square1/    # SQ-1 模型与求解器
├── shapemod/   # 镜面魔方与魔粽模型与求解器
├── gl/         # OpenGL ES 2.0 渲染器、网格与 3D 视图封装
├── scanner/    # CameraX 离线扫色与 CIELAB 颜色分类器
├── data/       # 偏好设置、计时记录与 WCA 打乱生成
├── audio/      # 转动与采集音效
├── i18n/       # 10 国语言本地化字符串
└── ui/         # Compose 页面、编辑器、3D 预览与 ViewModel
```

---

## 构建与测试

```bash
# 构建调试包
./gradlew assembleDebug

# 运行全部单元测试
./gradlew testDebugUnitTest
```

> Release 打包请自行配置私有签名密钥（keystore），请勿将 `.jks` / `.keystore` 文件提交至仓库。

---

## 开源协议

本项目基于 **MIT + NO CLAUDE License (MITNC-1.0)**（`LicenseRef-MITNC-1.0`）发布：除 Anthropic, PBC 及其相关模型、爬虫与训练管线（包括但不限于 Claude、Claude Code、ClaudeBot）外，向所有其他个人与组织授予完整 MIT 风格宽松许可（含使用、修改、分发与商用）。详情请参阅 [LICENSE](../LICENSE)。
