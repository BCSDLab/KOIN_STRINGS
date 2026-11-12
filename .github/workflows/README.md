# workflows

PR 검사와 플랫폼 레포 자동 PR 워크플로를 둡니다.

## TODO

- [ ] `check.yml`: PR마다 아래를 검사
  - 키가 `glossary.md` 단어 목록을 따르는지
  - 여러 파일에 같은 키가 있는지
  - 언어별 자리표시자 이름·개수가 같은지, `params`에 타입이 있는지
  - `ko-KR`과 `desc`가 비어 있지 않은지
  - 번역이 빈 키 목록을 경고로 알리기
- [ ] `publish.yml`: 머지되면 생성기를 돌려 BCSD_united, KOIN_iOS, KOIN_ANDROID에 자동 PR 보내기
- [ ] 플랫폼 레포에 PR을 만들 수 있는 토큰이나 GitHub App 정하기
