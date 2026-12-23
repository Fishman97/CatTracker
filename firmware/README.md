# Tracker firmware

Each device uses a tracker-specific Arduino sketch based on
`TrackerExample/TrackerExample.ino`.

All tracker sketches include the shared implementation in
`sketch_aug3a/sketch_aug3a.ino`. A device-specific sketch defines the tracker
name, Wi-Fi credentials, server address, and API token.
It also defines the hexadecimal display color shared by the tracker card and
map marker.

Real tracker files are excluded from Git because they contain credentials.
`TrackerExample/TrackerExample.ino` documents every required setting without
including private values. To add a tracker:

1. Duplicate the `TrackerExample` directory.
2. Give the new directory and its `.ino` file the same name.
3. Update the six configuration constants at the top of the sketch. For remote uploads, follow the HTTPS steps below.
4. Open the sketch in Arduino IDE.
5. Select `XIAO_ESP32C3` and upload it to the matching board.

The Serial Monitor prints the tracker ID at startup so the installed variant
can be verified.

## HTTPS uploads

Keep the existing Wi-Fi settings if the tracker stays on its current network. Use the complete upload URL and add the public root CA certificate from a trusted source before the shared sketch include. Replace the placeholder with the full PEM certificate, including the boundary lines.

```cpp
#define CAT_SERVER_URL "https://tracker.example.org:8443/cattracker/api/locations"
#define CAT_TLS_ROOT_CA R"PEM(-----BEGIN CERTIFICATE-----
...complete base64 certificate...
-----END CERTIFICATE-----
)PEM"
```

The sketch refuses to compile for HTTPS without a root CA or for HTTP with a root CA. The secure client checks the chain and hostname. The sketch requests network time on connection, but certificate date checks depend on the ESP32 core configuration. Reflash each board when its settings or trusted root change. Expect HTTP 201 in the Serial Monitor after a fresh GPS fix.

## Reporting without a fix

After updating the backend, rebuild and flash each device-specific sketch to enable presence. While Wi-Fi is connected the firmware attempts a report every five seconds, even at startup without NMEA. It sends a position only with a valid fix younger than three seconds. Otherwise it sends an authenticated heartbeat with no coordinates. An older server rejects these heartbeats but continues to accept positions.
