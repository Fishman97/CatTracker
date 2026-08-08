package it.pierami.cattracker;

import android.content.Context;
import android.content.SharedPreferences;

public final class AppPreferences {
    private static final String PREFERENCES_NAME = "cat_tracker_settings";
    private static final String KEY_MAX_DISTANCE_METERS = "max_distance_meters";
    private static final String KEY_ALARM_SOUND_ENABLED = "alarm_sound_enabled";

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

    public static boolean isAlarmSoundEnabled(Context context) {
        return preferences(context).getBoolean(KEY_ALARM_SOUND_ENABLED, true);
    }

    public static void setAlarmSoundEnabled(Context context, boolean enabled) {
        preferences(context)
            .edit()
            .putBoolean(KEY_ALARM_SOUND_ENABLED, enabled)
            .apply();
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE);
    }
}
