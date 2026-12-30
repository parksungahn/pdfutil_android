# PDF Util 0.2.0

Mac과 Android에서 파일을 합치고 필요한 페이지만 골라 새 문서로 저장하는 2차 개발판입니다. 기기 앱은 외부 서버 없이 작동합니다. PHP 예제는 같은 컴퓨터의 로컬 서버로 파일을 전송합니다.

[Mac 화면](docs/mac.png) · [Android 화면](docs/android.png) · [엔진 소스](library/src/main/java/pdfutil/PdfEngine.java)

## 2단계 사용법

Mac은 왼쪽 사이드바에서, Android는 상단 작업 메뉴에서 기능을 고릅니다. Android는 Java와 기본 Android View로 구성했습니다. Mac은 SwiftUI와 PDFKit을 사용합니다. PHP 화면은 1단계 기능을 제공합니다.

| 분류 | 작업 | 동작과 제한 |
|---|---|---|
| 문서 정리 | 파일별 일괄 처리 | 각 파일의 같은 범위를 추출하고 회전한 뒤 PDF별로 ZIP에 저장합니다. 모든 파일에 존재하는 번호를 입력하세요. |
| 변환과 인식 | 문서 촬영 | Android에서 시스템 카메라로 찍은 사진을 원본 목록에 추가합니다. 자동 원근 보정은 포함되지 않습니다. |
| 변환과 인식 | 한글·영문 OCR | 이미지로 다시 만든 PDF 위에 보이지 않는 검색용 텍스트를 추가합니다. 원래 양식과 링크는 유지되지 않습니다. |
| 편집 | 텍스트 추가 | 선택 영역 안에 나눔고딕 한 줄을 배치합니다. |
| 편집 | 본문 찾아 바꾸기 | PDF 페이지의 Tj 또는 TJ 안에서 한 문자열에 들어 있는 문구만 일괄 치환합니다. 글꼴에 없는 문자나 여러 조각에 걸친 단어는 영역 교체를 사용하세요. 줄바꿈을 재구성하지 않습니다. 민감정보 삭제용이 아닙니다. |
| 편집 | 영역 글자 교체 | 범위 안의 픽셀을 흰색으로 지우고 그 위에 텍스트를 추가합니다. 문서 전체를 이미지로 다시 만듭니다. |
| 편집 | 입력 양식 만들기 | 각 출력 페이지에 한 줄 AcroForm 텍스트 필드를 추가합니다. 기존 양식의 보존·수정, 체크박스는 지원하지 않습니다. |
| 검토와 보안 | 메모 추가·형광펜·주석 제거 | PDF 메모나 강조 표시를 추가하거나 선택한 페이지의 두 종류 주석을 함께 제거합니다. 뷰어에 따라 표시가 다를 수 있습니다. |
| 검토와 보안 | 개인정보 삭제 | 지정한 사각형의 픽셀을 검은색으로 바꾸고 원본 객체 없이 새 PDF를 만듭니다. 텍스트 선택과 링크가 사라집니다. 자동 탐지나 보안 인증 기능은 없습니다. |
| 검토와 보안 | 문서 비교 | 원본과 수정본 두 개를 순서대로 추가합니다. 대응하는 페이지의 픽셀 차이를 빨간색으로 표시하고 한쪽에만 있는 페이지는 붉은색으로 표시합니다. 여백이나 배치가 바뀌면 차이가 크게 나타날 수 있습니다. |

### 영역 도구

1. 출력할 페이지 범위와 회전 각도를 정합니다. 비워 두면 전체 페이지입니다.
2. **첫 장에서 영역 지정**을 누르고 사각형을 드래그합니다. 선택된 모든 출력 쪽에 같은 상대 위치가 적용됩니다. 범위·회전·파일 순서를 바꾸면 다시 지정합니다.
3. 글자나 메모를 입력한 뒤 Mac의 새로고침 또는 Android의 첫 장 미리보기로 확인합니다. Mac에서 도구 전환 직후에는 원본이 보입니다.
4. 새 이름으로 저장합니다. 특히 개인정보를 지울 때에는 모든 출력 페이지에서 원하는 내용만 지워졌는지 직접 검사하세요. [Android 삭제 미리보기](docs/android-redact.png)

### OCR 실행 환경과 배포 검토

- Android APK에 ML Kit 한국어 인식 16.0.1을 포함하고 네트워크 권한을 제거했습니다. Google SDK 약관은 공개 배포 전 별도로 검토하세요. Android 앱은 카메라 앱에 촬영을 위임합니다.
- Mac은 Apple Vision을 호출하는 Recognize 실행 파일을 포함합니다. 한 페이지가 45초 안에 처리되지 않으면 작업을 중단합니다. 이미지 인식, Java 엔진 실행과 출력 PDF 저장은 모두 로컬입니다.
- 공통 엔진은 나눔고딕을 사용합니다. [SIL OFL 고지](library/src/main/resources/OFL.txt)와 글꼴은 JAR 및 Android 앱에 함께 포함됩니다.

## 1단계 작업별 사용법

| 메뉴 | 사용 방법 | 결과 |
|---|---|---|
| PDF 합치기 | 여러 파일을 추가하고 화살표로 순서 변경, ×로 제거 | PDF 한 개 |
| 페이지 추출·정리 | 페이지 번호나 범위를 입력하고 필요시 회전 | PDF 한 개 |
| 페이지별 분할 | 전체 또는 범위 선택 | 한 쪽씩 분리한 PDF가 담긴 ZIP |
| PDF → PNG | 전체 또는 범위 선택 | 긴 변 약 2,000픽셀인 PNG가 담긴 ZIP |
| 사진 → PDF | JPG·PNG 사진을 추가해 순서 선택 | 사진 한 장당 한 쪽 |

파일 전체에 연속으로 페이지 번호를 매깁니다. 첫 파일이 3쪽이면 둘째 파일은 4쪽부터 시작합니다.

- 빈칸은 전체 선택입니다. 첫 파일과 다음 파일을 한 번에 저장하려면 범위를 비워 두세요.
- `3, 1-2, 3`은 3쪽, 1쪽, 2쪽, 3쪽을 차례로 담습니다. 쓰지 않은 페이지가 제외됩니다.
- `5-1`은 역순입니다. 회전은 선택한 모든 페이지에 적용됩니다.
- Mac은 파일을 끌어 놓을 수 있습니다. 범위를 수정한 뒤 Return 또는 새로고침을 누르면 전체 결과를 확인할 수 있습니다.
- Android는 상단 작업 메뉴와 하단 저장 버튼을 사용합니다. 첫 장만 미리 볼 수 있습니다.
- 출력 한도는 한 작업당 10,000쪽입니다. 메모리에 원본과 결과가 올라가므로 큰 파일은 범위를 나눠 처리하세요.

## 경쟁 제품 분석과 1차 범위

[Right PDF](https://www.rightpdf.co.kr/resources/proCompare), [ezPDF](https://www.ezpdf.co.kr/main.do), [알PDF](https://altools.co.kr/product/ALPDF)의 페이지 정리와 변환 기능을 우선했습니다. 사용 빈도를 측정한 통계는 없습니다.

| 기존 12개 항목 | 현재 상태 |
|---|---|
| 병합, 분할, 페이지 편집, 추출, 회전 | 구현. 편집은 페이지 단위 추가·제외·복제·순서 변경 |
| 이미지 → PDF | JPG·PNG 입력 구현 |
| PDF → 이미지 | PNG 구현. JPG 출력은 예정 |
| PDF 뷰어 | 결과 미리보기 구현. 전문 검색과 썸네일 탐색은 예정 |
| 압축, 암호 관리, 서명·도장, 워터마크 | 다음 구현 대상 |

HWP·Office 변환은 후속 단계입니다. 비밀번호가 있거나 전자서명된 PDF 편집은 차단합니다. 문서 수준의 책갈피, 양식, 링크, 첨부파일, 메타데이터의 완전한 보존을 보장하지 않습니다. 페이지 제외는 민감정보 영구 삭제 용도가 아닙니다. 저장한 문서를 확인하고 원본을 보관하세요.

## 프로젝트 구조

| 폴더 | 역할 |
|---|---|
| [library](library) | Java 공통 엔진, JVM JAR, Android AAR, CLI 및 JUnit 테스트 |
| [android](android) | Java Activity와 Android View. Gradle의 :engine이 ../library/android 참조 |
| [mac](mac) | SwiftUI·PDFKit 화면. 앱에 포함한 JVM에서 CLI로 공통 엔진 호출 |
| [pdfutil_php](pdfutil_php) | PHP가 CLI로 동일한 JAR을 호출하는 로컬 웹 예제 |

페이지 처리 로직은 PdfEngine.java 한 곳에 있습니다. Android 빌드 시 PDFBox의 패키지 이름만 자동 변환합니다. 렌더링은 JVM에서 PDFBox, Android에서 시스템 PdfRenderer를 사용합니다. 생성된 build 폴더를 직접 편집하지 마세요.

## 빌드와 실행

루트에서 실행합니다. Gradle Wrapper는 android 폴더에 있습니다. 최초 빌드에는 의존성 다운로드가 필요합니다. 이 환경에서는 JDK 25로 Mac과 JVM을 빌드했고 Android는 Gradle 데몬 JDK 21, SDK 36을 사용했습니다. Android SDK 경로는 ANDROID_HOME 또는 android/local.properties에 지정합니다.

```sh
# 라이브러리 테스트와 JVM 실행 파일 구성
./android/gradlew :library:test :library:runtime

# Mac 앱 번들 생성과 실행 (Xcode와 jlink 포함 JDK 필요)
./android/gradlew :mac:bundleMac
open "mac/build/bundle/PDF Util.app"

# Android 8.0 이상용 디버그 빌드
(cd android && ./gradlew :engine:assembleDebug :app:assembleDebug)

# 로컬 웹 (PHP 8.1 이상, proc_open, Java 17 이상 및 빌드용 Gradle 환경)
./pdfutil_php/start.sh
```

웹은 [127.0.0.1:8791](http://127.0.0.1:8791/)에서 사용하며 종료는 Ctrl+C입니다. 파일 10개, 합계 20 MB까지 받습니다. PHP 예제에는 파일 순서 버튼과 미리보기가 없습니다. 외부 공개 전 작업 격리, 시간·메모리 제한, 접근 제어 및 업로드 보안 검토가 필요합니다.

### 산출물

- [Mac 앱](mac/build/bundle/PDF%20Util.app) — Apple Silicon 로컬 빌드, 임시 서명. 공증 및 배포 서명 미적용
- [Android APK](android/app/build/outputs/apk/debug/app-debug.apk) — 디버그 서명
- [JAR](library/build/libs/library.jar) — 의존성을 포함하는 실행 경로는 library/build/runtime/*
- [AAR](library/android/build/outputs/aar/engine-debug.aar) — 다른 앱에서 단독 참조할 때 PDFBox Android 의존성도 필요

## 검증 및 배포 전 확인

- JVM 테스트 12개. 2단계에서 한글 삽입·마스킹·교체, OCR 레이어, 메모·강조·양식, 비교·일괄 처리, 잘못된 좌표, 본문 치환과 주석 제거를 검사합니다. 기존 6개는 범위 오류, 복제·회전·병합, ZIP 분할, 사진 변환, 순서 변경·제거·미리보기, 오류 후 재사용을 검사합니다.
- Android 36 에뮬레이터에서 2쪽 PDF 열기·90도 회전·미리보기·저장 후 결과를 JVM으로 다시 열어 확인했습니다.
- 같은 이미지 PDF로 Android 36 에뮬레이터와 Mac 번들의 OCR을 실행해 한글과 영문 두 줄을 다시 추출했습니다. 에뮬레이터에서 카메라 촬영 결과 추가와 영역 삭제 미리보기도 확인했습니다.
- Mac 앱 창 실행과 번들에 포함된 Java 엔진 호출을 확인했습니다. Mac 저장 대화상자 전체 흐름, 실제 휴대폰과 대용량 문서 테스트는 남았습니다.
- PHP 로컬 업로드로 2쪽 PDF 생성, PDF ZIP과 PNG ZIP을 검사했습니다.
- [Apache PDFBox 2.0.37](https://pdfbox.apache.org/)과 [PdfBox-Android 2.0.27.0](https://github.com/TomRoush/PdfBox-Android)은 Apache 2.0 계열입니다. 상용 PDF SDK는 사용하지 않습니다. 공개 배포 전 각 버전의 보안 업데이트, 전이 의존성, JVM 재배포 조건과 LICENSE·NOTICE 파일을 확인하세요.
