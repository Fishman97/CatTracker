package eu.pierami.cattracker;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

public final class AppPreferences {
    private static final String PREFERENCES_NAME = "cat_tracker_settings";
    private static final String KEY_MAX_DISTANCE_METERS = "max_distance_meters";
    private static final String KEY_STALE_ALARM_SECONDS = "stale_alarm_seconds";
    private static final String KEY_ALARM_SOUND_ENABLED = "alarm_sound_enabled";
    private static final String KEY_LIVE_TRAIL_RESET_AT_MS = "live_trail_reset_at_ms";
    private static final String KEY_DISMISSED_TRACKER_PREFIX = "dismissed_tracker_record_";

    private AppPreferences() {
    }

    public static float getMaxDistanceMeters(Context context) {
        return preferences(context).getFloat(
            KEY_MAX_DISTANCE_METERS,
            AppConfig.DEFAULT_MAX_DISTANCE_METERS
        );
    }

    public static void setMaxDistanceMeters(Context context, float distanceMeters) {
        if (distanceMeters < AppConfig.MIN_MAX_DISTANCE_METERS
            || distanceMeters > AppConfig.MAX_MAX_DISTANCE_METERS) {
            throw new IllegalArgumentException("Maximum distance is outside the allowed range");
        }

        preferences(context)
            .edit()
            .putFloat(KEY_MAX_DISTANCE_METERS, distanceMeters)
            .apply();
    }

    public static int getStaleAlarmSeconds(Context context) {
        return preferences(context).getInt(
            KEY_STALE_ALARM_SECONDS,
            AppConfig.DEFAULT_STALE_ALARM_SECONDS
        );
    }

    public static long getStaleAlarmMilliseconds(Context context) {
        return getStaleAlarmSeconds(context) * 1_000L;
    }

    public static void setStaleAlarmSeconds(Context context, int seconds) {
        if (seconds < AppConfig.MIN_STALE_ALARM_SECONDS
            || seconds > AppConfig.MAX_STALE_ALARM_SECONDS) {
            throw new IllegalArgumentException("Stale alarm delay is outside the allowed range");
        }

        preferences(context)
            .edit()
            .putInt(KEY_STALE_ALARM_SECONDS, seconds)
            .apply();
    }

    public static boolean isAlarmSoundEnabled(Context context) {
        return preferences(context).getBoolean(KEY_ALARM_SOUND_ENABLED, true);
    }

    public static void setAlarmSoundEnabled(Context context, boolean enabled) {
        preferences(context)
            .edit()
            .putBoolean(KEY_ALARM_SOUND_ENABLED, enabled)
            .apply();
    }

    public static long getLiveTrailResetAtMs(Context context) {
        return preferences(context).getLong(KEY_LIVE_TRAIL_RESET_AT_MS, 0L);
    }

    public static void resetLiveTrails(Context context) {
        preferences(context)
            .edit()
            .putLong(KEY_LIVE_TRAIL_RESET_AT_MS, System.currentTimeMillis())
            .apply();
    }

    // Remember only alarms established by an accurate phone reading and a live fix.
    // A heartbeat must neither create a new alarm nor cancel an existing one.
    static boolean distanceAlarm(Context context, String trackerKey, long recordId, Float preciseDistance) {
        SharedPreferences store = preferences(context);
        String idKey = "distance_alarm_id_" + trackerKey;
        String distanceKey = "distance_alarm_meters_" + trackerKey;
        float limit = getMaxDistanceMeters(context);
        if (preciseDistance != null && preciseDistance > limit) {
            store.edit().putLong(idKey, recordId).putFloat(distanceKey, preciseDistance).apply();
            return true;
        }
        if (!store.contains(idKey)) return false;
        if (preciseDistance == null && store.getLong(idKey, -1) == recordId && store.getFloat(distanceKey, 0) > limit) {
            return true;
        }
        store.edit().remove(idKey).remove(distanceKey).apply();
        return false;
    }

    public static void dismissTrackerUntilNewRecord(
        Context context,
        String trackerId,
        long currentRecordId
    ) {
        String preferenceKey = dismissedTrackerKey(trackerId);
        if (preferenceKey == null) {
            return;
        }
        preferences(context)
            .edit()
            .putLong(preferenceKey, currentRecordId)
            .apply();
    }

    public static boolean isTrackerVisible(
        Context context,
        String trackerId,
        long currentRecordId
    ) {
        String preferenceKey = dismissedTrackerKey(trackerId);
        if (preferenceKey == null) {
            return true;
        }

        SharedPreferences preferences = preferences(context);
        if (!preferences.contains(preferenceKey)) {
            return true;
        }
        if (currentRecordId == 0L || preferences.getLong(preferenceKey, Long.MIN_VALUE) == currentRecordId) {
            return false;
        }

        preferences.edit().remove(preferenceKey).apply();
        return true;
    }

    private static String dismissedTrackerKey(String trackerId) {
        if (trackerId == null || trackerId.trim().isEmpty()) {
            return null;
        }
        return KEY_DISMISSED_TRACKER_PREFIX
            + trackerId.trim().toLowerCase(Locale.ROOT);
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE);
    }
}
