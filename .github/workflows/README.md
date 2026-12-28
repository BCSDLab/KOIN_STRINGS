# workflows

PR 검사와 플랫폼별 생성물 갱신·반영 자동 PR 워크플로를 둡니다.

## PR 검사

`check.yml`은 `strings/**`, `generator/web/**`, `generator/common/**`, `.github/workflows/check.yml`이 바뀐 PR에서 실행합니다.

- `web`: Node.js 22, Java 17, Kotlin 1.9.0을 설치하고 `generator/web`의 `npm ci`, `npm test`, `npm run test:common`을 실행한 뒤 모든 `strings/*.yaml`, `strings/*.yml`을 실제로 변환합니다. `npm test`는 Node 전용 단위 검사이고, `test:common`은 Kotlin으로 공통 규칙을 한 번 내보내 실제 언어·원본 언어·타입·플랫폼·메타 필드와 웹 생성기의 출력 및 검증을 대조합니다. 웹 출력 언어는 공통 언어 중 `ko-KR`, `en-US` 두 개만 사용합니다. 로컬 연동 검사에도 Java 17과 Kotlin 1.9.0의 `kotlin` 명령이 필요하며, 첫 실행에는 SnakeYAML 의존성을 내려받습니다. 생성 결과는 `$RUNNER_TEMP/web-out`에만 씁니다. 다른 job에 의존하지 않으므로 YAML 변경이 없는 공통 규칙·생성기·설정·테스트 PR에서도 실행합니다.
- `changes`: 삭제되지 않은 변경 `strings/*.yaml` 목록을 구합니다. `.yml`은 기존 Android 검사 대상이 아닙니다.
- `validate`: 변경된 `.yaml`이 있을 때만 같은 파일 안의 중복 키, `ko-KR` 공백, `params` 타입, 언어별 자리표시자와 `params` 일치, `platforms` 값을 검사합니다.
- `android`: 변경된 `.yaml`이 있고 `validate`를 통과한 뒤에만 실행합니다. Android 리소스 이름과 KOIN_ANDROID 경로 매핑을 검사하고 임시 경로에 시험 생성합니다.

## 생성물 갱신

`publish.yml`은 `strings/**`, `generator/android/*.kts`, `generator/common/*.kts`, `generator/web/**`가 `main`에 반영되면 플랫폼별 재사용 워크플로를 호출합니다. 수동 실행에서는 `platform`으로 `all`(기본값), `android`, `web`을 고릅니다.

- `publish-android.yml`: Kotlin 생성기로 `generated/android/`를 비운 뒤 다시 만듭니다. `bot/generated-android` → `main` PR에는 해당 경로의 변경만 담습니다.
- `publish-web.yml`: 두 개의 job으로 동작합니다.
  - `generate`: Node 생성기(`generator/web/web.mjs`)로 `strings/` 전체의 웹 키를 `generated/web/`에 다시 만든 뒤 `bot/generated-web` → `main` PR을 생성합니다.
  - `sync-bcsd-united`: `BCSD_UNITED_PR_TOKEN` 시크릿이 설정되어 있으면 `BCSDLab/BCSD_united`(`develop`)를 체크아웃해 `apps/web/src/static/messages/`를 다시 생성하고 `BCSD_united`의 `oxfmt` 버전·설정으로 포맷팅한 뒤 `bot/koin-strings-web` → `develop` PR을 생성합니다. 시크릿이 없으면 안내 메시지를 남기고 건너뜁니다.

이 저장소 내부 생성물 PR(`bot/generated-android`, `bot/generated-web`)을 만들려면 **Settings → Actions → General → Workflow permissions**에서 **Allow GitHub Actions to create and approve pull requests**를 켜야 합니다. 조직 정책에서 PR 생성을 막으면 관리자 설정 변경이 필요합니다. 자동 승인·자동 머지는 하지 않습니다.

`BCSD_united` 자동 PR을 활성화하려면 이 저장소 **Settings → Secrets and variables → Actions**에 `BCSD_UNITED_PR_TOKEN` 시크릿을 등록해야 합니다. `BCSDLab/BCSD_united` 저장소의 **Contents (Read and write)**, **Pull requests (Read and write)** 권한을 가진 Fine-grained PAT(또는 동일 권한의 GitHub App 토큰)를 사용합니다.

KOIN_iOS, KOIN_ANDROID로의 반영이나 해당 저장소에 PR 만들기는 아직 자동화하지 않았습니다.

## TODO

- [ ] 키가 `glossary.md` 단어 목록을 따르는지 검사
- [ ] 공통 검사에서 `desc`가 비어 있지 않은지 검사
- [ ] 번역이 빈 키 목록을 경고로 알리기
- [x] 웹 화면 리소스화 이후 생성물 갱신 자동 PR 연결 (`publish-web.yml` — `generated/web/` + `BCSD_united`)
- [ ] KOIN_iOS, KOIN_ANDROID 저장소 반영 규칙과 PR을 만들 토큰 또는 GitHub App 정하기
