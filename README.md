# CatTracker

CatTracker is a local GPS monitoring system for wearable trackers built around
the Seeed Studio XIAO ESP32C3 and the Grove GPS Air530Z. Each tracker reads its
GNSS position, sends it over 2.4 GHz Wi-Fi to a lightweight local server, and
can be monitored from a web dashboard or an Android app.

## Main components

Each tracker uses the following main parts:

| Quantity | Component | Purpose |
| --- | --- | --- |
| 1 | Seeed Studio XIAO ESP32C3 | Runs the firmware, connects to Wi-Fi, and includes Li-Po charging support |
| 1 | Grove GPS Air530Z with GNSS antenna | Provides latitude, longitude, time, satellite count, and HDOP |
| 1 | 3.7 V Li-Po battery, approximately 650 mAh | Powers the tracker while it is worn |
| 1 | 2.4 GHz U.FL antenna | Provides the XIAO Wi-Fi/Bluetooth radio link |

Two complete trackers therefore require two of each component. Short wires,
matching battery connectors, heat-shrink tubing, and a suitable enclosure are
also required for final assembly.

## Repository layout

- `firmware/`: shared Arduino firmware and a safe configuration example;
- `server/`: FastAPI API, SQLite database, and web dashboard, packaged with
  Docker;
- `android-app/`: Android application that dynamically displays every tracker
  returned by the server and warns about stale or distant positions.

Real tracker configurations contain a Wi-Fi SSID, Wi-Fi password, server URL,
and API token, so they are excluded from Git. To create one, copy
`firmware/TrackerExample/TrackerExample.ino`, give the folder and `.ino` file
the same new name, and replace the example values.

See the README in each project directory for setup and usage instructions.
