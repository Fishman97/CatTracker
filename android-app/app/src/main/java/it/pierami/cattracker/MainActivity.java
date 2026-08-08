package it.pierami.cattracker;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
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

public final class MainActivity extends Activity {
    private static final int PERMISSION_REQUEST_CODE = 100;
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
    private View rootScroll;
    private View headerContainer;
    private View alarmSoundChip;

    private boolean pendingMonitoringStart;
    private boolean mapReady;
    private int navigationInsetBottom;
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
        configureSystemBars();
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        setContentView(R.layout.activity_main);

        bindViews();
        applySystemBarInsets();
        configureMap();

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
    }

    private void configureSystemBars() {
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getWindow().setNavigationBarContrastEnforced(false);
        }
        getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        );
    }

    private void applySystemBarInsets() {
        final int headerBaseTop = headerContainer.getPaddingTop();
        final ViewGroup.MarginLayoutParams alarmChipLayoutParams =
            (ViewGroup.MarginLayoutParams) alarmSoundChip.getLayoutParams();
        final int alarmChipBaseBottom = alarmChipLayoutParams.bottomMargin;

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
            public void onPageFinished(WebView view, String url) {
                mapReady = true;
                applyMapNavigationInset();
                focusPhoneOnMap(MonitoringRepository.getCurrent());
            }
        });
        mapWebView.loadUrl("file:///android_asset/map.html");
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

    private static final class MapConfigBridge {
        @JavascriptInterface
        public String getServerBaseUrl() {
            return AppConfig.SERVER_BASE_URL;
        }

        @JavascriptInterface
        public String getReaderApiToken() {
            return AppSecrets.READER_API_TOKEN;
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

    private void renderTrackerCards(MonitoringRepository.Snapshot snapshot) {
        List<MonitoringRepository.TrackerStatus> statuses = snapshot.trackers;
        trackerEmptyState.setVisibility(statuses.isEmpty() ? View.VISIBLE : View.GONE);

        Set<String> activeNames = new HashSet<>();
        for (MonitoringRepository.TrackerStatus status : statuses) {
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
                trackerCards.put(status.name, views);
                trackersContainer.addView(root);
            }
            applyTrackerColor(
                views.colorIndicator,
                status.data == null ? "#1E7457" : status.data.color
            );
            boolean alarmActive = isTrackerAlarmActive(status, snapshot);
            views.alarmIndicator.setVisibility(alarmActive ? View.VISIBLE : View.GONE);
            views.alarmIndicator.setContentDescription("Alarm for " + status.name);
            renderTracker(status, views.state, views.coordinates);
        }

        for (String name : new ArrayList<>(trackerCards.keySet())) {
            if (!activeNames.contains(name)) {
                TrackerCardViews removed = trackerCards.remove(name);
                trackersContainer.removeView(removed.root);
            }
        }
    }

    private boolean isTrackerAlarmActive(
        MonitoringRepository.TrackerStatus status,
        MonitoringRepository.Snapshot snapshot
    ) {
        if (status.stale) {
            return true;
        }

        boolean phoneLocationIsPrecise = snapshot.phoneLatitude != null
            && snapshot.phoneLongitude != null
            && (snapshot.phoneAccuracyMeters == null
                || snapshot.phoneAccuracyMeters <= AppConfig.MAX_PHONE_ACCURACY_METERS);
        return phoneLocationIsPrecise
            && status.distanceMeters != null
            && status.distanceMeters > AppPreferences.getMaxDistanceMeters(this);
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
        TextView stateView,
        TextView coordinatesView
    ) {
        TrackerData data = status.data;
        if (data == null) {
            stateView.setText(status.stale ? "No signal" : "Waiting");
            stateView.setTextColor(getColor(status.stale ? R.color.danger : R.color.muted));
            coordinatesView.setText("Position — · distance — · sat — · H —");
            return;
        }

        float maxDistanceMeters = AppPreferences.getMaxDistanceMeters(this);
        boolean tooFar = status.distanceMeters != null
            && status.distanceMeters > maxDistanceMeters;
        String receivedAt = formatReceivedAt(data);
        if (status.stale) {
            stateView.setText(receivedAt + " · stale");
            stateView.setTextColor(getColor(R.color.danger));
        } else if (tooFar) {
            stateView.setText(String.format(
                Locale.ENGLISH,
                "%s · over %.0f m",
                receivedAt,
                maxDistanceMeters
            ));
            stateView.setTextColor(getColor(R.color.danger));
        } else {
            stateView.setText(receivedAt + " · " + formatAge(status.updateAgeMs));
            stateView.setTextColor(getColor(R.color.green));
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
            "%.5f, %.5f · %s · %s sat · H %s",
            data.latitude,
            data.longitude,
            distance,
            satellites,
            hdop
        ));
    }

    private static String formatAge(long ageMs) {
        long seconds = Math.max(0L, ageMs / 1_000L);
        return seconds < 2 ? "now" : seconds + " s ago";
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
            MonitoringRepository.publishDiscoveredTrackers(
                trackerApiClient.fetchTrackers(),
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
    protected void onResume() {
        super.onResume();
        MonitoringRepository.addListener(repositoryListener);
        startTrackerDiscovery();
        mapWebView.onResume();
    }

    @Override
    protected void onPause() {
        stopTrackerDiscovery();
        MonitoringRepository.removeListener(repositoryListener);
        mapWebView.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        mapWebView.destroy();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (mapWebView.canGoBack()) {
            mapWebView.goBack();
        } else {
            super.onBackPressed();
        }
    }
}
