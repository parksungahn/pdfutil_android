# PDF Util 개발 및 배포

사용자는 수정 후 매번 본인 휴대폰에 배포하도록 요청했다. 이 프로젝트의 수정 작업을 마칠 때 공통 엔진 테스트와 Android 디버그 빌드를 실행하고, 성공하면 사용자의 Galaxy Z Fold7(SM-F966N)에 최신 APK를 설치하고 실행을 확인한다.

- 루트에서 `android/gradlew :library:test`, 이어서 `(cd android && ./gradlew :app:assembleDebug)`를 실행한다.
- 무선 주소는 바뀔 수 있으므로 매번 `adb devices -l`에서 대상 실기기를 확인하고 해당 기기만 지정한다.
- `adb -s "$serial" install -r android/app/build/outputs/apk/debug/app-debug.apk`로 업데이트한다. 앱 삭제나 데이터 초기화는 하지 않는다.
- `adb -s "$serial" shell am start -W -n com.appzzang.pdf_util_android/.MainActivity` 실행 후 설치 버전과 프로세스를 확인한다.
- 대상 기기가 없거나 구분할 수 없으면 다른 기기에 설치하지 말고 배포가 완료되지 않은 이유를 알린다.
