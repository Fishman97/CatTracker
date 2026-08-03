const REFRESH_INTERVAL_MS = 3000;
const STALE_AFTER_MS = 15000;
const DEFAULT_CENTER = [42.5, 12.5];
const TRACKER_COLORS = ["#1e7457", "#e1773d", "#496eb5", "#a0588f"];

if (new URLSearchParams(window.location.search).get("embed") === "1") {
  document.body.classList.add("embedded-map");
}

const map = L.map("map", {
  zoomControl: false,
  attributionControl: true,
}).setView(DEFAULT_CENTER, 6);

L.control.zoom({ position: "bottomleft" }).addTo(map);

L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
  maxZoom: 19,
  attribution: "&copy; OpenStreetMap contributors",
}).addTo(map);

const trackerList = document.querySelector("#tracker-list");
const emptyState = document.querySelector("#empty-state");
const errorMessage = document.querySelector("#error-message");
const serverState = document.querySelector("#server-state");
const serverStateLabel = document.querySelector("#server-state-label");
const lastRefresh = document.querySelector("#last-refresh");
const fitButton = document.querySelector("#fit-button");

const mapItems = new Map();
let hasFittedInitialData = false;
let trackerSignature = "";

function colorForTracker(index) {
  return TRACKER_COLORS[index % TRACKER_COLORS.length];
}

function formatValue(value, suffix = "", decimals = 0) {
  if (value === null || value === undefined) {
    return "—";
  }
  return `${Number(value).toFixed(decimals)}${suffix}`;
}

function relativeTime(timestamp) {
  if (!timestamp) {
    return { label: "orario sconosciuto", stale: true };
  }

  const elapsedMs = Date.now() - new Date(timestamp).getTime();
  if (!Number.isFinite(elapsedMs)) {
    return { label: "orario sconosciuto", stale: true };
  }

  const seconds = Math.max(0, Math.floor(elapsedMs / 1000));
  if (seconds < 4) {
    return { label: "adesso", stale: false };
  }
  if (seconds < 60) {
    return { label: `${seconds} s fa`, stale: elapsedMs > STALE_AFTER_MS };
  }

  const minutes = Math.floor(seconds / 60);
  return { label: `${minutes} min fa`, stale: true };
}

function formatArrivalTime(timestamp) {
  if (!timestamp) {
    return "data sconosciuta";
  }

  const date = new Date(timestamp);
  if (!Number.isFinite(date.getTime())) {
    return "data sconosciuta";
  }

  return new Intl.DateTimeFormat("it-IT", {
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
      <span>Ricevuta: ${escapeHtml(formatArrivalTime(tracker.receivedAt))}</span>
      <span>Precisione stimata: circa ${Math.round(accuracyMeters)} m</span>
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
    item.accuracy.setLatLng(point).setRadius(accuracyMeters);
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

function createTrackerCard(tracker, index) {
  const color = colorForTracker(index);
  const freshness = relativeTime(tracker.receivedAt);
  const arrivalTime = formatArrivalTime(tracker.receivedAt);
  const card = document.createElement("article");
  card.className = `tracker-card${freshness.stale ? " stale" : ""}`;
  card.tabIndex = 0;
  card.style.setProperty("--tracker-color", color);

  const satellites = formatValue(tracker.satellites);
  const hdop = formatValue(tracker.hdop, "", 1);
  const wifi = formatValue(tracker.wifiRssi, " dBm");
  const speed = formatValue(tracker.speedKmh, "", 1);

  card.innerHTML = `
    <div class="tracker-title-row">
      <h3 class="tracker-name">${escapeHtml(tracker.trackerId)}</h3>
      <span class="freshness">
        ${escapeHtml(arrivalTime)} · ${escapeHtml(freshness.label)}
      </span>
    </div>
    <div class="tracker-position-row">
      <p class="coordinates">
        ${tracker.latitude.toFixed(6)}<br>
        ${tracker.longitude.toFixed(6)}
      </p>
      <div class="speed">
        <strong>${speed}</strong>
        <span>km/h</span>
      </div>
    </div>
    <div class="metrics">
      <div class="metric">
        <strong>${satellites}</strong>
        <span>satelliti</span>
      </div>
      <div class="metric">
        <strong>${hdop}</strong>
        <span>HDOP</span>
      </div>
      <div class="metric">
        <strong>${wifi}</strong>
        <span>segnale Wi‑Fi</span>
      </div>
    </div>
  `;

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

function renderTrackers(trackers) {
  trackerList.replaceChildren();
  emptyState.hidden = trackers.length > 0;

  trackers.forEach((tracker, index) => {
    const color = colorForTracker(index);
    updateMapItem(tracker, color);
    trackerList.append(createTrackerCard(tracker, index));
  });

  removeMissingMapItems(trackers);

  const nextSignature = trackers
    .map((tracker) => tracker.trackerId)
    .sort()
    .join("|");

  if (trackers.length > 0 && (!hasFittedInitialData || nextSignature !== trackerSignature)) {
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

async function refreshTrackers() {
  try {
    const response = await fetch("/api/trackers", { cache: "no-store" });
    if (!response.ok) {
      throw new Error(`Il server ha risposto HTTP ${response.status}`);
    }

    const trackers = await response.json();
    renderTrackers(trackers);
    errorMessage.hidden = true;
    setConnectionState("online", "Server connesso");
    lastRefresh.textContent = new Intl.DateTimeFormat("it-IT", {
      hour: "2-digit",
      minute: "2-digit",
      second: "2-digit",
    }).format(new Date());
  } catch (error) {
    setConnectionState("offline", "Server non raggiungibile");
    errorMessage.textContent = error.message;
    errorMessage.hidden = false;
  }
}

fitButton.addEventListener("click", fitAllTrackers);

refreshTrackers();
setInterval(refreshTrackers, REFRESH_INTERVAL_MS);
