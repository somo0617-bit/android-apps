# Mobile Apps — Android 빌드 저장소

세 개의 단일 페이지 웹앱을 안드로이드 설치형 앱(WebView)으로 감싸 빌드하는 Gradle 프로젝트입니다.
앱 안에 웹 자산을 그대로 넣기 때문에 **인터넷 없이도 동작**하고, 기록은 기기의 `localStorage`에 저장됩니다.

| flavor | 앱 이름 | 패키지명 | 웹앱 |
|---|---|---|---|
| `piggy` | 치킨 저금통 | `com.app.chickenpiggy` | https://somo0617-bit.github.io/no-spend-piggy/ |
| `grocery` | 우리집 장보기 | `com.app.grocerybudget` | https://somo0617-bit.github.io/grocery-budget/ |
| `health` | 가족 건강관리 | `com.app.familyhealth` | https://somo0617-bit.github.io/family-health/ |

## 구조

```
app/src/main/                     공통 Activity(WebView)·테마·매니페스트
app/src/piggy/                    치킨 저금통 전용 자산(assets/www/index.html)과 아이콘
app/src/grocery/                  우리집 장보기 전용 자산과 아이콘
app/src/health/                   가족 건강관리 전용 자산과 아이콘
.github/workflows/build.yml       GitHub Actions 빌드(서명된 APK + AAB)
```

## 빌드

GitHub Actions에서 자동 빌드됩니다(`Actions → Build Android APK & AAB`).
산출물 아티팩트 `android-apps`에 다음 6개 파일이 담깁니다.

- `chicken-piggy.apk` / `grocery-budget.apk` / `family-health.apk` — 폰에 바로 설치
- `chicken-piggy.aab` / `grocery-budget.aab` / `family-health.aab` — Google Play 업로드용

로컬에서 빌드하려면 JDK 17 + Android SDK가 필요합니다.

```bash
export KEYSTORE_PATH=/path/to/release.jks
export KEYSTORE_PASSWORD=...
export KEY_ALIAS=...
export KEY_PASSWORD=...
gradle assembleRelease bundleRelease
```

## 서명 키

릴리스 서명 키(`.jks`)와 암호는 **이 저장소에 포함되지 않습니다**.
CI에서는 저장소 시크릿(`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`)으로 주입합니다.
같은 키로 서명해야 같은 패키지의 업데이트 설치가 되므로, 키와 암호는 별도로 안전하게 보관하세요.

## 앱 아이콘

`app/src/<flavor>/res/mipmap-*/ic_launcher.png`(레거시)와
`mipmap-anydpi-v26/ic_launcher.xml` + `ic_launcher_foreground.png`(어댑티브 아이콘)로 구성됩니다.
