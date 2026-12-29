# KuboDrift

[English](../README.md) | [简体中文](README.zh-CN.md) | [繁體中文](README.zh-TW.md) | [日本語](README.ja.md) | **한국어** | [Español](README.es.md) | [Français](README.fr.md) | [Deutsch](README.de.md) | [Italiano](README.it.md) | [العربية](README.ar.md)

> 가볍고 오프라인이며 광고 없는 Android 3D 퍼즐 풀이 및 연습 도구(`com.kubodrift.app`) — 모든 처리가 기기 내부에서 로컬로 실행됩니다.

---

## 지원 퍼즐 (12종)

- **2×2 큐브**
- **3×3 큐브**
- **4×4 큐브**
- **5×5 큐브**
- **6×6 큐브**
- **7×7 큐브**
- **피라밍크스 (Pyraminx)**
- **스큐브 (Skewb)**
- **메가밍크스 (Megaminx)**
- **스퀘어-1 (Square-1 / SQ-1)**
- **미러 큐브 (Mirror Cube)**
- **마스터모픽스 (Mastermorphix)**

---

## 주요 기능

- **오프라인 카메라 스캔 및 수동 입력**: CameraX + CIELAB 로컬 색상 인식, 자동 촬영, 센터 불일치 경고, 플래시 및 수동 입력(4×4+ 자동 정규화) 지원. SQ-1, 미러, 마스터모픽스는 실시간 3D 대화형 입력을 제공합니다.
- **부드러운 OpenGL ES 2.0 3D 가이드**: 자유 회전, 더블 탭 원위치, 배속/간격 조절, 이전/다음/다시 재생, 고차 큐브 단계 점프, 내부/다층 화살표 표시 지원.
- **패턴 라이브러리**: 12종 전체 지원, Z-버퍼 3D 미리보기 및 원탭 제작 가이드 제공.
- **WCA 스피드큐빙 타이머**: 12종 전체 지원, 요청 시 깔끔하게 정렬된 스크램블 팝업, Ao5 / Ao12 / 평균 통계 및 `+2` / `DNF` 페널티 지원.
- **초급 및 고급 공식 학습**: 12종 전체에 대한 초급/고급 공식 라이브러리와 3D 동기화 데모 제공.
- **테마 및 태블릿 지원**: 시스템/라이트/다크 테마, 10개 언어(아랍어 RTL 지원), 태블릿 가로 분할 레이아웃, 탭별 퍼즐 기억.

---

## 기술 스택 및 프로젝트 구조

- **스택**: 100% Kotlin(`2.0.21`), Jetpack Compose + Material 3, OpenGL ES 2.0, CameraX `1.4.0`, Kotlin Coroutines `1.9.0`
- **요구 환경**: JDK 17, Android SDK 34(`minSdk = 24`, `targetSdk = 34`)
- **의존성**: Apache-2.0 등 허용적 오픈소스 라이선스만 사용(GPL 없음)

```text
app/src/main/java/com/kubodrift/app/
├── cube/       # 2×2–7×7 상태, 회전, 패턴, 공식 라이브러리 및 솔버
├── pyraminx/   # 피라밍크스 모델 및 솔버
├── skewb/      # 스큐브 모델 및 솔버
├── megaminx/   # 메가밍크스 모델 및 솔버
├── square1/    # SQ-1 모델 및 솔버
├── shapemod/   # 미러 큐브 & 마스터모픽스 모델 및 솔버
├── gl/         # OpenGL ES 2.0 렌더러, 메시 및 3D 뷰
├── scanner/    # CameraX 오프라인 스캐너 및 CIELAB 색상 분류기
├── data/       # 설정, 타이머 기록 및 WCA 스크램블 생성
├── audio/      # 회전 및 촬영 효과음
├── i18n/       # 10개 언어 현지화 문자열
└── ui/         # Compose 화면, 편집기, 3D 미리보기 및 ViewModel
```

---

## 빌드 및 테스트

```bash
# 디버그 APK 빌드
./gradlew assembleDebug

# 전체 단위 테스트 실행
./gradlew testDebugUnitTest
```

> 릴리스 빌드는 개인 서명 키(keystore)를 사용하세요. `.jks` 또는 `.keystore` 파일을 저장소에 커밋하지 마세요.

---

## 라이선스

**MIT + NO CLAUDE License (MITNC-1.0)**(`LicenseRef-MITNC-1.0`)으로 배포됩니다. Anthropic, PBC 및 관련 모델, 크롤러, 학습 파이프라인(Claude, Claude Code, ClaudeBot 포함)을 제외한 모든 개인 및 조직에 MIT 수준의 사용·수정·배포·상업적 이용 권한을 부여합니다. 자세한 내용은 [LICENSE](../LICENSE)를 참조하세요.
