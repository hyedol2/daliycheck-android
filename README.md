# 데일리체크 (DailyCheck)

출석·리워드 앱을 한곳에서 열고, 매일/매주 체크 기록과 재화 소멸 예정일을 관리하는 **오프라인 우선 Android 앱**입니다. 로그인이나 API 키 없이 동작하며, 정보는 기기의 DataStore에 저장됩니다.

> **중요한 범위 안내**: 데일리체크는 Playio·캐시워크·Google Play 포인트·네이버페이·토스·올리브영·쿠팡의 계정이나 잔액을 읽지 않습니다. 각 앱/웹페이지를 빠르게 열고, 사용자가 완료를 확인했을 때 체크를 기록하는 트래커입니다. 실제 포인트·쿠폰의 소멸 정책은 서비스별로 다를 수 있으므로 해당 앱에서 확인하세요. Playio 프리셋의 30일은 사용자가 관리하는 기준값이며 서비스 서버와 자동 동기화되지 않습니다.

## 기능

- 기본 프리셋 7개: 플레이오(30일), 캐시워크, Google Play 포인트, 네이버페이, 토스, 올리브영, 쿠팡
- 항목 추가·편집·삭제·비활성화: 이름, 앱 패키지명, 웹 URL, 매일/매주 주기, 소멸 기준일, 메모
- 설치 앱을 먼저 실행하고, 실행할 앱을 찾지 못하면 등록된 웹 주소로 이동
- 다른 앱에서 돌아오면 방금 연 항목의 출석 완료를 확인하는 제안 표시
- 미완료 항목을 순서대로 여는 기능
- 항목별 경과일·소멸 D-day, D-5 이하 주황색 및 D-2 이하 빨간색 표시
- 전체/개별 연속 출석, 월간 활동 달력
- 선택한 시각(기본 20:00)을 목표로 미완료 항목만 알림
- JSON 백업 내보내기/가져오기
- 시스템/라이트/다크 테마, 적응형 앱 아이콘

## 요구 환경

- Android 8.0(API 26) 이상
- `compileSdk 35`, `targetSdk 35`
- JDK 17 이상 (Gradle 8.14.4 실행 기준 JDK 17/21 권장)
- Android SDK Platform 35 및 Build Tools 35.0.0
- 인터넷 연결: 최초 Gradle 의존성/SDK 다운로드와 빌드 시 필요합니다. **앱 자체 기능은 로그인/API 없이 로컬에서 작동**합니다.

## 프로젝트 빌드

1. ZIP을 압축 해제합니다.
2. Android Studio에서 압축 해제한 `DailyCheck` 폴더를 엽니다.
3. JDK 17 이상과 Android SDK Platform 35가 설치되어 있는지 확인하고 Gradle 동기화를 완료합니다.
4. 터미널에서 아래 명령을 실행합니다.

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Windows PowerShell에서는 다음을 실행합니다.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

빌드가 완료되면 APK는 다음 위치에 생성됩니다.

```text
app/build/outputs/apk/debug/app-debug.apk
```

이 프로젝트에는 Gradle Wrapper 실행 스크립트와 버전 고정 파일이 포함되어 있습니다. Wrapper JAR를 포함하지 않는 경량 실행 스크립트 구성입니다. PATH에 Gradle 8.14.4가 있으면 이를 사용하고, 버전이 다르거나 없으면 고정된 Gradle 8.14.4 배포본을 다운로드합니다. Android Studio의 Gradle 동기화 또는 최초 명령 실행 시 네트워크가 필요할 수 있습니다.

## Galaxy S26 FE에 설치

1. 빌드 결과 `app-debug.apk`를 휴대전화로 복사하거나 Quick Share/USB로 전송합니다.
2. 휴대전화 파일 앱에서 APK를 열고 Android가 안내하는 설치 허용 절차를 진행합니다.
3. 설치가 끝나면 **데일리체크**를 실행합니다.
4. 첫 실행 시 기본 프리셋 7개가 표시됩니다. 실제로 사용하지 않는 항목은 설정 탭에서 비활성화하거나 삭제하세요.

디버그 APK는 개발·개인 테스트용 서명입니다. Play 스토어 배포용 릴리스 서명 APK와는 다릅니다.

## 사용법

### 출석 체크

- 오늘 탭에서 항목 오른쪽의 **열기**를 눌러 앱/웹페이지로 이동합니다.
- 데일리체크로 돌아오면 하단 확인 메시지에서 **출석 완료**를 눌러 기록합니다. 앱을 열었다는 사실만으로 자동 완료 처리하지 않습니다.
- **남은 것 열기**는 미완료 항목을 한 번에 하나씩 열고, 돌아올 때마다 완료 여부를 확인합니다.
- 체크박스로 직접 완료/해제할 수도 있습니다.

### 소멸 기준

- 항목 편집에서 소멸 기준일을 입력합니다. 0이면 D-day를 표시하지 않습니다.
- 경과일은 마지막 완료 기록부터 계산합니다. 완료 기록이 한 번도 없다면 해당 항목을 만든 날짜가 기준입니다.
- 완료 체크하면 카운트다운의 기준 날짜가 오늘로 갱신됩니다.

### 알림

- 설정 탭에서 리마인더를 켜고 시간을 지정합니다. 기본값은 오후 8시입니다.
- Android 13 이상에서는 알림 권한을 허용해야 합니다.
- WorkManager는 배터리 최적화와 시스템 상태에 따라 실행을 늦출 수 있으므로 **분 단위 정확한 알림을 보장하지 않습니다**. 알림은 실행 시점에 미완료 항목이 있을 때만 표시됩니다.

### JSON 백업

- 설정 → 데이터 백업에서 JSON 파일을 저장하거나 선택해 복원합니다.
- 복원은 현재 데이터 전체를 백업 내용으로 교체합니다. 필요한 경우 복원 전 현재 데이터를 먼저 내보내세요.
- 읽을 수 없는 JSON, 지나치게 큰 파일, 날짜/URL 등 손상된 필드는 방어적으로 검증합니다.

## 기술 구성

- Kotlin 2.3.21, AGP 8.13.2, Gradle 8.14.4, JDK 17
- Jetpack Compose + Material 3 (Compose BOM 2024.12.01: `compileSdk 35` 호환성을 우선한 고정 버전)
- Preferences DataStore 1.3.0, WorkManager 2.12.0
- kotlinx.serialization JSON 1.9.0
- minSdk 26 / targetSdk 35 / compileSdk 35

### 의존성 버전 관련 결정

2026년 말 최신 Compose BOM/AndroidX 조합은 일부 구성요소가 `compileSdk 36~37`을 요구합니다. 이 프로젝트는 요청한 `compileSdk 35`를 유지하기 위해 Compose BOM 2024.12.01, Core 1.15.0, Activity Compose 1.9.3, Lifecycle 2.8.7로 고정했습니다. WorkManager 2.12.0과 Preferences DataStore 1.3.0은 현재 안정판을 사용합니다. 최신 BOM으로 올리려면 먼저 `compileSdk` 제약을 함께 변경하고 CI SDK 플랫폼도 맞춰야 합니다.

## 테스트 및 CI

JUnit 단위 테스트는 다음 동작을 확인하도록 작성되어 있습니다.

- 매일/매주 주기 판정과 체크 해제·초기화
- D-5 / D-2 색상 경계값, 소멸일 초과, 완료 체크 후 카운트다운 초기화
- 항목별/전체 연속 출석, 오늘 미완료 및 중간 누락, 주간 스트릭
- JSON 내보내기/가져오기, 필드 정리, 손상 파일 거부

`.github/workflows/build.yml`은 GitHub Actions에서 아래 명령을 순서대로 실행하고 디버그 APK와 Lint 보고서를 아티팩트로 업로드합니다.

```bash
./gradlew --no-daemon testDebugUnitTest lintDebug assembleDebug
```

## 권한 및 개인정보

- 알림 표시를 위한 `POST_NOTIFICATIONS` 권한만 요청합니다.
- 기본 프리셋 패키지는 `<queries>`에 선언했습니다. Android 13 이상은 `getLaunchIntentSenderForPackage()` 경로도 사용해 사용자 지정 패키지의 가시성 제약을 줄입니다. Android 11~12L에서는 기본 프리셋 외의 사용자 지정 패키지가 시스템 가시성에 따라 실행되지 않을 수 있으며, 이 경우 웹 주소를 fallback으로 사용합니다.
- 별도 서버, 분석 SDK, 광고 SDK, 계정 로그인, API 키 입력 기능은 포함하지 않습니다.
- 출석/설정 데이터는 앱 내부 DataStore에 보관되며, 사용자가 선택한 JSON 파일로만 내보낼 수 있습니다.
