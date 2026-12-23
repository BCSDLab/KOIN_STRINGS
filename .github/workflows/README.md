# workflows

PR 검사와 플랫폼 레포 자동 PR 워크플로를 둡니다.

## 워크플로

- `check.yml`: `strings/`가 바뀐 PR에서 바뀐 yaml만 검사합니다.
  - `validate`: 같은 파일 안의 중복 키, `ko-KR`이 비어 있는지, `params` 타입, 언어별 자리표시자가 `params`와 같은지, `platforms` 값
  - `android`: `validate`를 통과한 뒤에만 돕니다. Android 전용 검사(리소스 이름, KOIN_ANDROID 경로 매핑 누락)를 먼저 모두 돌리고, 통과하면 오류 없이 변환되는지 확인합니다.
- `publish.yml`: `main` 머지나 수동 실행으로 시작하고, 플랫폼별 워크플로를 호출합니다. 수동 실행에서는 `platform`으로 실행할 플랫폼을 고릅니다.
  - `publish-android.yml`: Android 문자열을 다시 만들어 `generated/android/`에 PR로 올립니다. 저장소 설정에서 "Allow GitHub Actions to create and approve pull requests"를 켜야 PR이 만들어집니다.

## TODO

- [ ] `check.yml`: PR마다 아래를 검사
  - [ ] 키가 `glossary.md` 단어 목록을 따르는지
  - [ ] 여러 파일에 같은 키가 있는지
  - [x] 언어별 자리표시자 이름·개수가 같은지, `params`에 타입이 있는지
  - [x] `ko-KR`이 비어 있지 않은지
  - [ ] `desc`가 비어 있지 않은지
  - [ ] 번역이 빈 키 목록을 경고로 알리기
- [ ] `publish.yml`: 머지되면 생성기를 돌려 BCSD_united, KOIN_iOS, KOIN_ANDROID에 자동 PR 보내기
- [ ] 플랫폼 레포에 PR을 만들 수 있는 토큰이나 GitHub App 정하기
