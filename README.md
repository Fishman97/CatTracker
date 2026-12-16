# CatTracker

CatTracker is a self-hosted GPS monitoring system for wearable pet trackers. A Seeed Studio XIAO ESP32C3 reads an Air530Z GNSS module and sends positions over 2.4 GHz Wi-Fi to a lightweight server. Use the web dashboard locally or the Android app locally or over HTTPS.

![CatTracker hardware, wearable tracker, and Android monitoring app](docs/images/cattracker-overview.webp)

## Hardware

Each tracker requires:

| Quantity | Component | Purpose |
| --- | --- | --- |
| 1 | Seeed Studio XIAO ESP32C3 with included 2.4 GHz U.FL antenna | Firmware, Wi-Fi, and Li-Po charging |
| 1 | Grove GPS Air530Z with GNSS antenna | Position, time, satellites, and HDOP |
| 1 | 3.7 V single-cell Li-Po battery, about 650 mAh | Portable power |

You also need short wires, a matching battery connector, insulation, strain
relief, and an enclosure. Two trackers require two of each main component.

## Wiring

| From | To XIAO ESP32C3 |
| --- | --- |
| GPS red (`VCC`) | `3V3` |
| GPS black (`GND`) | `GND` |
| GPS yellow (`TX`) | `D7` / RX |
| GPS white (`RX`) | `D6` / TX |
| Battery red (`+`) | `BAT+` |
| Battery black (`-`) | `BAT-` |

GPS TX and RX are crossed because each transmitter connects to the other
device's receiver. The pin assignments match the supplied firmware.

A two-wire JST-RCY connector may be placed between the battery and XIAO and
unplugged to turn the tracker off. The onboard buttons are reset and boot
controls, not power switches. USB-C programs the XIAO and charges the connected
Li-Po; the battery may remain connected during normal programming and charging.

### Assembly and safety

- Connect the Wi-Fi and GNSS antennas before final assembly.
- Point the GNSS antenna's wider active face toward the sky; its thin cable is
  only the feed line.
- Keep antennas away from the battery, metal parts, and bundled wires.
- Disconnect the battery before soldering and verify polarity with a multimeter.
- Connect the raw Li-Po only to `BAT+` and `BAT-`, never to `3V3`, `5V`, or GPS
  VCC. Insulate joints and add strain relief.

## Software

| Directory | Contents |
| --- | --- |
| [`firmware/`](firmware/README.md) | Arduino firmware and a safe configuration example |
| [`server/`](server/README.md) | FastAPI API, SQLite database, Docker setup, and web dashboard |
| [`android-app/`](android-app/README.md) | Android map, live trackers, trails, history, and alarms |
| [`3dPrintable/`](3dPrintable/) | Printable tracker enclosure (`Case.stl`) |

## Setup

1. Follow the [server guide](server/README.md) to start the API and choose LAN or remote HTTPS access.
2. Configure and upload each [tracker sketch](firmware/README.md) with its Wi-Fi credentials, server URL, write token and, for HTTPS, trusted root certificate.
3. Configure the base URL and reader token, then build and install the app using the [Android guide](android-app/README.md).

The server deliberately uses separate tokens: firmware may only submit
positions, while the app and dashboard may only read them. Real Wi-Fi
credentials, URLs, and tokens are excluded from Git; never commit them.

## License

CatTracker is available under the [MIT License](LICENSE).
