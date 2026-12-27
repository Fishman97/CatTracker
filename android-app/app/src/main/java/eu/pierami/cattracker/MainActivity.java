package eu.pierami.cattracker;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.Surface;
import android.view.View;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.time.format.DateTimeFormatter;
import java.time.ZoneId;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class MainActivity extends Activity implements SensorEventListener {
    private static final int PERMISSION_REQUEST_CODE = 100;
    private static final long HEADING_DISPATCH_INTERVAL_MS = 100L;
    private static final float HEADING_FILTER_WEIGHT = 0.18f;
    private static final DateTimeFormatter RECEIVED_AT_FORMATTER =
        DateTimeFormatter.ofPattern("dd/MM HH:mm:ss", Locale.ENGLISH)
            .withZone(ZoneId.systemDefault());

    private Switch alarmSoundSwitch;
    private ImageView alarmSoundIcon;
    private TextView serverStatus;
    private TextView phoneGpsStatus;
    private LinearLayout trackersContainer;
    private TextView trackerEmptyState;
    private WebView mapWebView;
    private OnBackInvokedCallback mapBackCallback;
    private View rootScroll;
    private View headerContainer;
    private View alarmSoundChip;
    private View phoneFocusButton;
    private SensorManager sensorManager;
    private Sensor rotationVectorSensor;

    private boolean pendingMonitoringStart;
    private boolean mapReady;
    private boolean headingFilterReady;
    private int navigationInsetBottom;
    private long lastHeadingDispatchMs;
    private float filteredHeadingSin;
    private float filteredHeadingCos;
    private float phoneDeclinationDegrees;
    private Float phoneHeadingDegrees;
    private long appliedLiveTrailResetAtMs;
    private final Map<String, TrackerCardViews> trackerCards = new HashMap<>();
    private final TrackerApiClient trackerApiClient = new TrackerApiClient();
    private ScheduledExecutorService trackerDiscoveryExecutor;

    private static final class TrackerCardViews {
        final View root;
        final View colorIndicator;
        final TextView name;
        final TextView state;
        final TextView coordinates;
        final TextView alarmIndicator;

        TrackerCardViews(
            View root,
            View colorIndicator,
            TextView name,
            TextView state,
            TextView coordinates,
            TextView alarmIndicator
        ) {
            this.root = root;
            this.colorIndicator = colorIndicator;
            this.name = name;
            this.state = state;
            this.coordinates = coordinates;
            this.alarmIndicator = alarmIndicator;
        }
    }

    private final MonitoringRepository.Listener repositoryListener = this::renderSnapshot;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        MapSystemBars.configure(getWindow());
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        setContentView(R.layout.activity_main);

        bindViews();
        applySystemBarInsets();
        configureMap();
        configureHeadingSensor();

        alarmSoundSwitch.setChecked(AppPreferences.isAlarmSoundEnabled(this));
        updateAlarmSoundIcon(alarmSoundSwitch.isChecked());
        alarmSoundSwitch.setOnCheckedChangeListener(this::onAlarmSoundSwitchChanged);
        renderSnapshot(MonitoringRepository.getCurrent());
        beginMonitoringWithPermissions();
    }

    private void bindViews() {
        rootScroll = findViewById(R.id.rootScroll);
        headerContainer = findViewById(R.id.headerContainer);
        alarmSoundChip = findViewById(R.id.alarmSoundChip);
        phoneFocusButton = findViewById(R.id.phoneFocusButton);
        alarmSoundSwitch = findViewById(R.id.alarmSoundSwitch);
        alarmSoundIcon = findViewById(R.id.alarmSoundIcon);
        serverStatus = findViewById(R.id.serverStatus);
        phoneGpsStatus = findViewById(R.id.phoneGpsStatus);
        trackersContainer = findViewById(R.id.trackersContainer);
        trackerEmptyState = findViewById(R.id.trackerEmptyState);
        mapWebView = findViewById(R.id.mapWebView);
        findViewById(R.id.historyButton).setOnClickListener(view ->
            startActivity(new Intent(this, HistoryActivity.class))
        );
        findViewById(R.id.settingsButton).setOnClickListener(view ->
            startActivity(new Intent(this, SettingsActivity.class))
        );
        phoneFocusButton.setOnClickListener(view -> focusPhoneManually());
    }

    private void applySystemBarInsets() {
        final int headerBaseTop = headerContainer.getPaddingTop();
        final ViewGroup.MarginLayoutParams alarmChipLayoutParams =
            (ViewGroup.MarginLayoutParams) alarmSoundChip.getLayoutParams();
        final int alarmChipBaseBottom = alarmChipLayoutParams.bottomMargin;
        final ViewGroup.MarginLayoutParams phoneFocusLayoutParams =
            (ViewGroup.MarginLayoutParams) phoneFocusButton.getLayoutParams();
        final int phoneFocusBaseBottom = phoneFocusLayoutParams.bottomMargin;

        rootScroll.setOnApplyWindowInsetsListener((view, insets) -> {
            headerContainer.setPadding(
                headerContainer.getPaddingLeft(),
                headerBaseTop + insets.getSystemWindowInsetTop(),
                headerContainer.getPaddingRight(),
                headerContainer.getPaddingBottom()
            );
            navigationInsetBottom = insets.getSystemWindowInsetBottom();
            alarmChipLayoutParams.bottomMargin =
                alarmChipBaseBottom + navigationInsetBottom;
            alarmSoundChip.setLayoutParams(alarmChipLayoutParams);
            phoneFocusLayoutParams.bottomMargin =
                phoneFocusBaseBottom + navigationInsetBottom;
            phoneFocusButton.setLayoutParams(phoneFocusLayoutParams);
            applyMapNavigationInset();
            return insets;
        });
        rootScroll.requestApplyInsets();
    }

    private void configureMap() {
        WebSettings settings = mapWebView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        settings.setAllowFileAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        mapWebView.addJavascriptInterface(new MapConfigBridge(), "CatTrackerConfig");
        mapWebView.setWebViewClient(new WebViewClient() {
            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                updateMapBackNavigation();
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                updateMapBackNavigation();
                mapReady = true;
                appliedLiveTrailResetAtMs =
                    AppPreferences.getLiveTrailResetAtMs(MainActivity.this);
                applyMapNavigationInset();
                focusPhoneOnMap(MonitoringRepository.getCurrent());
                sendPhoneHeadingToMap();
            }
        });
        mapWebView.loadUrl("file:///android_asset/map.html");
    }

    private void configureHeadingSensor() {
        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) {
            rotationVectorSensor = sensorManager.getDefaultSensor(
                Sensor.TYPE_ROTATION_VECTOR
            );
        }
    }

    private void startHeadingUpdates() {
        if (sensorManager == null || rotationVectorSensor == null) {
            return;
        }
        headingFilterReady = false;
        lastHeadingDispatchMs = 0L;
        sensorManager.registerListener(
            this,
            rotationVectorSensor,
            SensorManager.SENSOR_DELAY_UI
        );
    }

    private void stopHeadingUpdates() {
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ROTATION_VECTOR) {
            return;
        }

        float[] rotationMatrix = new float[9];
        float[] displayRotationMatrix = new float[9];
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values);

        int axisX = SensorManager.AXIS_X;
        int axisY = SensorManager.AXIS_Y;
        switch (getWindowManager().getDefaultDisplay().getRotation()) {
            case Surface.ROTATION_90:
                axisX = SensorManager.AXIS_Y;
                axisY = SensorManager.AXIS_MINUS_X;
                break;
            case Surface.ROTATION_180:
                axisX = SensorManager.AXIS_MINUS_X;
                axisY = SensorManager.AXIS_MINUS_Y;
                break;
            case Surface.ROTATION_270:
                axisX = SensorManager.AXIS_MINUS_Y;
                axisY = SensorManager.AXIS_X;
                break;
            default:
                break;
        }
        if (!SensorManager.remapCoordinateSystem(
            rotationMatrix,
            axisX,
            axisY,
            displayRotationMatrix
        )) {
            return;
        }

        float[] orientation = new float[3];
        SensorManager.getOrientation(displayRotationMatrix, orientation);
        float rawHeadingSin = (float) Math.sin(orientation[0]);
        float rawHeadingCos = (float) Math.cos(orientation[0]);
        if (!headingFilterReady) {
            filteredHeadingSin = rawHeadingSin;
            filteredHeadingCos = rawHeadingCos;
            headingFilterReady = true;
        } else {
            filteredHeadingSin += HEADING_FILTER_WEIGHT
                * (rawHeadingSin - filteredHeadingSin);
            filteredHeadingCos += HEADING_FILTER_WEIGHT
                * (rawHeadingCos - filteredHeadingCos);
        }

        float heading = (float) Math.toDegrees(Math.atan2(
            filteredHeadingSin,
            filteredHeadingCos
        ));
        phoneHeadingDegrees = (heading + phoneDeclinationDegrees + 360.0f) % 360.0f;

        long now = SystemClock.elapsedRealtime();
        if (now - lastHeadingDispatchMs >= HEADING_DISPATCH_INTERVAL_MS) {
            lastHeadingDispatchMs = now;
            sendPhoneHeadingToMap();
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // The map remains usable while Android recalibrates the compass.
    }

    private void sendPhoneHeadingToMap() {
        if (!mapReady || phoneHeadingDegrees == null) {
            return;
        }
        mapWebView.evaluateJavascript(String.format(
            Locale.US,
            "window.setPhoneHeading && window.setPhoneHeading(%.2f);",
            phoneHeadingDegrees
        ), null);
    }

    private void applyMapNavigationInset() {
        if (!mapReady) {
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        float cssInset = density == 0.0f ? 0.0f : navigationInsetBottom / density;
        mapWebView.evaluateJavascript(String.format(
            Locale.US,
            "document.documentElement.style.setProperty('--system-navigation-inset', '%.2fpx');",
            cssInset
        ), null);
    }

    private final class MapConfigBridge {
        @JavascriptInterface
        public String getServerBaseUrl() {
            return AppConfig.SERVER_BASE_URL;
        }

        @JavascriptInterface
        public String getReaderApiToken() {
            return AppSecrets.READER_API_TOKEN;
        }

        @JavascriptInterface
        public boolean isTrackerVisible(String trackerId, long recordId) {
            return AppPreferences.isTrackerVisible(
                MainActivity.this,
                trackerId,
                recordId
            );
        }

        @JavascriptInterface
        public long getLiveTrailResetAtMs() {
            return AppPreferences.getLiveTrailResetAtMs(MainActivity.this);
        }
    }

    private void onAlarmSoundSwitchChanged(CompoundButton button, boolean checked) {
        AppPreferences.setAlarmSoundEnabled(this, checked);
        updateAlarmSoundIcon(checked);

        if (MonitoringRepository.getCurrent().monitoring) {
            Intent intent = new Intent(this, MonitoringService.class);
            intent.setAction(MonitoringService.ACTION_ALARM_PREFERENCE_CHANGED);
            startService(intent);
        }
    }

    private void updateAlarmSoundIcon(boolean enabled) {
        alarmSoundIcon.setColorFilter(getColor(enabled ? R.color.green : R.color.muted));
    }

    private void beginMonitoringWithPermissions() {
        List<String> missingPermissions = new ArrayList<>();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED) {
            missingPermissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
            missingPermissions.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) {
            missingPermissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }

        if (!missingPermissions.isEmpty()) {
            pendingMonitoringStart = true;
            requestPermissions(
                missingPermissions.toArray(new String[0]),
                PERMISSION_REQUEST_CODE
            );
            return;
        }

        startMonitoringService();
    }

    private void startMonitoringService() {
        Intent intent = new Intent(this, MonitoringService.class);
        intent.setAction(MonitoringService.ACTION_START);
        startForegroundService(intent);
    }

    @Override
    public void onRequestPermissionsResult(
        int requestCode,
        String[] permissions,
        int[] grantResults
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != PERMISSION_REQUEST_CODE || !pendingMonitoringStart) {
            return;
        }

        pendingMonitoringStart = false;
        boolean locationGranted = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED;

        if (locationGranted) {
            startMonitoringService();
        } else {
            Toast.makeText(
                this,
                "The phone GPS is required to monitor tracker distance.",
                Toast.LENGTH_LONG
            ).show();
        }
    }

    private void renderSnapshot(MonitoringRepository.Snapshot snapshot) {
        serverStatus.setText(snapshot.serverMessage);
        serverStatus.setTextColor(getColor(
            snapshot.serverConnected ? R.color.paper : R.color.orange
        ));

        if (snapshot.phoneAccuracyMeters == null) {
            phoneGpsStatus.setText(
                snapshot.monitoring
                    ? "Phone GPS: searching…"
                    : "Phone GPS: off"
            );
        } else {
            phoneGpsStatus.setText(String.format(
                Locale.ENGLISH,
                "Phone GPS: ±%.0f m",
                snapshot.phoneAccuracyMeters
            ));
        }

        renderTrackerCards(snapshot);
        focusPhoneOnMap(snapshot);
    }

    private void focusPhoneOnMap(MonitoringRepository.Snapshot snapshot) {
        if (!mapReady
            || snapshot.phoneLatitude == null
            || snapshot.phoneLongitude == null) {
            return;
        }

        float accuracy = snapshot.phoneAccuracyMeters == null
            ? 0.0f
            : snapshot.phoneAccuracyMeters;
        phoneDeclinationDegrees = new GeomagneticField(
            snapshot.phoneLatitude.floatValue(),
            snapshot.phoneLongitude.floatValue(),
            0.0f,
            System.currentTimeMillis()
        ).getDeclination();
        float maxDistance = AppPreferences.getMaxDistanceMeters(this);
        String script = String.format(
            Locale.US,
            "window.setPhoneLocation && window.setPhoneLocation(%.8f, %.8f, %.2f, %.2f);",
            snapshot.phoneLatitude,
            snapshot.phoneLongitude,
            accuracy,
            maxDistance
        );
        mapWebView.evaluateJavascript(script, null);
    }

    private void focusPhoneManually() {
        MonitoringRepository.Snapshot snapshot = MonitoringRepository.getCurrent();
        if (!mapReady
            || snapshot.phoneLatitude == null
            || snapshot.phoneLongitude == null) {
            Toast.makeText(
                this,
                "Phone location is not available yet.",
                Toast.LENGTH_SHORT
            ).show();
            return;
        }

        mapWebView.evaluateJavascript(
            "window.focusPhone && window.focusPhone();",
            null
        );
    }

    private void focusTrackerOnMap(MonitoringRepository.TrackerStatus status) {
        if (!mapReady || status.data == null || !status.data.hasPosition()) {
            Toast.makeText(
                this,
                "Tracker location is not available yet.",
                Toast.LENGTH_SHORT
            ).show();
            return;
        }

        String script = String.format(
            Locale.US,
            "window.focusTracker && window.focusTracker(%s, %.8f, %.8f);",
            JSONObject.quote(status.name),
            status.data.latitude,
            status.data.longitude
        );
        mapWebView.evaluateJavascript(script, null);
    }

    private final Runnable expireCards = () -> renderTrackerCards(MonitoringRepository.getCurrent());

    private void renderTrackerCards(MonitoringRepository.Snapshot snapshot) {
        trackersContainer.removeCallbacks(expireCards);
        long nextExpiry = Long.MAX_VALUE;
        long elapsedMs = android.os.SystemClock.elapsedRealtime();
        List<MonitoringRepository.TrackerStatus> statuses = snapshot.trackers;

        Set<String> activeNames = new HashSet<>();
        for (MonitoringRepository.TrackerStatus status : statuses) {
            if (status.data != null && !AppPreferences.isTrackerVisible(
                this,
                status.name,
                status.data.id
            )) {
                continue;
            }
            activeNames.add(status.name);
            TrackerCardViews views = trackerCards.get(status.name);
            if (views == null) {
                View root = LayoutInflater.from(this).inflate(
                    R.layout.tracker_card,
                    trackersContainer,
                    false
                );
                views = new TrackerCardViews(
                    root,
                    root.findViewById(R.id.trackerColorIndicator),
                    root.findViewById(R.id.trackerName),
                    root.findViewById(R.id.trackerState),
                    root.findViewById(R.id.trackerCoordinates),
                    root.findViewById(R.id.trackerAlarmIndicator)
                );
                views.name.setText(status.name);
                views.root.setOnClickListener(view -> {
                    Object tag = view.getTag();
                    if (tag instanceof MonitoringRepository.TrackerStatus) {
                        focusTrackerOnMap(
                            (MonitoringRepository.TrackerStatus) tag
                        );
                    }
                });
                views.root.setOnLongClickListener(view -> {
                    Object tag = view.getTag();
                    if (tag instanceof MonitoringRepository.TrackerStatus) {
                        confirmTrackerDismissal(
                            (MonitoringRepository.TrackerStatus) tag
                        );
                    }
                    return true;
                });
                trackerCards.put(status.name, views);
                trackersContainer.addView(root);
            }
            views.root.setTag(status);
            views.root.setContentDescription(
                status.name + ". Tap to center on the map. "
                    + "Long press to hide until its next update."
            );
            applyTrackerColor(
                views.colorIndicator,
                status.data == null ? "#1E7457" : status.data.color
            );
            renderTracker(status, snapshot.serverConnected, views);
            if (snapshot.serverConnected && status.data != null) {
                long remaining = status.data.expiresIn(elapsedMs);
                if (remaining > 0) nextExpiry = Math.min(nextExpiry, remaining);
            }
        }

        if (nextExpiry != Long.MAX_VALUE) trackersContainer.postDelayed(expireCards, nextExpiry);
        for (String name : new ArrayList<>(trackerCards.keySet())) {
            if (!activeNames.contains(name)) {
                TrackerCardViews removed = trackerCards.remove(name);
                trackersContainer.removeView(removed.root);
            }
        }
        trackerEmptyState.setVisibility(
            activeNames.isEmpty() ? View.VISIBLE : View.GONE
        );
    }

    private void confirmTrackerDismissal(MonitoringRepository.TrackerStatus status) {
        if (status.data == null) {
            return;
        }

        new AlertDialog.Builder(this)
            .setTitle("Hide " + status.name + "?")
            .setMessage(
                "The tracker will disappear from live monitoring and alarms. "
                    + "It will return automatically when it sends a new position."
            )
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Hide", (dialog, which) -> dismissTracker(status))
            .show();
    }

    private void dismissTracker(MonitoringRepository.TrackerStatus status) {
        AppPreferences.dismissTrackerUntilNewRecord(
            this,
            status.name,
            status.data.id
        );

        renderSnapshot(MonitoringRepository.getCurrent());
        if (mapReady) {
            mapWebView.evaluateJavascript(
                "window.refreshTrackers && window.refreshTrackers();",
                null
            );
        }

        Intent intent = new Intent(this, MonitoringService.class);
        intent.setAction(MonitoringService.ACTION_TRACKER_VISIBILITY_CHANGED);
        startService(intent);
        Toast.makeText(
            this,
            status.name + " hidden until its next position.",
            Toast.LENGTH_SHORT
        ).show();
    }

    private static void applyTrackerColor(View indicator, String colorValue) {
        int color;
        try {
            color = Color.parseColor(colorValue);
        } catch (IllegalArgumentException ignored) {
            color = Color.parseColor("#1E7457");
        }

        GradientDrawable background =
            (GradientDrawable) indicator.getBackground().mutate();
        background.setColor(color);
    }

    private void renderTracker(
        MonitoringRepository.TrackerStatus status,
        boolean serverConnected,
        TrackerCardViews views
    ) {
        TrackerData data = status.data;
        TextView stateView = views.state;
        TextView coordinatesView = views.coordinates;
        TrackerData.State state = serverConnected && data != null ? data.stateAt(SystemClock.elapsedRealtime()) : TrackerData.State.UNKNOWN;
        boolean waiting = state == TrackerData.State.WAITING;
        boolean alarmActive = status.stale || status.distanceAlarm;
        stateView.setBackgroundResource(waiting ? R.drawable.tracker_waiting_badge : 0);
        if (!waiting) stateView.setPadding(0, 0, 0, 0);
        views.alarmIndicator.setVisibility(waiting || alarmActive ? View.VISIBLE : View.GONE);
        views.alarmIndicator.setBackgroundResource(waiting ? R.drawable.ic_gps_waiting : R.drawable.tracker_alarm_indicator);
        views.alarmIndicator.setText(waiting ? null : "!");
        views.alarmIndicator.setContentDescription(alarmActive ? "Alarm for " + status.name : "Waiting for GPS for " + status.name);

        if (data == null) {
            stateView.setText(status.stale ? "No signal" : "Waiting");
            stateView.setTextColor(getColor(status.stale ? R.color.danger : R.color.muted));
            coordinatesView.setText("Position — · distance — · sat — · H —");
            return;
        }

        switch (state) {
            case ACTIVE:
                stateView.setText("GPS attivo · " + formatAge(status.updateAgeMs));
                stateView.setTextColor(getColor(R.color.green));
                break;
            case WAITING:
                stateView.setText("Connesso · In attesa del GPS");
                stateView.setTextColor(getColor(R.color.waiting));
                break;
            case OFFLINE:
                stateView.setText("Offline");
                stateView.setTextColor(getColor(R.color.danger));
                break;
            default:
                stateView.setText(serverConnected ? "Ignoto · Nessun aggiornamento recente" : "Ignoto · Server non raggiungibile");
                stateView.setTextColor(getColor(R.color.muted));
        }
        if (!data.hasPosition()) {
            coordinatesView.setText("Nessuna posizione GPS");
            return;
        }
        String receivedAt = formatReceivedAt(data);
        if (state != TrackerData.State.ACTIVE) {
            if (status.distanceAlarm) stateView.append(" · Ultimo GPS oltre il limite");
            coordinatesView.setText(String.format(Locale.ENGLISH, "Ultimo GPS %s · %.5f, %.5f", receivedAt, data.latitude, data.longitude));
            return;
        }
        float limit = AppPreferences.getMaxDistanceMeters(this);
        if (status.distanceMeters != null && status.distanceMeters > limit) {
            stateView.append(String.format(Locale.ENGLISH, " · oltre %.0f m", limit));
        }

        String distance = status.distanceMeters == null
            ? "—"
            : String.format(Locale.ENGLISH, "%.0f m", status.distanceMeters);
        String satellites = data.satellites == null ? "—" : data.satellites.toString();
        String hdop = data.hdop == null
            ? "—"
            : String.format(Locale.ENGLISH, "%.1f", data.hdop);

        coordinatesView.setText(String.format(
            Locale.ENGLISH,
            "%s · %.5f, %.5f · %s · %s sat · H %s",
            receivedAt,
            data.latitude,
            data.longitude,
            distance,
            satellites,
            hdop
        ));
    }

    private static String formatAge(long ageMs) {
        long seconds = Math.max(0L, ageMs / 1_000L);
        return seconds < 2 ? "ora" : seconds + " s fa";
    }

    private static String formatReceivedAt(TrackerData data) {
        return data.receivedAt == null
            ? "Unknown time"
            : RECEIVED_AT_FORMATTER.format(data.receivedAt);
    }

    private void startTrackerDiscovery() {
        if (trackerDiscoveryExecutor != null) {
            return;
        }

        trackerDiscoveryExecutor = Executors.newSingleThreadScheduledExecutor();
        trackerDiscoveryExecutor.scheduleWithFixedDelay(
            this::discoverTrackersWhenMonitoringIsOff,
            0L,
            AppConfig.POLL_INTERVAL_MS,
            TimeUnit.MILLISECONDS
        );
    }

    private void discoverTrackersWhenMonitoringIsOff() {
        if (MonitoringRepository.getCurrent().monitoring) {
            return;
        }

        try {
            List<TrackerData> visibleTrackers = new ArrayList<>();
            for (TrackerData tracker : trackerApiClient.fetchTrackers()) {
                if (AppPreferences.isTrackerVisible(
                    this,
                    tracker.trackerId,
                    tracker.id
                )) {
                    visibleTrackers.add(tracker);
                }
            }
            MonitoringRepository.publishDiscoveredTrackers(
                visibleTrackers,
                AppPreferences.getStaleAlarmMilliseconds(this)
            );
        } catch (Exception ignored) {
            MonitoringRepository.publishDiscoveryFailure();
        }
    }

    private void stopTrackerDiscovery() {
        if (trackerDiscoveryExecutor == null) {
            return;
        }
        trackerDiscoveryExecutor.shutdownNow();
        trackerDiscoveryExecutor = null;
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
            == PackageManager.PERMISSION_GRANTED) {
            startMonitoringService();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapWebView.onResume();
        applyLiveTrailResetIfChanged();
        MonitoringRepository.addListener(repositoryListener);
        startTrackerDiscovery();
        startHeadingUpdates();
    }

    private void applyLiveTrailResetIfChanged() {
        if (!mapReady) {
            return;
        }

        long currentResetAtMs = AppPreferences.getLiveTrailResetAtMs(this);
        if (currentResetAtMs == appliedLiveTrailResetAtMs) {
            return;
        }

        appliedLiveTrailResetAtMs = currentResetAtMs;
        mapWebView.evaluateJavascript(String.format(
            Locale.US,
            "window.resetLiveTrails && window.resetLiveTrails(%d);",
            currentResetAtMs
        ), null);
    }

    @Override
    protected void onPause() {
        stopTrackerDiscovery();
        stopHeadingUpdates();
        MonitoringRepository.removeListener(repositoryListener);
        trackersContainer.removeCallbacks(expireCards);
        mapWebView.onPause();
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (!AppPreferences.isAlarmSoundEnabled(this)) {
            stopService(new Intent(this, MonitoringService.class));
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && mapBackCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(mapBackCallback);
        }
        mapWebView.destroy();
        super.onDestroy();
    }

    private void updateMapBackNavigation() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        if (mapWebView.canGoBack()) {
            if (mapBackCallback == null) {
                // History notifications can lag behind a second Back gesture.
                mapBackCallback = this::onBackPressed;
                getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, mapBackCallback);
            }
        } else if (mapBackCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(mapBackCallback);
            mapBackCallback = null;
        }
    }

    // Keep WebView history for legacy dispatch even if the platform callback is unavailable.
    @SuppressLint("GestureBackNavigation")
    @Override
    public void onBackPressed() {
        if (mapWebView.canGoBack()) {
            mapWebView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
