# 🎮 米游社 자동 출석체크 (MiYouShe Auto Check-in)

米游社(미요시) 중국서버(CN) 게임 자동 출석체크 Android 앱입니다.

## 📱 지원 게임

| 게임 | 아이콘 | game_biz |
|------|--------|----------|
| 붕괴: 스타레일 | 🚄 | hkrpg_cn |
| 원신 | 🌟 | hk4e_cn |
| 젠레스 존 제로 | 📺 | nap_cn |
| 붕괴3rd | ⚡ | bh3_cn |
| 붕괴학원2 | 🎓 | bh2_cn |
| 미해결 사건부 | 🔍 | nxx_cn |

## ✨ 주요 기능

- **WebView 기반 로그인** — 米游社에 직접 로그인하여 쿠키 자동 캡처
- **다중 계정 지원** — 최대 10개 계정 동시 관리
- **자동 출석체크** — WorkManager + AlarmManager를 활용한 매일 자동 출석
- **수동 출석체크** — 원터치로 모든 게임 출석체크
- **게임별 ON/OFF** — 원하는 게임만 선택 가능
- **출석 결과 알림** — 푸시 알림으로 결과 확인
- **출석 로그** — 히스토리 조회 가능
- **PC/모바일 모드 전환** — 이메일 로그인을 위한 PC 모드 지원

## 🛠️ 빌드 방법

### 사전 요구사항
- Android Studio (Hedgehog 이상)
- JDK 17
- Android SDK (API 35)

### 빌드
```bash
# 키스토어 생성 (최초 1회)
keytool -genkey -v -keystore miyoushe-checkin.jks -keyalg RSA -keysize 2048 -validity 10000 -alias miyoushe

# 환경 변수 설정
export KEYSTORE_PASSWORD=your_password
export KEY_ALIAS=miyoushe
export KEY_PASSWORD=your_password

# APK 빌드
./gradlew assembleRelease
```

APK 출력 경로: `app/build/outputs/apk/release/app-release.apk`

## 📋 기술 스택

- **언어**: Kotlin
- **UI**: Material Design 3
- **네트워크**: OkHttp
- **백그라운드**: WorkManager + AlarmManager
- **빌드**: Gradle (Kotlin DSL)
- **최소 지원**: Android 8.0 (API 26)
- **타겟**: Android 15 (API 35)

## ⚠️ 주의사항

- 중국서버(CN) 전용입니다
- 米游社 계정이 필요합니다
- 배터리 최적화 제외를 권장합니다 (자동 출석 안정성)
- 캡차(CAPTCHA) 발생 시 수동 처리가 필요할 수 있습니다

## 📄 License

MIT License
