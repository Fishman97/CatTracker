# CatTracker

## Overview

CatTracker is a self-hosted GPS monitoring system for wearable cat trackers. ESP32-C3 devices publish GNSS positions over Wi-Fi to a server on the LAN or behind an HTTPS reverse proxy. The Android app can monitor them from another network.

## Problem

Commercial pet trackers require subscriptions or cellular service. This project
provides short-range tracking around a Wi-Fi-covered rural property using
inexpensive, repairable hardware and locally owned data.

## Goals

- Track any number of uniquely identified devices without hard-coded cat lists.
- Display current positions, reception time, GPS quality, and distance from the phone.
- Use a firmware-defined color as the visual identity shared by each tracker
  card and map marker.
- Alert when a tracker stops updating or moves beyond the configured distance.
- Keep tracker credentials and location history out of version control.

## Non-Goals

- Cellular or LoRa connectivity.
- Public dashboards, anonymous location access or fleet-scale device management.
- Guaranteed animal recovery or safety-critical location accuracy.

## Technical Design

### Technology Stack

- Arduino firmware for Seeed Studio XIAO ESP32C3 and Grove Air530Z GNSS.
- FastAPI and SQLite server with optional Docker Compose packaging.
- Native Android application in Java with application ID
  `eu.pierami.cattracker` and a Leaflet/OpenStreetMap WebView.

### Architecture

Trackers read NMEA over UART and post a valid location or a coordinate-free heartbeat using a write-only API token over 2.4 GHz Wi-Fi. SQLite stores the latest presence separately from append-only locations. The web dashboard and Android app use a separate read token to discover device IDs, colors, presence and last known locations.

## Requirements

### Functional

- Distinguish recent valid GPS, explicit no-fix communication and expired presence. Older firmware without fresh positions has unknown connectivity. Heartbeats never create route points, refresh position alarms or supply distances.
- Return locations only to clients authenticated by a separate read token.
- Dynamically add and remove tracker views based on the server response.
- Allow Android users to dismiss a tracker from live monitoring until the
  server reports a newer record, without deleting its stored history.
- Validate, persist, and return each tracker's firmware-defined display color.
- Start Android monitoring automatically when the app opens and continue it in
  the background only while audible alarms are enabled.
- Alarm after a user-configured period without a new update, defaulting to 10
  seconds, or beyond a user-configured distance from the phone, defaulting to
  20 metres.
- Route Android alarm beeps through the media stream so the phone's media
  volume controls them.
- Allow audible alarm playback to be toggled while preserving live monitoring
  and visual warnings whenever the app is visible; disabling it also stops the
  background service after the app leaves the foreground.
- Focus the Android map automatically only on initial location acquisition and
  preserve subsequent user-controlled zoom and pan.
- Show distinct, labeled map radii for phone GPS accuracy and the configured
  maximum tracker distance.
- Draw thin firmware-colored live trails and provide an Android daily history
  view that displays every tracker route for a selected local date.
- Allow Android users to reset the live-map trails between outings without
  deleting the server's stored route history.

### Non-Functional

- Support standalone LAN operation and authenticated access over HTTPS across networks without requiring a source IP allowlist.
- Preserve SQLite data across container rebuilds.
- Keep real Wi-Fi credentials, API tokens, and device-specific firmware untracked.
- Prevent a compromised reader credential from authorizing false location writes.
- Remain lightweight enough for XIAO ESP32C3 hardware and an ordinary local Mac.

## Constraints

- Remote clients use a stable HTTPS hostname. The proxy exposes only tracker reports, latest tracker readings and daily history. The backend stays private.
- GNSS and distance accuracy depend on antenna placement and reception conditions.
- Distance alarms require phone location accuracy of 25 metres or better to
  limit false positives.
- The server must remain running and awake while tracking. Remote uploads require internet access and a trusted root certificate on each device.
