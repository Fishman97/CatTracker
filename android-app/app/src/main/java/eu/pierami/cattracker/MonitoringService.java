package eu.pierami.cattracker;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class MonitoringService extends Service implements LocationListener {
    public static final String ACTION_START = "eu.pierami.cattracker.START_MONITORING";
    public static final String ACTION_STOP = "eu.pierami.cattracker.STOP_MONITORING";
    public static final String ACTION_ALARM_PREFERENCE_CHANGED =
        "eu.pierami.cattracker.ALARM_PREFERENCE_CHANGED";
    public static final String ACTION_TRACKER_VISIBILITY_CHANGED =
        "eu.pierami.cattracker.TRACKER_VISIBILITY_CHANGED";

    private static final String CHANNEL_ID = "cat_tracker_monitoring";
    private static final int NOTIFICATION_ID = 42;

    private final Object stateLock = new Object();
    private final Map<String, TrackerData> latestTrackers = new HashMap<>();
    private final Map<String, Long> latestIds = new HashMap<>();
    private final Map<String, Long> lastNewDataElapsed = new HashMap<>();

    private TrackerApiClient apiClient;
    private AlarmController alarmController;
    private LocationManager locationManager;
    private ScheduledExecutorService scheduler;
    private Location phoneLocation;
    private long monitoringStartedElapsed;
    private boolean started;
    private boolean serverConnected;
    private String serverMessage = "Connecting to server…";

    @Override
    public void onCreate() {
        super.onCreate();
        apiClient = new TrackerApiClient();
        alarmController = new AlarmController(this);
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_ALARM_PREFERENCE_CHANGED.equals(action)) {
            if (started) {
                evaluateState();
                return restartMode();
            }
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        if (ACTION_TRACKER_VISIBILITY_CHANGED.equals(action)) {
            if (started) {
                evaluateState();
                return restartMode();
            }
            stopSelf(startId);
            return START_NOT_STICKY;
        }

        if (!hasLocationPermission()) {
            stopSelf();
            return START_NOT_STICKY;
        }

        Notification notification = buildNotification("Starting monitoring…");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            );
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        startMonitoringIfNeeded();
        return restartMode();
    }

    private int restartMode() {
        return AppPreferences.isAlarmSoundEnabled(this)
            ? START_STICKY
            : START_NOT_STICKY;
    }

    private void startMonitoringIfNeeded() {
        synchronized (stateLock) {
            if (started) {
                return;
            }
            started = true;
            monitoringStartedElapsed = SystemClock.elapsedRealtime();
        }

        requestPhoneLocation();
        scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleWithFixedDelay(
            this::pollServer,
            0,
            AppConfig.POLL_INTERVAL_MS,
            TimeUnit.MILLISECONDS
        );
    }

    private void requestPhoneLocation() {
        if (!hasLocationPermission()) {
            return;
        }

        try {
            if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    2_000L,
                    1.0f,
                    this
                );
            }
            if (locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                locationManager.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    3_000L,
                    2.0f,
                    this
                );
            }
        } catch (SecurityException ignored) {
            stopSelf();
        }
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED;
    }

    private void pollServer() {
        try {
            List<TrackerData> trackers = apiClient.fetchTrackers();
            long now = SystemClock.elapsedRealtime();

            synchronized (stateLock) {
                serverConnected = true;
                serverMessage = "Server connected";

                for (TrackerData tracker : trackers) {
                    String trackerKey = normalizedTrackerKey(tracker.trackerId);
                    if (trackerKey == null) {
                        continue;
                    }

                    latestTrackers.put(trackerKey, tracker);
                    Long previousId = latestIds.put(trackerKey, tracker.id);
                    if (previousId == null || previousId.longValue() != tracker.id) {
                        lastNewDataElapsed.put(trackerKey, now);
                    }
                }
            }
        } catch (Exception exception) {
            synchronized (stateLock) {
                serverConnected = false;
                serverMessage = "Server unreachable";
            }
        }

        evaluateState();
    }

    private static String normalizedTrackerKey(String trackerId) {
        if (trackerId == null || trackerId.trim().isEmpty()) {
            return null;
        }
        return trackerId.trim().toLowerCase(Locale.ROOT);
    }

    private void evaluateState() {
        MonitoringRepository.Snapshot snapshot;
        List<String> reasons = new ArrayList<>();

        synchronized (stateLock) {
            long now = SystemClock.elapsedRealtime();
            List<MonitoringRepository.TrackerStatus> trackerStatuses = new ArrayList<>();
            for (String trackerKey : latestTrackers.keySet()) {
                TrackerData tracker = latestTrackers.get(trackerKey);
                if (tracker != null && !AppPreferences.isTrackerVisible(
                    this,
                    tracker.trackerId,
                    tracker.id
                )) {
                    continue;
                }
                MonitoringRepository.TrackerStatus status = createTrackerStatus(
                    trackerKey,
                    now
                );
                trackerStatuses.add(status);
                addAlarmReasons(status, reasons);
            }
            trackerStatuses.sort(Comparator.comparing(
                status -> status.name.toLowerCase(Locale.ROOT)
            ));

            Float phoneAccuracy = phoneLocation != null && phoneLocation.hasAccuracy()
                ? phoneLocation.getAccuracy()
                : null;
            Double phoneLatitude = phoneLocation == null
                ? null
                : phoneLocation.getLatitude();
            Double phoneLongitude = phoneLocation == null
                ? null
                : phoneLocation.getLongitude();

            snapshot = new MonitoringRepository.Snapshot(
                true,
                serverConnected,
                serverMessage,
                phoneLatitude,
                phoneLongitude,
                phoneAccuracy,
                trackerStatuses,
                reasons
            );
        }

        alarmController.setActive(
            AppPreferences.isAlarmSoundEnabled(this) && !reasons.isEmpty()
        );
        MonitoringRepository.publish(snapshot);

        String notificationText = reasons.isEmpty()
            ? trackerStatusesNotificationText(snapshot.trackers.size())
            : reasons.get(0);
        updateNotification(notificationText);
    }

    private static String trackerStatusesNotificationText(int trackerCount) {
        if (trackerCount == 0) {
            return "Waiting for trackers";
        }
        return trackerCount == 1
            ? "1 tracker monitored"
            : trackerCount + " trackers monitored";
    }

    private MonitoringRepository.TrackerStatus createTrackerStatus(
        String trackerKey,
        long now
    ) {
        TrackerData data = latestTrackers.get(trackerKey);
        Long lastNewData = lastNewDataElapsed.get(trackerKey);
        long reference = lastNewData == null ? monitoringStartedElapsed : lastNewData;
        long updateAge = Math.max(0L, now - reference);
        if (data != null && data.receivedAt != null) {
            long serverReceivedAge = Math.max(
                0L,
                System.currentTimeMillis() - data.receivedAt.toEpochMilli()
            );
            updateAge = Math.max(updateAge, serverReceivedAge);
        }
        boolean stale = updateAge > AppPreferences.getStaleAlarmMilliseconds(this);
        Float distance = calculateDistance(data);

        String displayName = data == null ? trackerKey : data.trackerId;
        return new MonitoringRepository.TrackerStatus(
            displayName,
            data,
            distance,
            stale,
            updateAge
        );
    }

    private Float calculateDistance(TrackerData tracker) {
        if (tracker == null || phoneLocation == null) {
            return null;
        }

        Location trackerLocation = new Location("cat-tracker");
        trackerLocation.setLatitude(tracker.latitude);
        trackerLocation.setLongitude(tracker.longitude);
        return phoneLocation.distanceTo(trackerLocation);
    }

    private void addAlarmReasons(
        MonitoringRepository.TrackerStatus status,
        List<String> reasons
    ) {
        if (status.stale) {
            reasons.add(
                status.name
                    + ": no update for more than "
                    + AppPreferences.getStaleAlarmSeconds(this)
                    + " seconds"
            );
        }

        boolean phoneLocationIsPrecise = phoneLocation != null
            && (!phoneLocation.hasAccuracy()
                || phoneLocation.getAccuracy() <= AppConfig.MAX_PHONE_ACCURACY_METERS);

        if (phoneLocationIsPrecise
            && status.distanceMeters != null
            && status.distanceMeters > AppPreferences.getMaxDistanceMeters(this)) {
            reasons.add(String.format(
                Locale.ENGLISH,
                "%s is %.0f metres away from the phone",
                status.name,
                status.distanceMeters
            ));
        }
    }

    @Override
    public void onLocationChanged(Location location) {
        synchronized (stateLock) {
            if (phoneLocation == null
                || location.getAccuracy() <= phoneLocation.getAccuracy()
                || location.getTime() > phoneLocation.getTime()) {
                phoneLocation = new Location(location);
            }
        }
        evaluateState();
    }

    @Override
    public void onStatusChanged(String provider, int status, Bundle extras) {
    }

    @Override
    public void onProviderEnabled(String provider) {
    }

    @Override
    public void onProviderDisabled(String provider) {
    }

    private void createNotificationChannel() {
        NotificationChannel channel = new NotificationChannel(
            CHANNEL_ID,
            getString(R.string.monitoring_channel_name),
            NotificationManager.IMPORTANCE_LOW
        );
        channel.setDescription(getString(R.string.monitoring_channel_description));
        channel.setSound(null, null);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    private Notification buildNotification(String text) {
        Intent activityIntent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
            this,
            0,
            activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("CatTracker active")
            .setContentText(text)
            .setContentIntent(pendingIntent)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build();
    }

    private void updateNotification(String text) {
        getSystemService(NotificationManager.class).notify(
            NOTIFICATION_ID,
            buildNotification(text)
        );
    }

    @Override
    public void onDestroy() {
        synchronized (stateLock) {
            started = false;
        }

        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }

        try {
            locationManager.removeUpdates(this);
        } catch (SecurityException ignored) {
        }

        alarmController.stop();
        MonitoringRepository.markStopped();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
