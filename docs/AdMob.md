# 고요의 광고 수익화

## 첫 버전의 선택

설치용 APK에는 광고·분석 SDK가 없습니다. 광고용 소스에는 사용 안내 하단에만 적응형 배너를 배치했습니다. 진행률은 실제 작업 단계가 바뀔 때 갱신하며 광고 표시를 위해 작업 시간을 늘리지 않습니다. 권한 안내, 코드 입력, 작업 대기, 오류, 완료 화면에는 광고를 요청하지 않습니다.

짧은 대기 화면에 노출되는 광고는 화면의 자체 콘텐츠가 부족하거나 사용자 조작을 방해할 위험이 있습니다. 안내를 실제로 읽는 사람만 배너를 보므로 노출 기회는 적습니다. 수익을 추정하려면 먼저 실제 사용량과 승인된 광고 노출 실적이 필요합니다. 유튜브 자동 재생은 넣지 않았습니다.

## 광고를 테스트할 때

1. Android Studio의 빌드 변형을 `sponsorDebug`로 바꾸거나 `gradlew.bat :app:assembleSponsorDebug`를 실행하세요. 광고 SDK와 UMP 동의 SDK를 Google Maven에서 받을 수 있어야 합니다. 현재 제공 파일은 광고 버전의 소스까지 포함하며 이 버전의 실제 빌드와 광고 게재는 미검증입니다.
2. Google의 공개 테스트 앱 ID는 `app/build.gradle`의 `admobApp`, 테스트 배너 ID는 `app/src/sponsor/java/kr/smsm/goyo/Sponsor.java`의 `BANNER`에 있습니다. 개발·검증에는 테스트 ID를 그대로 사용하세요.
3. 광고 버전의 패키지명은 `kr.smsm.goyo.sponsor`입니다. 기본 버전과 데이터 및 페어링 키를 공유하지 않습니다. 시험 기기에서는 한 번에 한 버전만 설정을 변경해 복원 기록이 섞이지 않도록 하세요.
4. 사용 안내에서 테스트 배너, 광고 동의 및 개인정보 옵션을 확인합니다. 광고를 불러오지 못해도 핵심 기능이 작동하는지 점검합니다. 실제 기기에서는 광고 SDK가 포함된 빌드에 디버깅 권한을 부여하기 전에 SDK와 앱 권한의 상호작용도 검토하세요.

## 실제 수익을 받으려면

1. [Google AdMob](https://admob.google.com/)에 본인 계정으로 가입하고 결제 프로필을 설정합니다. 계정에서 요청하는 본인·주소·세금·지급 정보를 등록합니다.
2. Android 앱과 배너 광고 단위를 만들고 앱 ID와 광고 단위 ID를 구분해 보관합니다. 출시 빌드에서만 본인 ID를 사용합니다. 실제 광고를 직접 클릭하지 마세요.
3. AdMob의 개인정보 보호 및 메시지 설정에서 해당 지역에 필요한 동의 메시지를 구성합니다. 개인정보처리방침, 데이터 공개, 광고 포함 표시와 스토어 정책을 검토합니다. 광고 SDK는 앱과 같은 보안 경계에서 실행되므로 배포 전 별도의 검토가 필요합니다.
4. 지원 스토어의 심사를 거쳐 공개한 다음 AdMob에 스토어 등록 정보를 연결합니다. Google Play와 Samsung Galaxy Store는 AdMob에서 지원하는 스토어입니다. 이 앱의 스토어 승인 여부는 확인되지 않았습니다.
5. AdMob에서 앱 인증을 요구하면 스토어에 등록된 개발자 웹사이트의 루트에 계정에서 발급하는 `app-ads.txt`를 올리고 인증을 요청합니다. Google은 현재 서드 파티 스토어에만 등록된 앱에는 해당 인증을 요구하지 않는다고 안내합니다.
6. 앱 준비 상태 검토와 승인 후 유효한 광고 실적에 따라 수익이 집계됩니다. 정산은 계정의 지급 조건에 따릅니다. 설치 횟수나 설정 버튼을 누른 횟수만으로 수익이 보장되지는 않습니다.

## 공식 안내

- [AdMob 시작 가이드](https://support.google.com/admob/answer/15948559?hl=ko)
- [지원 스토어 및 앱 준비 상태 검토](https://support.google.com/admob/answer/9989980?hl=ko)
- [app-ads.txt로 앱 인증](https://support.google.com/admob/answer/14538460?hl=ko)
- [Android 배너 광고](https://developers.google.com/admob/android/banner) · [동의 관리](https://developers.google.com/admob/android/privacy)
- [콘텐츠가 부족한 화면](https://support.google.com/publisherpolicies/answer/11112688?hl=ko) · [사용자 조작 방해](https://support.google.com/publisherpolicies/answer/11035030?hl=ko)
