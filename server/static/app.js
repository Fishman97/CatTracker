const REFRESH_INTERVAL_MS = 3000;
const STALE_AFTER_MS = 15000;
const DEFAULT_CENTER = [42.5, 12.5];
const DEFAULT_TRACKER_COLOR = "#1e7457";
const READER_TOKEN_STORAGE_KEY = "catTrackerReaderToken";

if (new URLSearchParams(window.location.search).get("embed") === "1") {
  document.body.classList.add("embedded-map");
}

const map = L.map("map", {
  zoomControl: false,
  attributionControl: true,
  maxZoom: 22,
}).setView(DEFAULT_CENTER, 6);

L.control.zoom({ position: "bottomleft" }).addTo(map);

L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
  maxNativeZoom: 19,
  maxZoom: 22,
  attribution: "&copy; OpenStreetMap contributors",
}).addTo(map);

const trackerList = document.querySelector("#tracker-list");
const emptyState = document.querySelector("#empty-state");
const errorMessage = document.querySelector("#error-message");
const serverState = document.querySelector("#server-state");
const serverStateLabel = document.querySelector("#server-state-label");
const lastRefresh = document.querySelector("#last-refresh");
const fitButton = document.querySelector("#fit-button");
const authOverlay = document.querySelector("#auth-overlay");
const authForm = document.querySelector("#auth-form");
const authInput = document.querySelector("#reader-token");
const authError = document.querySelector("#auth-error");

const mapItems = new Map();
let hasFittedInitialData = false;
let trackerSignature = "";

function readerToken() {
  return sessionStorage.getItem(READER_TOKEN_STORAGE_KEY) || "";
}

function showAuthentication(message = "") {
  authError.textContent = message;
  authError.hidden = message.length === 0;
  authOverlay.hidden = false;
  authInput.focus();
}

function hideAuthentication() {
  authError.hidden = true;
  authOverlay.hidden = true;
}

function trackerColor(value) {
  return /^#[0-9a-f]{6}$/i.test(String(value || ""))
    ? value
    : DEFAULT_TRACKER_COLOR;
}

function formatValue(value, suffix = "", decimals = 0) {
  if (value === null || value === undefined) {
    return "—";
  }
  return `${Number(value).toFixed(decimals)}${suffix}`;
}

function snapshotTime(tracker, transitMs) {
  const snapshot = Date.parse(tracker.serverTime);
  return Number.isFinite(snapshot) ? snapshot + transitMs : Date.now();
}

function trackerState(tracker, now) {
  const recent = (timestamp, offset = 0) => {
    const age = now - Date.parse(timestamp);
    return age >= 0 && age + offset <= STALE_AFTER_MS;
  };
  const hasPresence = typeof tracker.gpsFix === "boolean" && tracker.lastSeenAt;
  if (hasPresence) {
    if (!recent(tracker.lastSeenAt)) return ["offline", "Offline"];
    if (!tracker.gpsFix) return ["waiting", "Connected · Waiting for GPS"];
  }
  if (tracker.locationAgeMs >= 0 && tracker.locationAgeMs < 3000 && recent(tracker.receivedAt, hasPresence ? 0 : tracker.locationAgeMs)) {
    return ["active", "GPS active"];
  }
  return ["unknown", "Unknown · No recent update"];
}

function scheduleExpiry(card, tracker, now, state) {
  if (state !== "waiting" && state !== "active") return;
  const marked = typeof tracker.gpsFix === "boolean" && tracker.lastSeenAt;
  const reference = marked ? Date.parse(tracker.lastSeenAt) : Date.parse(tracker.receivedAt) - tracker.locationAgeMs;
  const deadline = reference + STALE_AFTER_MS + 1;
  setTimeout(() => {
    if (!card.isConnected || !card.classList.contains(state)) return;
    const [expired, label] = trackerState(tracker, deadline);
    card.className = `tracker-card ${expired}`;
    card.querySelector(".freshness").textContent = label;
    card.querySelector(".speed").hidden = true;
    card.querySelector(".metrics").hidden = true;
  }, Math.max(0, deadline - now));
}

function formatArrivalTime(timestamp) {
  if (!timestamp) {
    return "unknown date";
  }

  const date = new Date(timestamp);
  if (!Number.isFinite(date.getTime())) {
    return "unknown date";
  }

  return new Intl.DateTimeFormat("en-GB", {
    day: "2-digit",
    month: "2-digit",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
    hour12: false,
  }).format(date);
}

function estimateAccuracyMeters(hdop) {
  if (hdop === null || hdop === undefined) {
    return 10;
  }
  return Math.max(3, Number(hdop) * 5);
}

function escapeHtml(value) {
  return String(value)
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll('"', "&quot;")
    .replaceAll("'", "&#039;");
}

function markerIcon(color) {
  return L.divIcon({
    className: "",
    html: `<div class="tracker-marker-shell" style="--tracker-color:${color}"></div>`,
    iconSize: [30, 30],
    iconAnchor: [15, 15],
    popupAnchor: [0, -17],
  });
}

function updateMapItem(tracker, color) {
  const point = [tracker.latitude, tracker.longitude];
  const accuracyMeters = estimateAccuracyMeters(tracker.hdop);
  const popup = `
    <div class="map-popup">
      <strong>${escapeHtml(tracker.trackerId)}</strong>
      <span>${tracker.latitude.toFixed(6)}, ${tracker.longitude.toFixed(6)}</span>
      <span>Received: ${escapeHtml(formatArrivalTime(tracker.receivedAt))}</span>
      <span>Estimated accuracy: approximately ${Math.round(accuracyMeters)} m</span>
    </div>
  `;

  let item = mapItems.get(tracker.trackerId);
  if (!item) {
    item = {
      marker: L.marker(point, { icon: markerIcon(color) }).addTo(map),
      accuracy: L.circle(point, {
        radius: accuracyMeters,
        color,
        weight: 1,
        opacity: 0.55,
        fillColor: color,
        fillOpacity: 0.1,
      }).addTo(map),
    };
    mapItems.set(tracker.trackerId, item);
  } else {
    item.marker.setLatLng(point);
    item.marker.setIcon(markerIcon(color));
    item.accuracy
      .setLatLng(point)
      .setRadius(accuracyMeters)
      .setStyle({ color, fillColor: color });
  }

  item.marker.bindPopup(popup);
}

function removeMissingMapItems(trackers) {
  const activeIds = new Set(trackers.map((tracker) => tracker.trackerId));
  for (const [trackerId, item] of mapItems.entries()) {
    if (!activeIds.has(trackerId)) {
      map.removeLayer(item.marker);
      map.removeLayer(item.accuracy);
      mapItems.delete(trackerId);
    }
  }
}

function fitAllTrackers() {
  const points = [...mapItems.values()].map((item) => item.marker.getLatLng());
  if (points.length === 0) {
    map.setView(DEFAULT_CENTER, 6);
  } else if (points.length === 1) {
    map.flyTo(points[0], 17, { duration: 0.7 });
  } else {
    map.fitBounds(L.latLngBounds(points).pad(0.35), { maxZoom: 17 });
  }
}

function createTrackerCard(tracker, transitMs) {
  const color = trackerColor(tracker.color);
  const now = snapshotTime(tracker, transitMs);
  const [state, label] = trackerState(tracker, now);
  const arrivalTime = formatArrivalTime(tracker.receivedAt);
  const card = document.createElement("article");
  card.className = `tracker-card ${state}`;
  card.tabIndex = 0;
  card.style.setProperty("--tracker-color", color);

  const lastPosition = tracker.receivedAt
    ? `Last GPS: ${escapeHtml(arrivalTime)}<br>${tracker.latitude.toFixed(6)}, ${tracker.longitude.toFixed(6)}`
    : "No GPS position yet";
  const satellites = formatValue(tracker.satellites);
  const hdop = formatValue(tracker.hdop, "", 1);
  const wifi = formatValue(tracker.wifiRssi, " dBm");
  const speed = formatValue(tracker.speedKmh, "", 1);

  card.innerHTML = `
    <div class="tracker-title-row">
      <h3 class="tracker-name">${escapeHtml(tracker.trackerId)}</h3>
      <span class="freshness">
        ${label}
      </span>
    </div>
    <div class="tracker-position-row">
      <p class="coordinates">
        ${lastPosition}
      </p>
      <div class="speed" ${state === "active" ? "" : "hidden"}>
        <strong>${speed}</strong>
        <span>km/h</span>
      </div>
    </div>
    <div class="metrics" ${state === "active" ? "" : "hidden"}>
      <div class="metric">
        <strong>${satellites}</strong>
        <span>satellites</span>
      </div>
      <div class="metric">
        <strong>${hdop}</strong>
        <span>HDOP</span>
      </div>
      <div class="metric">
        <strong>${wifi}</strong>
        <span>Wi-Fi signal</span>
      </div>
    </div>
  `;

  scheduleExpiry(card, tracker, now, state);
  const focusTracker = () => {
    const item = mapItems.get(tracker.trackerId);
    if (item) {
      map.flyTo(item.marker.getLatLng(), 18, { duration: 0.65 });
      item.marker.openPopup();
    }
  };

  card.addEventListener("click", focusTracker);
  card.addEventListener("keydown", (event) => {
    if (event.key === "Enter" || event.key === " ") {
      event.preventDefault();
      focusTracker();
    }
  });

  return card;
}

function renderTrackers(trackers, transitMs) {
  trackerList.replaceChildren();
  emptyState.hidden = trackers.length > 0;

  trackers.forEach((tracker) => {
    const color = trackerColor(tracker.color);
    if (tracker.receivedAt) updateMapItem(tracker, color);
    trackerList.append(createTrackerCard(tracker, transitMs));
  });

  const positioned = trackers.filter((tracker) => tracker.receivedAt);
  removeMissingMapItems(positioned);

  const nextSignature = positioned
    .map((tracker) => tracker.trackerId)
    .sort()
    .join("|");

  if (positioned.length > 0 && (!hasFittedInitialData || nextSignature !== trackerSignature)) {
    fitAllTrackers();
    hasFittedInitialData = true;
  }
  trackerSignature = nextSignature;
}

function setConnectionState(state, label) {
  serverState.classList.remove("online", "offline");
  serverState.classList.add(state);
  serverStateLabel.textContent = label;
}

let polling = false;

async function refreshTrackers() {
  if (polling) return;
  const token = readerToken();
  if (!token) {
    showAuthentication();
    return;
  }

  polling = true;
  const started = performance.now();
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 8000);
  try {
    const response = await fetch("/api/trackers?includePresence=true", {
      signal: controller.signal,
      cache: "no-store",
      headers: { "X-Reader-Token": token },
    });
    if (response.status === 401) {
      sessionStorage.removeItem(READER_TOKEN_STORAGE_KEY);
      showAuthentication("The reader token is not valid.");
      return;
    }
    if (!response.ok) {
      throw new Error(`The server returned HTTP ${response.status}`);
    }

    const trackers = await response.json();
    hideAuthentication();
    renderTrackers(trackers, performance.now() - started);
    errorMessage.hidden = true;
    setConnectionState("online", "Server connected");
    lastRefresh.textContent = new Intl.DateTimeFormat("en-GB", {
      hour: "2-digit",
      minute: "2-digit",
      second: "2-digit",
    }).format(new Date());
  } catch (error) {
    setConnectionState("offline", "Server unreachable");
    for (const card of trackerList.children) {
      card.className = "tracker-card unknown";
      card.querySelector(".freshness").textContent = "Unknown · Server unreachable";
      card.querySelector(".speed").hidden = true;
      card.querySelector(".metrics").hidden = true;
    }
    errorMessage.textContent = error.message;
    errorMessage.hidden = false;
  } finally {
    polling = false;
    clearTimeout(timeout);
  }
}

fitButton.addEventListener("click", fitAllTrackers);

authForm.addEventListener("submit", (event) => {
  event.preventDefault();
  const token = authInput.value.trim();
  if (!token) {
    showAuthentication("Enter the reader token.");
    return;
  }
  sessionStorage.setItem(READER_TOKEN_STORAGE_KEY, token);
  authInput.value = "";
  refreshTrackers();
});

refreshTrackers();
setInterval(refreshTrackers, REFRESH_INTERVAL_MS);
