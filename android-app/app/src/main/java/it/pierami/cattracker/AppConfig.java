package it.pierami.cattracker;

public final class AppConfig {
    public static final String SERVER_BASE_URL = "http://192.168.1.100:8000";
    public static final long POLL_INTERVAL_MS = 3_000L;
    public static final long STALE_AFTER_MS = 10_000L;
    public static final float DEFAULT_MAX_DISTANCE_METERS = 20.0f;
    public static final float MIN_MAX_DISTANCE_METERS = 1.0f;
    public static final float MAX_MAX_DISTANCE_METERS = 10_000.0f;
    public static final float MAX_PHONE_ACCURACY_METERS = 25.0f;

    private AppConfig() {
    }
}
