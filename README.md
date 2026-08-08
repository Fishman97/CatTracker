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

## Wiring

### GPS to XIAO

The Grove GPS communicates with the XIAO through a UART connection. TX and RX
must be crossed: the GPS transmitter connects to the XIAO receiver, and the GPS
receiver connects to the XIAO transmitter.

| Grove GPS wire | GPS function | XIAO ESP32C3 connection |
| --- | --- | --- |
| Red | VCC | `3V3` |
| Black | Ground | `GND` |
| Yellow | GPS TX | `D7` / ESP32 RX |
| White | GPS RX | `D6` / ESP32 TX |

```text
Grove GPS Air530Z                    XIAO ESP32C3

Red    VCC  ---------------------->  3V3
Black  GND  ---------------------->  GND
Yellow TX   ---------------------->  D7 (RX)
White  RX   <----------------------  D6 (TX)
```

These pin assignments match the firmware constants in
`firmware/sketch_aug3a/sketch_aug3a.ino`. A common ground connection is
required for the UART link to work reliably.

### Battery to XIAO

The 3.7 V single-cell Li-Po battery connects to the two battery pads on the
underside of the XIAO:

| Battery lead | XIAO connection |
| --- | --- |
| Red, positive | `BAT+` |
| Black, negative | `BAT-` |

A matching two-wire JST-RCY connector can be placed between the battery and
the XIAO. Unplugging this connector completely powers the tracker off and
avoids the need for a separate switch. The XIAO buttons are reset and boot
buttons; they are not power switches.

The XIAO USB-C port is used to upload firmware and charge the connected
single-cell Li-Po battery. The battery may remain connected during normal USB
programming and charging.

### Antennas

- Attach the 2.4 GHz Wi-Fi antenna to the XIAO U.FL connector.
- Attach the GNSS antenna to the antenna connector on the Grove GPS board.
- Keep both antenna elements away from the battery, large metal parts, and
  bundled wires when arranging the enclosure.
- Place the active face of the GNSS antenna toward the sky when the tracker is
  worn. The thin coaxial cable is the feed line; the wider antenna element at
  its end is the main receiving surface.

### Electrical safety

- Disconnect the battery before soldering or changing any connection.
- Verify polarity with a multimeter instead of relying only on wire colours.
- Never connect the raw Li-Po battery to `3V3`, `5V`, or the GPS VCC pin. A
  charged Li-Po can reach approximately 4.2 V and must use `BAT+` and `BAT-`.
- Insulate every solder joint and add strain relief so movement cannot pull a
  pad from the circuit board or short adjacent contacts.

## Repository layout

- `firmware/`: shared Arduino firmware and a safe configuration example;
- `server/`: FastAPI API, SQLite database, and web dashboard, packaged with
  Docker;
- `android-app/`: Android application that dynamically displays every tracker
  returned by the server, draws live and daily route history, and warns about
  stale or distant positions.

Real tracker configurations contain a Wi-Fi SSID, Wi-Fi password, server URL,
API token, and firmware-defined display color, so they are excluded from Git.
To create one, copy
`firmware/TrackerExample/TrackerExample.ino`, give the folder and `.ino` file
the same new name, and replace the example values.

The display color travels with every position update. Both clients use it for
the tracker's card legend and map marker instead of assigning colors locally.

The server uses separate write and read tokens. Tracker firmware receives only
the write token, while the Android app and browser dashboard receive only the
reader token. Local files containing either credential are excluded from Git.

See the README in each project directory for setup and usage instructions.
