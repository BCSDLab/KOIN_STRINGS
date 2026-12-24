# 웹 생성기

Node.js 22 이상에서 실행합니다.

```sh
cd generator/web
npm ci
npm test
npm run generate:web
```

기본 입력은 `strings/*.yaml`·`*.yml`, 출력은 `generated/web/`입니다.
다른 경로는 `npm run generate:web -- --input <입력 폴더> --output <출력 폴더>`로 지정합니다.

## 입력과 출력

- 원본 형식은 루트 README의 `{corner_name}` + `params: { corner_name: string }`입니다.
  시트 내보내기의 `[corner_name:string]`도 같은 자리표시자로 변환합니다.
- `locales/ko-KR.json`, `locales/en-US.json`: 키를 이름순으로 정렬한 flat JSON. 원본 키를 변경하지 않습니다.
- `keys.d.ts`: `StringKey`, 키별 인자 타입 `StringParams`, `StringResources`.
- `int`·`float`는 TypeScript `number`, `string`은 `string`이 됩니다.
- JSON에는 타입을 제외한 `{name}`만 남습니다. 줄바꿈과 특수문자는 JSON escaping으로 보존합니다.
- `platforms`가 없으면 포함하고, `web`이 없으면 제외합니다. 빈 목록·중복·잘못된 값은 오류입니다.
- 영어 번역이 없거나 비어 있으면 한국어를 사용합니다.
- 중복 키, 한국어·설명 누락, 변수 이름·횟수·타입 불일치, 잘못된 YAML은 실패합니다.
  모든 입력 검증을 마친 뒤 출력 파일을 씁니다.
- 생성기는 기존 파일을 덮어쓰지만 무관한 파일을 삭제하지 않습니다.

JSON은 특정 i18n 라이브러리에 종속되지 않는 `{name}` 템플릿입니다.
문자열 치환·언어 선택·`int` 정수 검사는 소비하는 웹 코드의 책임입니다.
타입 사용 예: `StringParams['dining__main__price__label']`.

## 자동화

- PR: `check.yml`에서 테스트와 전체 YAML의 웹 시험 생성을 실행합니다.
- 웹 생성물 갱신 자동 PR은 화면 리소스화 이후 연결합니다. 현재 `publish.yml`에는 웹 작업을 연결하지 않습니다.
- BCSD_united로의 전달과 화면 리소스화는 이 생성기에 포함하지 않습니다.
