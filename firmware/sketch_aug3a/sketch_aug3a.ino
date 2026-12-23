#include <HardwareSerial.h>
#include <HTTPClient.h>
#include <TinyGPSPlus.h>
#include <WiFi.h>
#include <string_view>

constexpr int GPS_RX_PIN = D7;  // Connected to the yellow GPS TX wire
constexpr int GPS_TX_PIN = D6;  // Connected to the white GPS RX wire
constexpr unsigned long GPS_BAUD_RATE = 9600;
constexpr unsigned long SERIAL_BAUD_RATE = 115200;
constexpr unsigned long POSITION_PRINT_INTERVAL_MS = 2000;
constexpr unsigned long POSITION_UPLOAD_INTERVAL_MS = 5000;
constexpr unsigned long STATUS_INTERVAL_MS = 5000;
constexpr unsigned long WIFI_RETRY_INTERVAL_MS = 10000;
constexpr unsigned long HTTP_TIMEOUT_MS = 4000;

#ifndef CAT_TRACKER_ID
#define CAT_TRACKER_ID "tracker-1"
#endif

#ifndef CAT_TRACKER_COLOR
#define CAT_TRACKER_COLOR "#1E7457"
#endif

#ifndef CAT_WIFI_SSID
#error "Define CAT_WIFI_SSID in the tracker-specific sketch"
#endif

#ifndef CAT_WIFI_PASSWORD
#error "Define CAT_WIFI_PASSWORD in the tracker-specific sketch"
#endif

#ifndef CAT_SERVER_URL
#error "Define CAT_SERVER_URL in the tracker-specific sketch"
#endif

#ifndef CAT_TRACKER_API_TOKEN
#error "Define CAT_TRACKER_API_TOKEN in the tracker-specific sketch"
#endif

constexpr char TRACKER_ID[] = CAT_TRACKER_ID;
constexpr char TRACKER_COLOR[] = CAT_TRACKER_COLOR;
constexpr char WIFI_SSID[] = CAT_WIFI_SSID;
constexpr char WIFI_PASSWORD[] = CAT_WIFI_PASSWORD;
constexpr char SERVER_URL[] = CAT_SERVER_URL;
constexpr char TRACKER_API_TOKEN[] = CAT_TRACKER_API_TOKEN;

#ifdef CAT_TLS_ROOT_CA
constexpr char ROOT_CA[] = CAT_TLS_ROOT_CA;
static_assert(sizeof(ROOT_CA) > 1, "Provide a PEM root certificate for HTTPS");
static_assert(std::string_view(SERVER_URL).substr(0, 8) == "https://", "TLS requires an HTTPS URL");
#else
static_assert(std::string_view(SERVER_URL).substr(0, 7) == "http://", "Define CAT_TLS_ROOT_CA for HTTPS");
#endif

HardwareSerial gpsSerial(1);
TinyGPSPlus gps;
bool latestSentenceHasFix = false;

// TinyGPS++ commits time on every checksummed RMC/GGA, but retains the
// previous location on loss. Consume both update flags per sentence.
void readGpsByte(char input) {
  if (gps.encode(input) && gps.time.isUpdated()) {
    latestSentenceHasFix = gps.location.isUpdated();
    gps.time.value();
    if (latestSentenceHasFix) {
      gps.location.rawLat();
    }
  }
}

unsigned long lastPositionPrint = 0;
unsigned long lastPositionUpload = 0;
unsigned long lastStatusPrint = 0;
unsigned long lastWifiAttempt = 0;
wl_status_t previousWifiStatus = WL_IDLE_STATUS;

void startWifiConnection() {
  Serial.print("[WiFi] Connecting to ");
  Serial.println(WIFI_SSID);

  WiFi.disconnect();
  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);
  lastWifiAttempt = millis();
}

void handleWifi() {
  const wl_status_t currentStatus = WiFi.status();

  if (currentStatus != previousWifiStatus) {
    if (currentStatus == WL_CONNECTED) {
#ifdef CAT_TLS_ROOT_CA
      configTime(0, 0, "pool.ntp.org", "time.google.com");
#endif
      Serial.print("[WiFi] Connected. IP: ");
      Serial.print(WiFi.localIP());
      Serial.print(" | RSSI: ");
      Serial.print(WiFi.RSSI());
      Serial.println(" dBm");
    } else if (previousWifiStatus == WL_CONNECTED) {
      Serial.println("[WiFi] Connection lost.");
    }

    previousWifiStatus = currentStatus;
  }

  if (
    currentStatus != WL_CONNECTED &&
    millis() - lastWifiAttempt >= WIFI_RETRY_INTERVAL_MS
  ) {
    startWifiConnection();
  }
}

String gpsTimestampJsonValue() {
  if (!gps.date.isValid() || !gps.time.isValid()) {
    return "null";
  }

  char timestamp[25];
  snprintf(
    timestamp,
    sizeof(timestamp),
    "%04d-%02d-%02dT%02d:%02d:%02dZ",
    gps.date.year(),
    gps.date.month(),
    gps.date.day(),
    gps.time.hour(),
    gps.time.minute(),
    gps.time.second()
  );

  String value = "\"";
  value += timestamp;
  value += "\"";
  return value;
}

String buildReportJson(bool hasFix, unsigned long fixAgeMs) {
  String payload;
  payload.reserve(416);

  payload += F("{\"trackerId\":\"");
  payload += TRACKER_ID;
  payload += F("\",\"color\":\"");
  payload += TRACKER_COLOR;
  if (!hasFix) {
    payload += F("\",\"gpsFix\":false}");
    return payload;
  }
  payload += F("\",\"gpsFix\":true,\"timestamp\":");
  payload += gpsTimestampJsonValue();

  payload += F(",\"latitude\":");
  payload += String(gps.location.lat(), 6);
  payload += F(",\"longitude\":");
  payload += String(gps.location.lng(), 6);

  payload += F(",\"altitudeMeters\":");
  if (gps.altitude.isValid()) {
    payload += String(gps.altitude.meters(), 1);
  } else {
    payload += F("null");
  }

  payload += F(",\"speedKmh\":");
  if (gps.speed.isValid()) {
    payload += String(gps.speed.kmph(), 2);
  } else {
    payload += F("null");
  }

  payload += F(",\"courseDegrees\":");
  if (gps.course.isValid()) {
    payload += String(gps.course.deg(), 1);
  } else {
    payload += F("null");
  }

  payload += F(",\"satellites\":");
  if (gps.satellites.isValid()) {
    payload += String(gps.satellites.value());
  } else {
    payload += F("null");
  }

  payload += F(",\"hdop\":");
  if (gps.hdop.isValid()) {
    payload += String(gps.hdop.hdop(), 1);
  } else {
    payload += F("null");
  }

  payload += F(",\"locationAgeMs\":");
  payload += String(fixAgeMs);

  const bool wifiConnected = WiFi.status() == WL_CONNECTED;
  payload += F(",\"wifiConnected\":");
  payload += wifiConnected ? F("true") : F("false");

  payload += F(",\"wifiRssi\":");
  if (wifiConnected) {
    payload += String(WiFi.RSSI());
  } else {
    payload += F("null");
  }

  payload += '}';
  return payload;
}

void uploadReport(const String& payload) {
  if (WiFi.status() != WL_CONNECTED) {
    return;
  }

  HTTPClient http;
  http.setConnectTimeout(HTTP_TIMEOUT_MS);
  http.setTimeout(HTTP_TIMEOUT_MS);

#ifdef CAT_TLS_ROOT_CA
  const bool initialized = http.begin(SERVER_URL, ROOT_CA);
#else
  const bool initialized = http.begin(SERVER_URL);
#endif
  if (!initialized) {
    Serial.println("[Server] Could not initialize the HTTP request.");
    return;
  }

  http.addHeader("Content-Type", "application/json");
  http.addHeader("X-Tracker-Token", TRACKER_API_TOKEN);

  const int responseCode = http.POST(payload);

  if (responseCode >= 200 && responseCode < 300) {
    Serial.print("[Server] Report saved. HTTP ");
    Serial.println(responseCode);
  } else {
    Serial.print("[Server] Upload failed. HTTP ");
    Serial.print(responseCode);
    Serial.print(" | ");
    if (responseCode > 0) {
      Serial.println(http.getString());
    } else {
      Serial.println(http.errorToString(responseCode));
    }
  }

  http.end();
}

void setup() {
  Serial.begin(SERIAL_BAUD_RATE);
  delay(1500);

  gpsSerial.begin(
    GPS_BAUD_RATE,
    SERIAL_8N1,
    GPS_RX_PIN,
    GPS_TX_PIN
  );

  WiFi.mode(WIFI_STA);
  WiFi.persistent(false);
  WiFi.setAutoReconnect(true);
  startWifiConnection();

  Serial.println();
  Serial.println("Test GPS Air530Z");
  Serial.print("Tracker: ");
  Serial.println(TRACKER_ID);
  Serial.println("The firmware prints a valid position every 2 seconds.");
  Serial.print("Uploading to the server every 5 seconds: ");
  Serial.println(SERVER_URL);
  Serial.println("Waiting for GPS data and a valid fix...");
}

void loop() {
  while (gpsSerial.available()) {
    readGpsByte(gpsSerial.read());
  }

  handleWifi();

  const unsigned long now = millis();

  // Classify and serialize the same sample even at the 3-second boundary.
  const unsigned long fixAgeMs = gps.location.age();
  const bool hasFix = latestSentenceHasFix && gps.location.isValid() && fixAgeMs < 3000;
  const bool shouldPrint = hasFix && now - lastPositionPrint >= POSITION_PRINT_INTERVAL_MS;
  const bool shouldUpload = WiFi.status() == WL_CONNECTED && now - lastPositionUpload >= POSITION_UPLOAD_INTERVAL_MS;
  if (shouldPrint || shouldUpload) {
    const String payload = buildReportJson(hasFix, fixAgeMs);
    if (shouldPrint) {
      lastPositionPrint = now;
      Serial.println(payload);
    }
    if (shouldUpload) {
      lastPositionUpload = now;
      uploadReport(payload);
    }
  }

  if (now - lastStatusPrint >= STATUS_INTERVAL_MS) {
    lastStatusPrint = now;

    if (gps.charsProcessed() < 10) {
      Serial.println("[ERROR] No GPS data received: check TX, RX, 3V3, and GND.");
    } else if (!hasFix) {
      Serial.print("[GPS] Data received, but there is no valid fix. Visible/used satellites: ");
      if (gps.satellites.isValid()) {
        Serial.println(gps.satellites.value());
      } else {
        Serial.println("unavailable");
      }
    }
  }
}
