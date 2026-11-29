# Lyrics Auto — personal privacy fork

A local fork of [7x Lyrics by 7X Devs](https://github.com/c9hama/7x-Lyrics), based on
commit `c044c376bbd560f06a2e865ff0cfe5c2cb0822ef` (application source matches v0.0.7).
Modified on 2026-11-29. Original GPL-3.0 licence and attribution retained.

## Experience

Keeps the upstream native Android lyrics renderer: large synced lyrics, album-art colours,
blurred backdrop, karaoke highlighting, right-to-left text, scrolling, tap-to-seek,
playback controls, per-song timing offsets, text sizes and phone tap-to-sync editor.
The landscape phone player uses the shared renderer, with settings beneath the artwork.
The working name is Lyrics Auto, with a separate app ID (`com.jofin.lyricsauto`).
It installs alongside the original rather than replacing it.

This first version omits the experimental browser/video UI and microphone. The upstream
updater is removed: this fork must never fetch or install upstream releases over itself.

## Player layout (0.2.0)

The phone player fills the screen. Scroll the artwork column for appearance, timing and
privacy settings; the lyrics stay in place. The timing editor uses the same dark styling.
Use **Fullscreen lyrics** in the artwork column (or **Fullscreen** on the car screen)
for larger lyrics without artwork or playback controls. **Exit fullscreen** restores
the player; Android Back also exits on the phone. Lyric taps still seek and drags scroll.
There is no double-tap shortcut or automatic inactivity transition. Mode changes ignore
repeat taps for 500 ms to prevent a repeated trigger from reaching a lyric behind it.

## English-letter lyrics

Enabled by default in Settings → Lyrics in English letters. Turn it off to restore the
original script on both displays. Uses Android's bundled ICU romanization offline; no
new permissions or network service. Requires Android 10+ (API 29).

The display conversion preserves line times, instrumental breaks and original saved text.
Malayalam and English/Latin-script words stay unchanged, including mixed-language lines. Conversion runs off the UI thread and is cached.
Supported-script output is romanization, not translation or guaranteed phonetic transcription.
Unwritten vowels, contextual pronunciations, dialects and unsupported scripts may not be
rendered accurately; unsupported/failed conversions retain the original text. The editor
continues to use original lyrics so saving does not overwrite them with generated text.

## Privacy changes

- Filter media controllers to the official YouTube Music package **before** registering
  callbacks or reading metadata. Other players and their queues are ignored.
- Online lyrics are **off by default**. Enable “Look up lyrics online” on the phone to
  send current song titles/artists to YouTube Music, LRCLIB and LyricsTranslate.
  Those providers see your IP address. Revocation prevents subsequent requests;
  requests already sent cannot be recalled.
- Queue prefetch is disabled. Offline use supports cached lyrics and pasted tap-to-sync lyrics.
- Explicit manifest-merger removals for storage and phone-state permissions.
- No browser, microphone, telemetry or remote update jobs in this fork.
- No backups and no cleartext HTTP. Pasted lyrics links must be HTTPS on LyricsTranslate;
  redirects are disabled for that client.
- Legacy Android Auto SDK is pinned to a commit and SHA-256. This does not audit its internals.

Android notification-listener access is still broad at OS level. Filtering our code does
not narrow the permission. The legacy projection SDK and installer-origin workaround remain;
Android Auto may hide the app or break compatibility. This is **not** a safety certification
or a verified installation for a Hyundai i20. Test while parked; do not read lyrics while driving.

## Build

Requires Java 17 and Android SDK platform 36 / build-tools 36.0.0.
Set `sdk.dir` in ignored `local.properties` to your SDK path.

```sh
sh tools/fetch-aauto.sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
```

The legacy SDK is downloaded separately because upstream identifies it as non-redistributable.
Its licence and Android Auto compatibility remain caveats for distribution.
Release builds are unsigned by Gradle: sign locally with your own key (never commit a key).
Do not distribute a debug-signed APK as a production release.

## Install and test

1. Confirm normal Android Auto works with the phone and car over USB.
2. Install the signed personal build on the phone. Keep Play Protect on.
3. Read the notification-access explanation before granting access.
4. Enable online lyrics only if you accept the disclosed song-metadata requests.
5. Use “Install for Android Auto” to reinstall this same APK; enable Android Auto's
   developer “Unknown sources” setting if required by the legacy integration.
6. Revoke the phone's per-app “Install unknown apps” permission after setup.
7. Test while parked. No rooting, firmware flashing or vehicle-control changes are involved.

## Verification limits

Unit tests and a compiled-APK permission audit are necessary but do not prove security.
A phone/car runtime test and visual check must still be completed before regular use.
The app has no built-in parked-only enforcement. Source is supplied so changes remain reviewable.

See [upstream README](docs/UPSTREAM-README.md) for the original project, and [LICENSE](LICENSE).
