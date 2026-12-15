# 외부 자료와 라이선스

SMSM이 작성한 앱 코드에는 루트의 MIT 라이선스를 적용합니다. 외부 도구, 플랫폼, SDK는 각 권리자의 별도 조건을 따릅니다.

- Gradle Wrapper 9.5.0은 배포판에서 생성했습니다. Gradle의 라이선스 및 고지는 이 폴더의 Gradle-LICENSE.txt와 Gradle-NOTICE.txt에 보존했습니다.
- 무선 디버깅 호환 구현은 [Android의 ADB 아키텍처](https://android.googlesource.com/platform/packages/modules/adb/+/refs/heads/main/docs/dev/adb_wifi.md), [페어링 메시지 구조](https://android.googlesource.com/platform/packages/modules/adb/+/refs/heads/main/pairing_connection/pairing_connection.cpp), [BoringSSL SPAKE2](https://boringssl.googlesource.com/boringssl/+/HEAD/crypto/curve25519/spake25519.cc)의 프로토콜과 공개 매개변수를 참고했습니다. 외부 ADB 실행 파일과 BoringSSL 소스는 앱에 번들하지 않았습니다.
- BoringSSL 프로토콜 참고 파일의 저작권 고지는 Copyright 2016 The BoringSSL Authors입니다. 관련 라이선스는 [Apache License 2.0](https://www.apache.org/licenses/LICENSE-2.0)입니다.
- [Android 공식 무선 디버깅 안내](https://developer.android.com/tools/adb) · [Android 17의 로컬 네트워크 권한](https://developer.android.com/privacy-and-security/local-network-permission) · [Android TLS 키 자료 내보내기](https://developer.android.com/reference/android/net/ssl/SSLSockets)
- [Samsung Members의 기기별 사용 사례](https://community.samsung.com/kr/conversations/s/s24-one-ui-9-0%EC%97%90%EC%84%9C-%EC%B9%B4%EB%A9%94%EB%9D%BC-%EB%AC%B5%EC%9D%8C-%ED%95%B4%EA%B2%B0/r1_39338489)는 사용자 게시물입니다. 삼성의 공식 호환성 보증은 없습니다.
- 광고 버전에서만 Google Mobile Ads SDK 및 User Messaging Platform을 의존성으로 참조합니다. SDK의 사용과 배포는 해당 서비스 약관을 따릅니다.
