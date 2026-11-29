# Player interaction decisions — 0.2.0

The phone player shares the car renderer and album-colour backdrop. The right 30%
contains a native artwork/settings scroll column; scrolling it never scrolls lyrics.
The safe content area respects the camera cutout while the backdrop fills the window.
The old settings entry point forwards into this column. Timing editing stays a
separate task with a matching dark palette and an explicit return action.

## Fullscreen

Use the dedicated Fullscreen lyrics action below phone artwork, or Fullscreen at
the top right of the car display. The larger lyrics view omits transport controls,
artwork and settings. Exit fullscreen restores the previous player layout. Android
Back on the phone first exits fullscreen, then returns a scrolled settings column
to the artwork, then leaves the activity.

No single/double-tap lyric gesture or inactivity timer toggles the mode. This avoids
conflicts with existing line seeking and unexpected changes while browsing. Mode
changes clear stale hit targets and ignore further canvas clicks for 500 ms. Touch
movement in either axis suppresses clicks; multi-touch suppresses clicks and flings.
This prevents identified gesture conflicts, but cannot guarantee against faulty
hardware touch input. Existing deliberate taps on lyric rows still seek playback.

## Languages

When English letters is enabled (default), Malayalam script is preserved, including
mixed-language lines and adjacent tokens. Other supported scripts are romanized on
the phone with Android ICU. Latin words and accents are preserved. Disabling the
setting restores all original scripts. Stored text and timings remain untouched.
This is transliteration, not translation; fallback text stays original when
conversion is unavailable or fails.

## Validation

Automated: 52 JVM tests, including Malayalam/Tamil mixed text, timing preservation,
converter fallback and privacy filtering. Release/debug compilation and Android
lint pass. Compiled release permissions match the existing allowlist; signature
verified with the existing personal release key.

Android 16 Pixel 6a emulator: player and fullscreen screenshots reviewed; artwork/settings
scrolling, fullscreen entry, rapid repeat entry, exit button and Android Back verified.
No AndroidRuntime crash was logged. Used synthetic demo music; live transport/seek and
the timing editor with a real song remain unverified on the target phone.

Manual checks to run on the target phone/car:
- No top toolbar or blank cutout band on the phone.
- Right column scrolls independently; settings remain legible with long titles.
- Fullscreen enter/exit never invokes seek; rapid repeated triggers are absorbed.
- Lyrics scroll and intentional tap-to-seek still work in both modes.
- Phone Back exits fullscreen, returns settings to artwork, then closes.
- Malayalam stays original; Tamil uses Latin letters; disabling restores Tamil.
- Android Auto layout, reconnect and launcher registration still work while parked.

## Refinement — 0.2.2

User feedback: the settings felt separate from the player, oversized text actions
dominated the artwork column, and scrolling stalled. The launcher icon should have
a white outer border, red inner disc, and faded lines around a highlighted lyric.

Replaced the two artwork actions with 48dp icon buttons (accessible names and
tooltips). Fullscreen exit is a native accessible icon button on the phone.
Settings are flat over the shared backdrop: text size, romanization, word highlight
and background motion first; timing next; connection/privacy, car setup and
diagnostics are disclosure rows. Privacy details remain beside the online toggle.

Phone rendering uses a hardware canvas, composites blurred background textures on
the GPU and paces animation requests. This removes software full-screen bitmap
scaling/uploads from the UI thread. Car rendering retains its software path.
Repeated identical visible-area updates no longer trigger redraws.

Pixel 6a Android 16: release installed; player/settings layout and fullscreen
entry/exit checked. Four-swipe gfxinfo samples: before 41/189 janky frames (21.69%),
after 0/209 (0%). These are short samples with changing live playback, not a
controlled benchmark or guarantee for every session. No new app runtime crash
observed during checks. Actual car display remains untested for this revision.

## Artwork shortcut — 0.2.3

Tapping phone artwork opens the official YouTube Music launcher activity. It does
not send playback commands or song data. Targeted package visibility allows the
launcher lookup; no permission was added. A missing/unavailable player shows a
short message. Artwork has ripple feedback, an accessible name and a tooltip.
Release build/lint/signature/manifest checks passed and the update was installed
on the Pixel 6a. End-to-end tap verification was not completed during phone use.

## Fullscreen transport and lyric playback — 0.2.4

A fullscreen tap or lyric scroll reveals a play/pause control next to the exit
icon for four seconds. It occupies the reserved top strip, outside lyric hit
areas. The revealing touch never invokes the newly shown control. The phone
button fades out and has an accessible Play/Pause label; car uses the same
visibility timer with a canvas control. Every new interaction renews the timer;
leaving fullscreen clears it. Release removes the timer callback.

Timed lyric rows now use a separate seek-and-play callback across phone, legacy
car and Car App Library hosts. It sends seekTo followed by play to the tracked
YouTube Music session, including when paused. Timeline taps remain seek-only.
Untimed plain lyrics still cannot seek to individual lines.

Build/lint and all 52 existing JVM tests passed. Emulator screenshots verified
fullscreen reveal and automatic hiding using synthetic music. Pixel 6a update
installed (0.2.4/code 8). Live paused YouTube Music playback and real car checks
were not performed while the user was using another phone app.
