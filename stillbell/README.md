# Stillbell

A meditation timer for Android. Choose a length, sit, hear a bell. No account, no ads, no internet permission.

"Stillbell" is a working name, and other meditation timers already use it. To rename the app, change `app_name` in
`strings.xml` and `applicationId` in `app/build.gradle.kts`, then the texts in this file and `PRIVACY.md`. The
`applicationId` can never change once the app is on Google Play, so settle it before the first upload. The Kotlin
package can stay as it is.

## What it does

- Timer from 1 to 180 minutes, with quiet time to settle in first
- Separate bells for the start, for intervals and for the end, each with a preview
- Streak, calendar and list of sits, with undo
- Optional: writes each sit to Health Connect as a mindfulness session
- Optional: Do Not Disturb while you sit (Android 10 and newer)
- Optional: a daily reminder, only on days without a sit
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
- `reminder/` the daily reminder, and the receiver that sets its alarm again after a reboot
- `ui/look/` one package per look. To drop a look, delete its package and its entry in `LookId`

**Do Not Disturb** is a rule of the app's own, which only switches while a sit plays, so the user's settings stay as
they are. It ends on pause as well. Should the app die during a sit, it switches the rule off on its next start, and an
alarm shortly after the planned end makes sure there is one.

Other choices worth knowing: audio focus is held only while a bell rings, so music from another app ducks and carries
on. Unplugging headphones does not pause the timer, because a sit whose end bell never comes is worse.

## Bells

`tools/audio/build_bells.py` rebuilds every bell from source and fails if one does not start and end in digital zero.

- `bellclean.py` removes the noise floor of a recording. It learns the noise from the quietest second, follows each
  partial until it sinks into the noise, then lets it keep falling at its own rate. It works on any struck bell. It can
  also take out bumps and handling noise, because ringing metal only ever gets quieter.
- `hearing.py` makes them equally loud to a person, not to a meter. It puts the response of phone speakers, Bluetooth
  boxes and headphones in front of two models of hearing (ISO 532-1 and ECMA-418-2). Phones count most. On a single
  kind of speaker a bell can be up to 4 phon off the average, which is little: 10 phon sound twice as loud.
- `tingsha.py` models the tingsha, the one bell without a recording clean enough to use.

To add a bell: put it in `build_bells.py`, run it, and add an entry to `Bell.kt` (a test checks that the lengths match).

    pip install numpy scipy soundfile mosqito
    git clone --depth 1 https://github.com/sgossner/VCSL sources/vcsl
    # and the wav files of https://zenodo.org/records/25522840 into sources/jambati
    python3 tools/audio/build_bells.py sources app/src/main/res/raw

## Build and test

    ./gradlew testDebugUnitTest          # unit, playback and screen tests
    ./gradlew verifyRoborazziDebug       # compares every screen with app/src/test/screenshots
    ./gradlew lintDebug
    ./gradlew assemblePreview            # optimised build, installable for testing
    ./gradlew bundleRelease              # for Google Play, unsigned without keystore.properties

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
