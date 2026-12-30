# Stillbell

A meditation timer for Android. Choose a length, sit, hear a bell. No account, no ads, no internet permission.

"Stillbell" and the package name `app.stillbell` are working names. The package name can never change once the
app is on Google Play, so settle it before the first upload.

## What it does

- Timer from 1 to 180 minutes, with quiet time to settle in first
- Separate bells for the start, for intervals and for the end, each with a preview
- Streak, calendar and list of sits, with undo
- Optional: writes each sit to Health Connect as a mindfulness session
- Three complete looks: Ink, Horizon and Mala (Settings > Look)

## How it works

**A sit is one continuous audio stream**, silence included (`SessionPlan`, `SitMediaSource`). The audio clock does
the timing, so a bell cannot be late because the phone dozed off. It also means the headphone amplifier does not
switch on and off around each bell, which on many headphones is audible as a click or a rise in hiss. If a phone is
so overloaded that the audio stutters, `SitService` catches up with the system clock during the next silence, so 20
minutes stay 20 minutes.

- `core/` plain Kotlin: the timeline of a sit, streaks, settings
- `playback/` the Media3 service that plays a sit, and the client the UI talks to
- `data/` Room for sits, DataStore for settings, `SitRecorder` for recording a sit exactly once, even after a crash
- `health/` Health Connect, write only
- `ui/look/` one package per look. To drop a look, delete its package and its entry in `LookId`

Other choices worth knowing: audio focus is held only while a bell rings, so music from another app ducks and carries
on. Unplugging headphones does not pause the timer, because a sit whose end bell never comes is worse.

## Bells

`tools/audio/build_bells.py` rebuilds every bell from source and fails if one does not start and end in digital zero.

- `bellclean.py` removes the noise floor of a recording. It learns the noise from the quietest second, follows each
  partial until it sinks into the noise, then lets it keep falling at its own rate. It works on any struck bell. It can
  also take out bumps and handling noise, because ringing metal only ever gets quieter.
- `tingsha.py` models the tingsha, the one bell without a recording clean enough to use.

To add a bell: put it in `build_bells.py`, run it, and add an entry to `Bell.kt` (a test checks that the lengths match).

    pip install numpy scipy soundfile
    git clone --depth 1 https://github.com/sgossner/VCSL sources/vcsl
    # and the wav files of https://zenodo.org/records/25522840 into sources/jambati
    python3 tools/audio/build_bells.py sources app/src/main/res/raw

## Build and test

    ./gradlew testDebugUnitTest          # unit, playback and screen tests
    ./gradlew verifyRoborazziDebug       # compares every screen with app/src/test/screenshots
    ./gradlew lintDebug
    ./gradlew assemblePreview            # optimised build, installable for testing
    ./gradlew bundleRelease              # for Google Play, needs keystore.properties

## Before the first release

- Settle the name and package name
- Create an upload key and `keystore.properties`
- Publish `PRIVACY.md` at a public address: Google Play and Health Connect both ask for it
- In the Play Console: the Health apps declaration (writes mindfulness sessions) and the foreground service
  declaration (media playback)

## Licences

The singing bowls are recordings by Dmytro Hontarenko (JAMBATI) under CC BY 4.0, so the credit in Settings has to stay,
see `licenses/sounds.md`. The gongs and the chime come from the Versilian Community Sample Library (CC0). Fonts are
under the SIL Open Font License, see `licenses/`.
