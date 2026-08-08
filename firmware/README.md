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
3. Update the six configuration constants at the top of the sketch.
4. Open the sketch in Arduino IDE.
5. Select `XIAO_ESP32C3` and upload it to the matching board.

The Serial Monitor prints the tracker ID at startup so the installed variant
can be verified.
