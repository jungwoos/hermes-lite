# Play Store listing

Fill-in material for the Play Console. Nothing here is published until you paste it there.

## Title (30 characters max)

Hermes Lite

## Short description (80 characters max)

- en: A simple client for the Hermes Agent you host yourself. Unofficial.
- ko: 내 서버의 Hermes Agent를 쓰는 간단한 클라이언트. 비공식 앱.

## Full description

### English

Hermes Lite is an unofficial client for Hermes Agent. It is not made or endorsed by Nous Research.

Run your own Hermes Agent, then talk to it from your phone. Enter your dashboard address, sign in, and chat. That is the whole setup.

• Chat with streamed replies, tool calls, and answers to approvals and questions
• Pick up any recent session, or talk to each of your profiles as a bot
• Attach images and files, or share them in from another app
• Get a notification when a reply is ready

Free and open source. No ads, no tracking, no account. The app talks only to the server you enter.

You need a Hermes Agent server (tested on 0.23.5) that your phone can reach, for example over Tailscale. The app does not provide one.

### 한국어

Hermes Lite는 Hermes Agent의 비공식 클라이언트입니다. Nous Research가 만들거나 보증한 앱이 아닙니다.

직접 운영하는 Hermes Agent를 폰에서 사용하세요. 대시보드 주소를 입력하고 로그인하면 바로 대화할 수 있습니다.

• 스트리밍 응답, 툴콜 표시, 승인과 질문에 답하기
• 최근 세션 이어서 하기, 프로필별 봇과 대화
• 사진과 파일 첨부, 다른 앱에서 공유받기
• 응답이 준비되면 알림

무료 오픈소스입니다. 광고, 추적, 계정이 없습니다. 앱은 입력한 서버에만 연결합니다.

폰에서 접속할 수 있는 Hermes Agent 서버(0.23.5에서 확인)가 필요합니다. Tailscale을 쓰면 간단합니다. 서버는 앱이 제공하지 않습니다.

## Category

Productivity (or Tools)

## Data safety form

- Data collected or shared with the developer or third parties: none.
- Data is sent only to a server the user configures. Play's form treats this as not collected by the developer.
- Encrypted in transit: depends on the user's server address (HTTPS yes, plain HTTP on a private network no). Answer honestly: "not always".
- Account deletion: no accounts.

## Foreground service declaration

- Type: data sync.
- Use: while the agent writes a reply, the app keeps its connection to the user's own server open so it can notify the user when the reply is ready. The service starts when the user sends a message and stops when that reply ends.
- A short screen recording of sending a message, leaving the app and receiving the notification is required with the declaration.

## Still needed from you

- Privacy policy URL: host `docs/privacy.md` (GitHub Pages works) and paste the address.
- Screenshots: at least two phone screenshots. Take them with demo sessions, not private ones.
- Feature graphic 1024×500 and the 512×512 icon export.
- Content rating questionnaire and target audience.
