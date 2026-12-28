<p align="center">
  <img src="TMessagesProj/src/main/res/drawable-nodpi/server_novagram.png" width="96" alt="NovaGram Android">
</p>

<h1 align="center">NovaGram Android</h1>

<p align="center">
  Unofficial Telegram client for Android based on <a href="https://github.com/DrKLO/Telegram">Telegram for Android v13.4.6</a> with <code>NovaGold</code> / <code>NovaAmber</code> themes, Chat Vault, offline cache, and built-in GitHub Releases updates.
</p>

<p align="center">
  <a href="https://github.com/afis297/novagram-android/releases/latest"><img src="https://img.shields.io/github/v/release/afis297/novagram-android?label=release&labelColor=231d12&color=d4a843" alt="Latest release"></a>
  <a href="https://github.com/DrKLO/Telegram"><img src="https://img.shields.io/badge/base-v13.4.6-d4a843?labelColor=231d12" alt="Base v13.4.6"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--2.0%2B-d4a843?labelColor=231d12" alt="License: GPL-2.0+"></a>
  <a href="https://github.com/afis297/novagram-desktop"><img src="https://img.shields.io/badge/companion-Desktop-d4a843?labelColor=231d12" alt="NovaGram Desktop"></a>
</p>

<p align="center">
  <strong>English</strong> | <a href="README-RU.md">Русский</a>
</p>

## Features

- Client-side **E2EE** over regular chats (Curve25519 + ephemeral keys + AES-GCM, keys protected in Android Keystore; separate from MTProto Secret Chats)
- `NovaGold` and `NovaAmber` themes (including dark/AMOLED variants) and 9 SVG launcher icon variants
- NovaGram settings with a "Beyond Telegram ToS" section
- Deleted and edited message retention with per-chat, profile, and topic rules plus quick exceptions in the chat list menu
- Ghost mode (including per-account rules)
- Chat Vault with PIN/biometric lock, chat list and notification hiding, and offline cache exclusion
- Offline chat cache and preloader (including topics) with readable stubs for uncached media
- Increased local limits for saved GIFs and favorite stickers (up to 10,000) with a warning when exceeding Telegram limits
- Local Telegram Premium, Zalgo filter, WSOLA voice anonymizer/filter (9 modes), built-in `TinyASR` + optional Groq/Whisper STT, and translator (Google / DeepL / LLM)
- Built-in `tg-ws-proxy`, Cloudflare proxy, and MTProto proxy manager
- LAN sync for tags, history, and settings with [NovaGram Desktop](https://github.com/afis297/novagram-desktop) via QR / Wi-Fi (proxy secrets excluded)
- Built-in GitHub Releases updater and "Trust & version" screen

And more — full list in [FEATURES.md](FEATURES.md) (Russian).

## Downloads

| Source | Contents |
| --- | --- |
| [GitHub Releases (latest)](https://github.com/afis297/novagram-android/releases/latest) | Signed stable APK and `SHA256SUMS` |
| [GitHub Releases (prerelease)](https://github.com/afis297/novagram-android/releases) | Signed test builds tagged `v*t` |
| [GitHub Actions](https://github.com/afis297/novagram-android/actions) | Debug APK (`workflow_dispatch`, different signature) |

### Installation & Updates

```bash
sha256sum -c SHA256SUMS
apksigner verify --print-certs NovaGram-Android-v*.apk
```

- Switch between stable and test channels, check for updates, and install from NovaGram settings: APK and `SHA256SUMS` are fetched over HTTPS, verified, and passed to the Android installer.
- Debug APKs from Actions Artifacts use a separate signing key and cannot install over a signed release.
- Check version, git commit, UTC build time, APK SHA-256, and signing certificate fingerprint in **NovaGram Settings → Trust & version**.

## Versioning

Format: `<upstream>.<N>[t]`, git tag `v<version>` (for example, `v13.4.6.3t` is a signed test prerelease, `v13.4.6.3` is a stable release). Stable releases ship every 2–4 weeks after 3–5 days of testing; critical fixes ship immediately.

## Building from Source

```bash
git clone --recursive https://github.com/afis297/novagram-android.git
cd novagram-android
./gradlew :TMessagesProj_AppStandalone:assembleAfatStandalone
```

Output APK: `TMessagesProj_AppStandalone/build/outputs/apk/afat/standalone/app.apk`.  
Signing credentials and `TELEGRAM_APP_ID` / `TELEGRAM_APP_HASH` are provided via `local.properties` (gitignored), `-P` flags, or environment variables (GitHub Actions Secrets in CI).

## License & Credits

Licensed under **GPL-2.0+** ([LICENSE](LICENSE)), matching [Telegram for Android](https://github.com/DrKLO/Telegram).  
Not affiliated with Telegram; users are responsible for complying with Telegram's Terms of Service.

Based on [Telegram for Android](https://github.com/DrKLO/Telegram) and [OwpenGram Android](https://github.com/owpengram/owpengram-android-client). Also incorporates work from [Nagram](https://github.com/NextAlone/Nagram), [Forkgram](https://github.com/Forkgram/TelegramAndroid), and other open-source Telegram forks.
