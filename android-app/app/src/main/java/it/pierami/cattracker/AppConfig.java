package it.pierami.cattracker;

public final class AppConfig {
    public static final String SERVER_BASE_URL = "http://192.168.1.100:8000";
    public static final long POLL_INTERVAL_MS = 3_000L;
    public static final int DEFAULT_STALE_ALARM_SECONDS = 10;
    public static final int MIN_STALE_ALARM_SECONDS = 3;
    public static final int MAX_STALE_ALARM_SECONDS = 3_600;
    public static final float DEFAULT_MAX_DISTANCE_METERS = 20.0f;
    public static final float MIN_MAX_DISTANCE_METERS = 1.0f;
    public static final float MAX_MAX_DISTANCE_METERS = 10_000.0f;
    public static final float MAX_PHONE_ACCURACY_METERS = 25.0f;

    private AppConfig() {
    }
}
