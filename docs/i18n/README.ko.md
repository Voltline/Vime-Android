<div align="center">

<img src="https://raw.githubusercontent.com/Voltline/Vime/main/site/static/logo.svg" width="128" height="128" alt="Vime">

# Vime for Android

[简体中文](../../README.md) | [繁體中文](README.zh-Hant.md) | [English](README.en.md) | [日本語](README.ja.md) | **한국어**

![Status](https://img.shields.io/badge/status-%EA%B0%9C%EB%B0%9C%20%EC%A4%91-orange) ![Platform](https://img.shields.io/badge/platform-Android%209%2B-3DDC84?logo=android&logoColor=white) ![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF) ![Engine](https://img.shields.io/badge/engine-Swift%20%2B%20JNI-orange) ![License](https://img.shields.io/badge/license-GPL--3.0--or--later-green)

</div>

**1.0.6** · Android 9+ · arm64-v8a

설정에서 키보드와 모델 상태, 사전 항목 수를 확인하고 다음 단어 추천, 키 소리, 클립보드 읽기를 전환할 수 있습니다. 백업은 학습 및 개인정보 메뉴에 있습니다.

Vime for Android는 기기에서 입력을 처리하는 중·일·영 키보드 [Vime](https://github.com/Voltline/Vime)의 안드로이드 클라이언트입니다. iOS 버전과 동일한 핵심 입력 엔진(`VimeEngine` Swift 코드: 정렬, 오타 교정, 학습, 다음 단어 추천)을 `libVimeEngine.so`로 크로스 컴파일해 JNI로 연결하며, 중국어 입력은 [librime](https://github.com/rime/librime), 일본어 가나-한자 변환은 [azooKey](https://github.com/azooKey/AzooKeyKanaKanjiConverter)를 사용합니다. 키보드 UI는 Jetpack Compose로 구현되었고 모든 변환·학습·추천은 기기 내부에서만 실행되며 네트워크 권한을 요청하지 않습니다.

## 주요 기능

### 입력
- **중국어**: 전체 병음(QWERTY) 및 9키 배열, 문장 단위 변환, 초성 축약 입력, 9키 좌측 음절 선택(기본 화면 및 확장 후보 패널) 지원.
- **일본어**: 로마자 QWERTY 및 가나 12키 플릭 입력 지원(`↶` 되돌리기, `゛゜小` 탁음/소문자 전환, `→` 확정 이동 키 포함).
- **영어 입력 및 오터치 방지**: `中 / A` 키로 영문 전환(빠른 입력 중 오터치 방지 `LanguageSwitchGuard` 적용), 문장 첫 글자 자동 대문자 및 스페이스 두 번 마침표 지원. 위로 스와이프하여 중/일 전환.
- **터치 보정 및 캘리브레이션**: 26키 중/일 입력에서 병음/로마자 사전 확률 기반 인접 키 보정 및 키별 터치 오프셋 보정 제공.
- **숫자 키 및 제스처**: 9키/전체 숫자 배열 전환, 사용자 편집 가능한 숫자 좌측 기호 열, 알파벳 위로 스와이프 기호 입력, 스페이스 길게 누르기/가로 스와이프 커서 이동.

### 변환 및 온디바이스 언어 모델
- **온디바이스 모델**: VimeML 중국어 v2 및 일본어 v6(각 20M)를 경량 C++17 + ARM64 NEON(block-32 INT8) 런타임으로 완전 오프라인 실행. 문맥 및 직전 전송 메시지를 반영한 후보 재정렬, 중국어 문장 생성·교정, 다음 단어 추천, 일본어 가나 제약 빔 탐색 지원.
- **분절 조정 및 미지원 글리프 필터링**: 확장 후보에서 변환 범위 축소/확장/전체 문장 전환 가능. 기기 시스템 글꼴로 표시할 수 없는 희귀 한자 및 이모지를 자동 필터링.
- **실시간 변환 및 병음 검색**: 일본어 라이브 변환(기본 꺼짐), 일본어 모드 중 병음 검색, 간체/번체 전환(OpenCC), 후보 길게 눌러 한 글자 선택 또는 학습 삭제 지원.

### 편의 기능 및 컴패니언 앱
- **한 손 모드 및 높이 조절**: 세로 화면 좌/우 한 손 모드(원탭 전체 너비 복귀), 키보드 높이 85%–160% 연속 조절.
- **클립보드·편집 패널·기호**: 24시간 기록 + 고정 항목 클립보드(기본 꺼짐), 텍스트 편집 패널, 마지막 선택 피부색을 기억하는 이모지·기호·이모티콘 패널.
- **컴패니언 앱**: 밤하늘 비주얼 테마, 5개 언어 UI(간체·번체·일본어·영어·한국어), 4단계 첫 실행 가이드, 대화형 타자 연습, 스킨 편집기(`.vimeskin` 가져오기/내보내기 및 실시간 미리보기), 사용자 `.ttf`/`.otf` 글꼴, 사용자 사전, 학습 기록 관리, 위로 스와이프/숫자 좌측 기호 편집, `.vimebackup` 설정 백업/복원, 개인정보 처리방침 전문.

## 추가 입력 방식 및 기기 지원

쌍병 6종, 오필, 주음, 창힐, 속성, 월병, 한국어 두벌식과 천지인, 영어와 중국어 전체 병음 글라이드 입력을 지원합니다. 가로 화면 및 태블릿 배열과 여러 키 소리 및 진동 프리셋을 사용할 수 있습니다.

[기능 비교 및 남은 확인 항목(중국어)](../FunctionalParity.md)

## 개발 및 빌드
Android 9 이상(`arm64-v8a`), JDK 21, Android SDK(platform 37.1, NDK r30), Swift 6.4.3 및 Swift SDK for Android가 필요합니다.

```bash
# VIME_ENGINE_PATH=/path/to/Vime-Engine
# VIME_RESOURCES=/path/to/Resources
python3 scripts/verify_engine.py
export ORG_GRADLE_PROJECT_vimeEngineAar=source
scripts/build_engine.sh
scripts/sync_assets.sh
scripts/install.sh
```

릴리스 서명은 git 제외 파일인 `keystore.properties` 또는 환경 변수로 설정하며, 브랜치 보호 규칙은 [Voltline/Vime](https://github.com/Voltline/Vime)와 동일합니다(기본 브랜치: `dev`).

## 개인정보 및 라이선스
[GPL-3.0-or-later](../../LICENSE) 라이선스로 배포됩니다. 키보드는 네트워크에 연결하지 않습니다. 앱은 하루에 한 번(실행할 때와 백그라운드에서, 새 버전이 있으면 알림, "Vime 정보"에서 끌 수 있음) GitHub Releases에서 새 버전을 확인하고 앱 안에서 다운로드할 수 있습니다. 자세한 내용은 [개인정보 처리방침](https://github.com/Voltline/Vime/blob/main/Docs/Guides/Privacy.md)을 참고하세요.
