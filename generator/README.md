# generator

`strings/`의 원본을 읽어 플랫폼별 문자열 파일을 만드는 생성기를 둡니다.

- `common/`: 언어 코드, 파라미터 타입, 플랫폼 값 등 공통 규칙
- `check/`: 플랫폼과 무관한 YAML 검사
- `android/`: Android 문자열 생성기와 테스트
- `web/`: 웹 문자열 생성기와 테스트. 실행 방법과 입출력 계약은 [web/README.md](web/README.md)에 있습니다.

## TODO

- [x] Android: 한국어(`values`)와 영어(`values-en`) `strings.xml` 생성. 다른 언어는 만들지 않음. 자리표시자는 `%1$d`, `%1$f`, `%1$s`
  - 기본은 이 저장소의 `generated/android/<영역>/`에 보관하고, `--android-out`을 주면 KOIN_ANDROID 모듈 경로(`resDirFor`)로도 만듭니다.
  - `main`에 머지되면 `publish.yml`이 `generated/android/`를 다시 만들어 PR로 올립니다. 수동 실행도 됩니다.
  - `android.main.kts`는 Android 전용 검사(리소스 이름, 경로 매핑)를 모두 돌려 오류를 모아 알리고, 통과했을 때만 변환합니다. 오류가 있으면 생성도 봇 PR도 만들지 않습니다.
- [ ] Android: KOIN_ANDROID에 `--android-out`으로 반영하는 자동 PR. 다른 저장소에 쓰므로 GitHub App 토큰이 필요합니다.
- [ ] iOS: 언어별 `*.lproj/Localizable.strings`와 코드 접근자 생성. 자리표시자는 `%1$ld`, `%1$@`
- [x] 웹: 한국어·영어 `locales/*.json`과 키·파라미터 타입 생성
- [x] 웹: PR에서 테스트·시험 생성
- [ ] 웹: 화면 리소스화 이후 `generated/web/` 갱신 자동 PR 연결
- [ ] 웹: BCSD_united에 생성물을 반영하는 자동 PR
