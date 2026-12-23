# CatTracker Android

Android application for monitoring trackers over a local network or a remote HTTPS connection.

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
- Shows a yellow warning triangle while waiting for GPS and a red exclamation mark for alarms in other states.
- Provides a bell switch over the map to mute alarm beeps without stopping live
  monitoring or hiding visual warnings while the app is visible. When muted,
  leaving the app stops the background service and removes its notification.
- Routes alarm beeps through Android's media stream, so the media volume keys
  control their loudness while the app is open.

To reduce false distance alarms, distance is evaluated only when the phone
reports a GPS accuracy of 25 metres or better. Stale updates are always checked.
The accuracy threshold is intentionally not unlimited: accepting a highly
uncertain phone position would make distance alarms unreliable.

## Server configuration

Copy the local configuration example before building:

```bash
cp \
  app/src/main/java/eu/pierami/cattracker/AppSecrets.java.example \
  app/src/main/java/eu/pierami/cattracker/AppSecrets.java
```

Set `SERVER_BASE_URL` to the final base URL without a trailing slash, for example `https://tracker.example.org:8443/cattracker` for a [remote server](../server/README.md#remote-https-access). The app appends the API paths and rejects redirects carrying credentials. Use HTTP only on a trusted LAN.

Set `READER_API_TOKEN` to the server's reader token. Keep the ignored `AppSecrets.java` and the built APK private. Never include the tracker write token in the app. Rebuild and reinstall after changing the URL or token.

## Build

Open `android-app` in Android Studio or run:

```bash
./gradlew assembleDebug
```

This workspace also provides a lightweight local build script:

```bash
./build-debug-apk.sh
```

Gradle writes `app/build/outputs/apk/debug/app-debug.apk`. The lightweight script writes `app/build/outputs/apk/debug/CatTracker-debug.apk`.

## Tracker status

Green means a recent valid fix. Yellow needs an explicit recent no-fix report. Red means no report for over 15 seconds from a presence-capable tracker. This measures communication with the server, not Wi-Fi association. A stale legacy location or an unreachable server gives unknown status. The map retains real positions only. Cards date the last position and withhold distance without a current fix.

The yellow triangle appears as soon as the tracker reports no fix. The independent missing-position alarm uses the configured delay since the last fix (or first contact before any fix), even when heartbeats continue. Hiding a tracker lasts until a new position, including when hidden before its first fix.

When GPS is lost, an existing distance warning remains attached to the last confirmed out-of-range record. The app identifies that warning as historical and shows no current distance. A new fix, a qualifying in-range measurement or a raised limit covering the recorded distance clears it. Both clients conservatively count the request round trip toward freshness.
