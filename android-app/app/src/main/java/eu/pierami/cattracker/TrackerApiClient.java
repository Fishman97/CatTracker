package eu.pierami.cattracker;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

public final class TrackerApiClient {
    public List<TrackerData> fetchTrackers() throws IOException, JSONException {
        HttpURLConnection connection = (HttpURLConnection) new URL(
            AppConfig.SERVER_BASE_URL + "/api/trackers?includePresence=true"
        ).openConnection();

        connection.setRequestMethod("GET");
        connection.setConnectTimeout(2_500);
        connection.setReadTimeout(2_500);
        connection.setUseCaches(false);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty(
            "X-Reader-Token",
            AppSecrets.READER_API_TOKEN
        );

        try {
            long requestStartedMs = android.os.SystemClock.elapsedRealtime();
            Instant fallbackTime = Instant.now();
            int responseCode = connection.getResponseCode();
            if (responseCode < 200 || responseCode >= 300) {
                throw new IOException("Il server ha risposto HTTP " + responseCode);
            }

            JSONArray array = new JSONArray(readBody(connection.getInputStream()));
            List<TrackerData> trackers = new ArrayList<>();
            for (int index = 0; index < array.length(); index++) {
                trackers.add(parseTracker(array.getJSONObject(index), requestStartedMs, fallbackTime));
            }
            return trackers;
        } finally {
            connection.disconnect();
        }
    }

    private static TrackerData parseTracker(JSONObject object, long requestStartedMs, Instant fallbackTime) throws JSONException {
        Instant serverTime = parseInstant(object.optString("serverTime", null));
        return new TrackerData(
            object.optLong("id", 0L),
            object.getString("trackerId"),
            object.optString("color", "#1E7457"),
            nullableDouble(object, "latitude"),
            nullableDouble(object, "longitude"),
            nullableDouble(object, "altitudeMeters"),
            nullableDouble(object, "speedKmh"),
            nullableInteger(object, "satellites"),
            nullableDouble(object, "hdop"),
            nullableInteger(object, "wifiRssi"),
            parseInstant(object.optString("receivedAt", null)),
            object.isNull("gpsFix") ? null : object.getBoolean("gpsFix"),
            parseInstant(object.optString("lastSeenAt", null)),
            parseInstant(object.optString("firstSeenAt", null)),
            serverTime == null ? fallbackTime : serverTime,
            requestStartedMs,
            object.optLong("locationAgeMs", -1L)
        );
    }

    private static Double nullableDouble(JSONObject object, String key) throws JSONException {
        return object.isNull(key) ? null : object.getDouble(key);
    }

    private static Integer nullableInteger(JSONObject object, String key) throws JSONException {
        return object.isNull(key) ? null : object.getInt(key);
    }

    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private static String readBody(InputStream stream) throws IOException {
        StringBuilder body = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
            new InputStreamReader(stream, StandardCharsets.UTF_8)
        )) {
            String line;
            while ((line = reader.readLine()) != null) {
                body.append(line);
            }
        }
        return body.toString();
    }
}
