# generator

`strings/`의 원본을 읽어 플랫폼별 문자열 파일을 만드는 생성기를 둡니다.

## TODO

- [ ] Android: 언어별 `values-*/strings_koin.xml` 생성. 자리표시자는 `%1$d`, `%1$s`
- [ ] iOS: 언어별 `*.lproj/Localizable.strings`와 코드 접근자 생성. 자리표시자는 `%1$ld`, `%1$@`
- [ ] 웹: 언어별 `locales/*.json`과 키 타입 생성
- [ ] 공통: `platforms`에 없는 플랫폼은 빼고, 번역이 없으면 한국어를 넣고, 키를 이름순으로 쓰기
