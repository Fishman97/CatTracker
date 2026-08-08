# CatTracker Android

Local Android application for monitoring any number of trackers on the same
Wi-Fi network as the server.

The Android application ID is `eu.pierami.cattracker`.

## Features

- Creates a card automatically for every `trackerId` returned by the server.
- Allows a tracker card to be long-pressed and hidden from live monitoring and
  alarms until that tracker sends a newer position.
- Refreshes the visible tracker list while the app is open, even when active
  monitoring is switched off.
- Shows tracker and phone locations on a map without permanent text labels.
- Shows a filtered, true-north-corrected direction cone around the phone marker
  while the live map is open.
- Uses the firmware-defined tracker color for both its card legend and map
  marker.
- Draws a thin recent trail behind each tracker on the live map.
- Allows live-map trails to be reset between outings without deleting the
  complete daily route history stored by the server.
- Provides a daily route-history screen with calendar, previous-day, and
  next-day navigation.
- Allows map zoom up to level 22 by enlarging OpenStreetMap's level-19 tiles.
- Focuses the phone once when the map opens, then preserves manual zoom and pan.
- Centers the map on a tracker when its card is tapped, while preserving the
  current zoom level.
- Provides a floating location button above the alarm control to center the map
  on the phone without changing the current zoom level.
- Extends the map behind the transparent Android navigation bar while keeping
  controls above the system gesture area.
- Shows a solid phone GPS accuracy radius and a dashed configured tracker-limit
  radius with a compact map legend.
- Starts monitoring automatically when the app opens.
- Uses a foreground service while audible alarms are enabled, so monitoring
  continues in the background and while the screen is off.
- Sounds an alarm when a tracker has not produced a new record within the
  configured interval, defaulting to 10 seconds.
- Provides a settings page for choosing the maximum tracker distance, with a
  default of 20 metres.
- Allows the missing-update alarm delay to be configured from 3 to 3600 seconds.
- Sounds an alarm when a tracker exceeds the configured distance from the phone
  GPS position.
- Shows an exclamation mark on each tracker card currently causing an alarm.
- Provides a bell switch over the map to mute alarm beeps without stopping live
  monitoring or hiding visual warnings while the app is visible. When muted,
  leaving the app stops the background service and removes its notification.
- Routes alarm beeps through Android's media stream, so the media volume keys
  control their loudness while the app is open.

To reduce false distance alarms, distance is evaluated only when the phone
reports a GPS accuracy of 25 metres or better. Stale updates are always checked.
The accuracy threshold is intentionally not unlimited: accepting a highly
uncertain phone position would make distance alarms unreliable.

## Local server

The server address is configured in:

```text
app/src/main/java/eu/pierami/cattracker/AppConfig.java
```

Reading tracker positions also requires the server's separate reader token.
Copy the local example before building:

```bash
cp \
  app/src/main/java/eu/pierami/cattracker/AppSecrets.java.example \
  app/src/main/java/eu/pierami/cattracker/AppSecrets.java
```

Then set `READER_API_TOKEN` in the generated `AppSecrets.java` to the same value
as `READER_API_TOKEN` in `server/.env`. The generated Java file is ignored by
Git and must never be committed. The write token used by tracker firmware is a
different credential and is not included in the Android app.

The Mac and phone must be connected to the same local network. The server
container must be running, and the Mac must remain awake.

## Build

Open `android-app` in Android Studio or run:

```bash
./gradlew assembleDebug
```

This workspace also provides a lightweight local build script:

```bash
./build-debug-apk.sh
```

The generated APK is written to:

```text
app/build/outputs/apk/debug/CatTracker-debug.apk
```
