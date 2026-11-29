# Hermes Lite

A small Android client for a [Hermes Agent](https://github.com/NousResearch/hermes-agent) you host yourself.
Connect in two minutes, then chat. Four screens, no account, no ads, no tracking.

Hermes Lite is an unofficial client. It is not made or endorsed by Nous Research.

## What it does

- **Chat** with streamed replies, the agent's thinking and tool calls, stop, and answers to approvals and questions.
- **Sessions**: recent sessions, search, pick up where you left off, rename, delete.
- **Bots**: every Hermes profile as a contact with its one ongoing chat.
- **Attachments**: pick images and files, or share them in from another app.
- **Notifications** when a reply finishes or the agent waits for you while the app is off screen.

It is a client only. Your server runs the agent, holds your data and calls the model providers you set up.

## Connect

1. Install Hermes Agent (tested on 0.23.5) and start the dashboard: `hermes dashboard --no-open`.
2. Set a dashboard username and password: `hermes dashboard password`.
3. Make the dashboard reachable from your phone. Tailscale is the simple route: install it on both devices and use the machine's tailnet address.
4. Open Hermes Lite, enter the address (for example `http://my-mac.tailnet.ts.net:9119`), username and password.

The app sends the password only to an address that answers as a Hermes dashboard. It is then kept on the device, encrypted with a key in the Android Keystore.

Plain HTTP is allowed because dashboards on a LAN or tailnet often have no certificate. On any other network, use HTTPS.

## Limits

- One server.
- A reply that finishes after the app is swiped away is not announced. There is no server push.
- A file other than an image is capped at 8 MB.
- Tested against Hermes Agent 0.23.5. The dashboard protocol is not a public API and can change between releases.

## Build

Needs JDK 17 or later and the Android SDK (platform 37).

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

One test runs a real turn against your server when `HERMES_URL`, `HERMES_USER` and `HERMES_PASS` are set, and is skipped otherwise.

### Release

Create an upload key once, outside the repository:

```bash
keytool -genkeypair -v -keystore ~/keys/hermeslite-upload.jks -alias upload -keyalg RSA -keysize 4096 -validity 10000
```

Then add `keystore.properties` at the project root (it is git-ignored):

```properties
storeFile=/absolute/path/to/hermeslite-upload.jks
storePassword=…
keyAlias=upload
keyPassword=…
```

`./gradlew :app:bundleRelease` writes the bundle to `app/build/outputs/bundle/release/`. Without `keystore.properties` the release build is debug-signed, which installs locally and is refused by Play.

## Design

Colours, spacing, radii and type sizes come from one token file, [`Tokens.kt`](app/src/main/kotlin/com/ssunday/hermeslite/ui/Tokens.kt), named after the Figma variables they mirror. The typeface is Pretendard.

## Credits

The dashboard protocol was worked out from the Hermes Agent source and from [Hermex](https://github.com/uzairansaruzi/hermex), the iOS client (MIT).

## Licence

MIT, see [LICENSE](LICENSE). Pretendard is under the SIL Open Font License 1.1, the icons are [Phosphor](https://phosphoricons.com) (MIT), and the libraries the app bundles are under Apache 2.0. The licence texts ship in the app under Settings → About.

[Privacy policy](docs/privacy.md)
