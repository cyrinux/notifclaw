# NotifClaw

A tiny Android app (~60 KB, no dependencies) that forwards the phone notifications **you choose** to a [ZeroClaw](https://github.com/zeroclaw-labs/zeroclaw) agent through its gateway webhook, so your assistant can react to them.

- **Opt-in** (default): only the apps you tick are forwarded. With nothing ticked, nothing leaves the phone.
- **Opt-out**: every app is forwarded except the ones you tick.
- Runs in the background as a `NotificationListenerService`; the app does not need to stay open.
- One ZeroClaw session per app (`X-Session-Id: notifclaw-<package>`), so the agent keeps the context of a chat thread.
- Skips ongoing notifications (music, downloads), group summaries and empty ones; drops identical repeats within 2 minutes; retries 3 times on network or 5xx errors.
- No analytics, no third-party libraries, no backup of settings (`allowBackup=false`).

## What gets sent

```http
POST <url>/webhook?agent=<agent>
Authorization: Bearer <token>
X-Session-Id: notifclaw-com.example.chat
Content-Type: application/json

{"message": "<instruction>\n\nApp: Chat (com.example.chat)\nTitle: Bob\nText: are you home?\nPosted: 2026-12-11T14:54:30+01:00"}
```

The instruction is editable in the app. Any endpoint that accepts this shape works, not only ZeroClaw.

## Setup

1. Install the APK from [Releases](../../releases) (or build it, below).
2. Open NotifClaw → **Notification access…** → allow NotifClaw.
   On Android 13+ a sideloaded app may show this as greyed out: App info → ⋮ → **Allow restricted settings**, then try again.
3. Enter the gateway URL (e.g. `https://zeroclaw.example.com`), a bearer token paired with the ZeroClaw gateway, and the agent name (`default`).
4. Turn on **Forward notifications**, choose the mode, tick apps, and tap **Send test**. The status line shows the HTTP result (leave and reopen the app to refresh it).

### Keeping it alive

Android starts the listener on its own, but some vendors kill background apps aggressively. On Xiaomi/HyperOS, OnePlus, Samsung and similar:

- exempt NotifClaw from battery optimisation (Settings → Apps → NotifClaw → Battery → No restrictions), and
- on Xiaomi, turn on **Autostart** for it (the app has an **Autostart…** button).

Without Autostart, HyperOS refuses to bind the listener (`AutoStartManagerService: Reject service … NotifListener` in logcat): access shows as granted but nothing is forwarded. The app's status line says "Access granted but Android has not started the listener" in that case, and a background check every 15 minutes asks Android to rebind and posts a warning notification if it still is not running.

Over adb:

```sh
adb shell dumpsys deviceidle whitelist +dev.cyrinux.notifclaw
adb shell appops set dev.cyrinux.notifclaw 10008 allow   # HyperOS/MIUI Autostart
# Is the listener actually bound? (should print 1)
adb shell dumpsys notification | sed -n '/Live notification listeners/,/Snoozed/p' | grep -c notifclaw
```

Each delivery is logged under the `NotifClaw` tag (`delivered to …: HTTP 200` or `gave up on …`).

### Token

ZeroClaw's gateway accepts bearer tokens whose SHA-256 is listed in `gateway.paired_tokens`. Generate a dedicated one for the phone:

```sh
token="zc_$(openssl rand -hex 32)"
printf '%s' "$token" | sha256sum   # add this hash to paired_tokens
```

Keep the webhook reachable only from where you need it (a VPN such as Tailscale, or a reverse proxy rule for `POST /webhook` only).

## Privacy

Notifications can contain one-time codes, bank alerts and private messages. Prefer **opt-in** and tick only the apps your agent should see. Everything forwarded is processed by your agent and whatever model provider it uses.

## Build

Requires JDK 17 and the Android SDK (platform 35):

```sh
./gradlew testDebugUnitTest assembleRelease
```

or with Nix (also works on aarch64 Linux, where Google's x86_64 `aapt2` runs through qemu binfmt):

```sh
NIXPKGS_ACCEPT_ANDROID_SDK_LICENSE=1 nix-shell --run 'gradle --no-daemon testDebugUnitTest assembleRelease'
```

The release APK is signed with the key from `NOTIFCLAW_KEYSTORE`, `NOTIFCLAW_KEYSTORE_PASSWORD`, `NOTIFCLAW_KEY_ALIAS` and `NOTIFCLAW_KEY_PASSWORD` when set, otherwise with the local debug key.

## License

MIT
