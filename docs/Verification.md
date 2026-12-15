# 고요 0.1.2 검증 기록

## 확인한 범위

| 구분 | 확인 결과 |
| --- | --- |
| 빌드 | JDK 17과 Android SDK 37에서 Gradle localRelease 빌드 성공. SDK 단독 빌드도 성공했습니다. |
| 설치 파일 | localRelease APK의 정렬과 APK Signature Scheme v3 검증을 마쳤습니다. 서명 인증서 이름은 SMSM입니다. |
| 설정 및 통신 | JVM 검사 38건을 통과했습니다. 최초 값 1·0·항목 없음, 반복 적용, 저장 실패, 중단 후 복원, 잘못된 응답, 프레임 분할, TLS 거부, 인증 실패를 포함합니다. |
| 페어링 | 공식 Android Platform Tools의 ADB 37.0.1 클라이언트와 로컬 테스트 응답기 간 페어링에 성공했습니다. 별도 시험에서는 앱의 페어링 클라이언트와 모의 TLS 1.3 서버 사이에서 정상 코드 승인과 오답 거부를 확인했습니다. |
| 화면 및 동의 | Android 15 기반 Robolectric 테스트 7건을 통과했습니다. 기본 화면 흐름, 좁은 화면, 펼친 화면, 동의 토큰 검증, 비삼성 기기 처리, 오류 표시와 키 이전, 재시작 후 오류 표시와 수동 재연결 진입을 검사했습니다. 제조사와 작업 경과는 모의 상태입니다. |
| 광고 | 별도 광고용 소스에 Google 테스트 ID를 사용했습니다. Google Maven 연결 제한으로 광고 모듈은 빌드 및 게재를 검증하지 못했습니다. |

APK 파일의 SHA-256은 다음과 같습니다.

```
9C8DE4ECF60E03A8AAACEFAB4BF3ADA1BF92930C7CEF5E7DDA2AD98C04DF47AC
```

## 페어링 후 연결 검사

0.1.1과 0.1.2의 패키지 이름과 서명 인증서 SHA-256이 일치합니다. 0.1.2의 버전 코드는 3입니다. JVM 검사에서 설정 변경 전의 재시도 조건과 변경 요청 이후 재시도 금지, 종료 패킷의 식별자 변형과 중복 처리, 잘못된 스트림 거부, 오류 단계와 개인정보 제외를 확인했습니다.

별도의 루프백 시험에서 모의 응답기와 TLS 1.3 상호 인증 후 6개 요청의 순서를 확인했습니다. 설정값 1에서 0으로 변경 후 확인하고 1로 복원 후 다시 확인했습니다. 모의 응답기는 명령을 실행하지 않습니다. 이 시험에는 Android Keystore, 실제 기기 검색 및 삼성 펌웨어가 포함되지 않습니다. 시험 결과만으로 이전 연결 중단의 원인을 확정할 수 없습니다.

아래 명령은 소스 루트에서 JDK 17과 임시 시험용 인증서로 연결 검사를 재현합니다. 실제 서명 키나 기기 키를 사용하지 마세요.

~~~powershell
.\test-core.ps1
$fixture = Join-Path $env:TEMP ("goyo-" + [guid]::NewGuid() + ".p12")
try {
    keytool -genkeypair -alias mock -dname CN=localhost -keyalg RSA -keysize 2048 -storetype PKCS12 -keystore $fixture -storepass testpass -validity 1
    javac -encoding UTF-8 -cp build/core-tests -d build/core-tests qa/ConnectionTest.java
    java -cp build/core-tests kr.smsm.goyo.ConnectionTest $fixture
} finally {
    if (Test-Path -LiteralPath $fixture) { Remove-Item -LiteralPath $fixture }
}
~~~

## 이전 버전의 페어링 인증 실패 재현

Conscrypt 2.5.2의 TLS 1.3 클라이언트와 로컬 모의 서버에서 개인 키를 내보낼 수 없는 상황을 모사했습니다. TLS가 이미 계산한 서명 블록에 대해 RSA/ECB/NoPadding 연산을 요청했습니다. 테스트용 키 공급자가 이 연산을 거부하면 SSLHandshakeException이 발생했고 허용하면 정상 코드 승인과 잘못된 코드 거부를 확인했습니다. 이 실험은 갤럭시 하드웨어의 키 저장소를 직접 실행한 결과가 아닙니다.

신규 키는 서명·검증 목적을 유지하고 TLS에서 수행한 해시와 패딩을 다시 적용하지 않도록 DIGEST_NONE과 ENCRYPTION_PADDING_NONE을 추가로 허용합니다. 기존 페어링 키와 원래 설정값은 보존합니다. 앱은 인증 코드를 저장하거나 원시 예외 메시지를 화면에 노출하지 않습니다.

- [Android 키 생성 설정](https://developer.android.com/reference/android/security/keystore/KeyGenParameterSpec.Builder)
- [Conscrypt 개인 키 서명 처리](https://android.googlesource.com/platform/external/conscrypt/+/3870d069dd545af30abdd25383a30fd95c356a66/common/src/main/java/org/conscrypt/CryptoUpcalls.java)

<img src="diag.png" width="30%" alt="모의 TLS 오류 안내">

## 실제 휴대폰에서 남은 검증

- 이 APK를 실제 갤럭시에 설치하거나 해당 기기의 설정을 변경하지 않았습니다. Android 17의 주변 기기 권한, 기기 내부의 mDNS 검색, Android Keystore 인증, 무선 디버깅 승인과 알림 답장은 실기기에서 함께 검증해야 합니다.
- 설정값 0은 앱이 확인하는 기술적 결과입니다. 삼성 기본 카메라가 그 값을 반영하는지, 실제로 소리가 나지 않는지는 진동·무음 모드에서 별도로 확인해야 합니다.
- 갤럭시에는 삼성 전용 설정 항목이 있습니다. 사용 기종과 펌웨어에서 지원될 것이라는 보장은 없습니다. 자동 검색이 실패하면 수동 포트 입력을 시험할 수 있습니다.
- 앱은 시스템 설정 변경에 필요한 디버깅 권한을 사용합니다. 테스트용 앱의 일반 배포와 광고 탑재 전에 구현과 보안을 별도로 검토하세요. 자체 구현한 페어링 연산은 독립적인 암호 보안 감사를 거치지 않았습니다.

## 연결과 복원 설계

- 명령은 현재 사용자의 `csc_pref_camera_forced_shuttersound_key` 항목에 대한 조회·0 설정·1 복원·항목 삭제 네 가지로 한정됩니다. 임의 명령 입력, 임의 주소, 시스템 권한 자동 승인, 루팅, 디버깅 자동 활성화는 포함하지 않았습니다.
- 이 휴대폰의 Wi-Fi 주소와 루프백 주소만 연결 후보로 씁니다. TLS 직전에도 소켓의 출발지와 목적지가 같은지 확인합니다. 디버깅의 자체 서명 인증서에 일반 웹 인증서 체인 검증을 적용하지 않으므로 신뢰하는 환경에서만 사용하세요.
- 개인 키는 Android Keystore에 생성합니다. 조회 결과를 저장한 뒤 변경하고 다시 읽어야만 완료로 처리합니다. 45초가 지나면 연결을 닫고 중단합니다. 페어링 코드와 설정 명령 출력을 파일에 기록하지 않습니다.
- 앱의 기본 버전은 카메라·마이크·사진·접근성·일반 시스템 설정 쓰기 권한을 요청하지 않습니다. Wi-Fi를 통한 기기 자체 연결, 알림, 단기 포그라운드 서비스에 필요한 권한만 선언합니다.

## 화면 예시

<p>
<img src="setup.png" width="30%" alt="최초 연결 안내">
<img src="manual.png" width="30%" alt="수동 포트 입력">
<img src="error.png" width="30%" alt="연결 오류">
</p>
<img src="wide.png" width="82%" alt="폴드 내부 화면을 위한 좌우 배치">

`test-core.ps1`은 제공하는 JVM 검사 38건을 실행합니다. `qa/ScreenTest.java`는 Robolectric 4.16.1, JUnit 4.13.2, API 35, 네이티브 그래픽 환경에서 사용한 테스트 코드입니다. 화면 결과용 `work` 폴더가 필요합니다. QA 전용 파일은 설치 앱에 포함하지 않습니다.
