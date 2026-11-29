# Hermes Lite — Hermes Agent 안드로이드 클라이언트 기획

내 서버에서 도는 [Hermes Agent](https://github.com/NousResearch/hermes-agent)를 폰에서 쓰는 앱.
무료, MIT 오픈소스, 광고·추적 없음. 서버는 제공하지 않는 클라이언트 전용 앱.

## 1. 참고 앱 분석

| | Hermex (iOS) | Hermes-Relay (Android) | hermex-android |
|---|---|---|---|
| 저장소 | uzairansaruzi/hermex | Codename-11/hermes-relay | ComputerByte/hermex-android |
| 스타 / 라이선스 | 1,950 / MIT | 462 / MIT | 90 / MIT |
| 배포 | App Store | Play 스토어 + APK | APK만 (프리뷰, 7월 이후 멈춤) |
| 연결 대상 | Hermes 대시보드 (`hermes dashboard`, 9119) | 대시보드 + 선택형 Relay 플러그인 | 구형 hermes-webui API |
| 기능 | 채팅, Bots, 음성, 파일·Git, Tasks, 칸반, 스킬·메모리, 푸시, 위젯 | 채팅, 음성, 관리 화면 전체, 터미널, 기기 제어, 데스크톱 CLI | 채팅, 프로젝트, Tasks, 파일, 위젯 |

가져올 점
- **연결 방식은 Hermex를 따른다.** 대시보드 주소 + 사용자명/비밀번호만으로 붙는다. 서버 플러그인도, 별도 API 키도 필요 없다.
- **Bots 모드는 Hermex 것이 원본이다.** Hermes Profile 하나가 봇 하나이고, 봇마다 이어지는 대화방("Bot Chat") 하나를 갖는 메신저형 받은편지함.
- Hermes-Relay는 기능이 너무 많아 설정이 복잡하다. **"2분 안에 연결, 화면 4개"가 Hermes Lite의 차별점.**

## 2. v1 범위

넣는 것
1. **서버 연결** — 주소 입력 → `/api/status` 확인 → 사용자명/비밀번호 로그인. 서버 1개.
2. **채팅** — 스트리밍 응답, 생각·툴콜 접이식 표시, 중지, 승인·질문 카드 응답, 마크다운·코드블록.
3. **세션** — 목록, 검색, 새 세션, 이어서 하기, 이름 변경, 삭제.
4. **Bots 모드** — 봇(Profile) 받은편지함, 봇별 1:1 대화.
5. **첨부** — 사진·파일 첨부, 다른 앱에서 공유하기로 받기.
6. **완료 알림** — 응답이 끝나거나 승인을 기다리면 로컬 알림.

뺀 것 (요청 오면 그때)
- 음성, 다중 서버, 파일·Git 브라우저, Tasks·칸반, 스킬·메모리 편집, 사용량, 위젯
- 봇 그룹방, 봇 생성·아바타 편집 (v1은 서버에 있는 Profile을 보여주기만)
- 오프라인 캐시, 브라우저(OAuth) 로그인, Cloudflare Access 헤더
- 서버 푸시 (hermex-push 릴레이 연동)

## 3. 화면 (4개)

1. **연결** — 주소 한 줄, 다음 단계에서 사용자명/비밀번호. 실패 시 원인별 한 줄 안내.
2. **홈** — 하단 토글 `Bots | Sessions`, 우하단 새 채팅 버튼, 상단 검색과 설정.
3. **채팅** — 메시지 목록, 입력창(첨부·전송/중지), 모델·Profile 선택 칩, 승인·질문 카드.
4. **설정** — 서버 정보, 알림, 테마(시스템/라이트/다크), 로그아웃, 오픈소스 고지.

## 4. 디자인

- 미니멀 모노톤: 흑백 바탕에 포인트 컬러 1개. 라이트/다크 모두.
- 말풍선은 내 메시지에만. 에이전트 응답은 풀폭 본문으로 읽기 편하게.
- 툴콜·생각은 한 줄 요약 행으로 접어 두고 탭하면 펼침.
- 큰 타이포, 넓은 여백, 선과 그림자는 최소. 엣지투엣지, 예측형 뒤로가기.
- Material 3 컴포넌트를 쓰되 색·모양 토큰만 교체 (커스텀 컴포넌트 최소화).

## 5. 기술

- Kotlin, Jetpack Compose, Material 3. minSdk 26, target은 Play 요구 최신.
- 네트워크: OkHttp (REST + WebSocket), kotlinx.serialization.
- 저장: DataStore(설정), Android Keystore로 암호화한 자격 증명.
- 마크다운 렌더러 라이브러리 1개. DI 프레임워크·Room 없음, 단일 모듈.
- 프로토콜: 대시보드 REST(`/api/status`, 로그인, `/api/sessions/{key}/messages`) + 게이트웨이 WebSocket
  (`session.create`/`session.resume`, `message.delta`, `reasoning.delta`, `tool.start`/`tool.complete`, `request.answer`).
  문서화된 공개 API가 아니라서 Hermex 소스(MIT)와 hermes-agent 소스를 기준으로 맞춘다.
- 테스트: 프레임 파서와 턴 상태 머신만 녹화한 프레임 픽스처로 단위 테스트.

## 6. 단계

| 단계 | 내용 | 끝났다는 기준 |
|---|---|---|
| M0 | 프로토콜 스파이크 | 실서버에 로그인해 메시지 1개를 스트리밍으로 받음 |
| M1 | 연결 + 채팅 | 승인·질문·중지까지 폰에서 한 턴 완주 |
| M2 | 세션 + Bots | 목록에서 이어가기, 봇 1:1 대화 |
| M3 | 첨부 + 알림 | 사진 첨부 전송, 백그라운드 완료 알림 |
| M4 | 다듬기 + 출시 | 아이콘·스크린샷·개인정보처리방침, 프로덕션 출시 |

## 7. 위험과 미정

- **프로토콜 변동.** Hermes 버전마다 프레임이 바뀐다. Hermex는 테스트한 hermes-agent 커밋을 고정해 둔다. 같은 방식으로 최소 지원 버전(0.22.3 이상 예상)을 정한다.
- **Bots 호환.** "Bot Chat" 규칙은 Hermex·Hermes Desktop의 약속이다. M2에서 실서버로 같은 대화방이 열리는지 확인해야 한다.
- **완료 알림의 한계.** 서버 푸시가 없으므로 실행 중인 턴 동안만 포그라운드 서비스로 연결을 유지한다. 앱이 완전히 종료된 뒤 끝난 응답은 알리지 못한다. 필요하면 v2에서 hermex-push 연동.
- **Play 정책.** 기존 개발자 계정으로 올리므로 비공개 테스트 의무는 없다. LAN용 HTTP 허용(cleartext)과 포그라운드 서비스 유형 신고가 필요하다.
- **이름.** "Hermes"는 Nous Research의 제품명이다. "Hermes Lite"는 공식 라이트판으로 읽힐 수 있어 Play 사칭 정책에 걸릴 여지가 있다. 스토어 설명 첫 줄과 앱 설정 화면에 비공식 클라이언트임을 밝힌다. 동명의 무선(SDR) 프로젝트 Hermes-Lite가 있어 검색 결과가 섞인다.
