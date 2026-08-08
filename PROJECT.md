# CatTracker

## Overview

CatTracker is a self-hosted local GPS monitoring system for two or more wearable
cat trackers. ESP32-C3 devices publish GNSS positions over Wi-Fi to a local
server, which exposes the latest data to a browser dashboard and Android app.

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
- Internet-facing production hosting or fleet-scale device management.
- Guaranteed animal recovery or safety-critical location accuracy.

## Technical Design

### Technology Stack

- Arduino firmware for Seeed Studio XIAO ESP32C3 and Grove Air530Z GNSS.
- FastAPI and SQLite server packaged with Docker Compose.
- Native Android application in Java with application ID
  `eu.pierami.cattracker` and a Leaflet/OpenStreetMap WebView.

### Architecture

Each tracker reads NMEA data over UART and posts JSON locations using a
write-only API token over 2.4 GHz Wi-Fi. The server stores append-only location
records in SQLite and returns one latest record per tracker only to clients
using a separate read token. The web dashboard and Android app discover tracker
identifiers and display colors from that endpoint instead of using a fixed
device list or client-side color mapping.

## Requirements

### Functional

- Accept and persist tracker location updates authenticated by a write token.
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

- Operate on a local network without subscriptions or port forwarding.
- Preserve SQLite data across container rebuilds.
- Keep real Wi-Fi credentials, API tokens, and device-specific firmware untracked.
- Prevent a compromised reader credential from authorizing false location writes.
- Remain lightweight enough for XIAO ESP32C3 hardware and an ordinary local Mac.

## Constraints

- Trackers, phone, and server must be reachable through the same local network.
- GNSS and distance accuracy depend on antenna placement and reception conditions.
- Distance alarms require phone location accuracy of 25 metres or better to
  limit false positives.
- The local server requires Docker and must remain running and awake while tracking.
