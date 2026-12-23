package eu.pierami.cattracker;

import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

public final class MonitoringRepository {
    public interface Listener {
        void onSnapshot(Snapshot snapshot);
    }

    public static final class TrackerStatus {
        public final String name;
        public final TrackerData data;
        public final Float distanceMeters;
        public final boolean distanceAlarm;
        public final boolean stale;
        public final long updateAgeMs;

        public TrackerStatus(
            String name,
            TrackerData data,
            Float distanceMeters,
            boolean distanceAlarm,
            boolean stale,
            long updateAgeMs
        ) {
            this.name = name;
            this.data = data;
            this.distanceMeters = distanceMeters;
            this.distanceAlarm = distanceAlarm;
            this.stale = stale;
            this.updateAgeMs = updateAgeMs;
        }
    }

    public static final class Snapshot {
        public final boolean monitoring;
        public final boolean serverConnected;
        public final String serverMessage;
        public final Double phoneLatitude;
        public final Double phoneLongitude;
        public final Float phoneAccuracyMeters;
        public final List<TrackerStatus> trackers;
        public final List<String> alarmReasons;

        public Snapshot(
            boolean monitoring,
            boolean serverConnected,
            String serverMessage,
            Double phoneLatitude,
            Double phoneLongitude,
            Float phoneAccuracyMeters,
            List<TrackerStatus> trackers,
            List<String> alarmReasons
        ) {
            this.monitoring = monitoring;
            this.serverConnected = serverConnected;
            this.serverMessage = serverMessage;
            this.phoneLatitude = phoneLatitude;
            this.phoneLongitude = phoneLongitude;
            this.phoneAccuracyMeters = phoneAccuracyMeters;
            this.trackers = Collections.unmodifiableList(new ArrayList<>(trackers));
            this.alarmReasons = Collections.unmodifiableList(new ArrayList<>(alarmReasons));
        }

        public static Snapshot initial() {
            return new Snapshot(
                false,
                false,
                "Server not checked",
                null,
                null,
                null,
                Collections.emptyList(),
                Collections.emptyList()
            );
        }
    }

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final CopyOnWriteArrayList<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static volatile Snapshot current = Snapshot.initial();

    private MonitoringRepository() {
    }

    public static Snapshot getCurrent() {
        return current;
    }

    public static void addListener(Listener listener) {
        LISTENERS.addIfAbsent(listener);
        MAIN_HANDLER.post(() -> listener.onSnapshot(current));
    }

    public static void removeListener(Listener listener) {
        LISTENERS.remove(listener);
    }

    public static void publish(Snapshot snapshot) {
        current = snapshot;
        MAIN_HANDLER.post(() -> {
            for (Listener listener : LISTENERS) {
                listener.onSnapshot(snapshot);
            }
        });
    }

    public static void publishDiscoveredTrackers(
        List<TrackerData> discoveredTrackers,
        long staleAfterMs
    ) {
        Snapshot previous = current;
        if (previous.monitoring) {
            return;
        }

        long elapsedMs = android.os.SystemClock.elapsedRealtime();
        List<TrackerStatus> statuses = new ArrayList<>();
        for (TrackerData tracker : discoveredTrackers) {
            if (tracker.trackerId == null || tracker.trackerId.trim().isEmpty()) {
                continue;
            }

            long updateAgeMs = tracker.updateAge(elapsedMs);
            statuses.add(new TrackerStatus(
                tracker.trackerId.trim(),
                tracker,
                null,
                false,
                updateAgeMs > staleAfterMs,
                updateAgeMs
            ));
        }
        statuses.sort(Comparator.comparing(
            status -> status.name.toLowerCase(Locale.ROOT)
        ));

        publish(new Snapshot(
            false,
            true,
            "Server connected",
            previous.phoneLatitude,
            previous.phoneLongitude,
            previous.phoneAccuracyMeters,
            statuses,
            Collections.emptyList()
        ));
    }

    public static void publishDiscoveryFailure() {
        Snapshot previous = current;
        if (previous.monitoring) {
            return;
        }

        publish(new Snapshot(
            false,
            false,
            "Server unreachable",
            previous.phoneLatitude,
            previous.phoneLongitude,
            previous.phoneAccuracyMeters,
            previous.trackers,
            Collections.emptyList()
        ));
    }

    public static void markStopped() {
        Snapshot previous = current;
        publish(new Snapshot(
            false,
            previous.serverConnected,
            previous.serverMessage,
            previous.phoneLatitude,
            previous.phoneLongitude,
            previous.phoneAccuracyMeters,
            previous.trackers,
            Collections.emptyList()
        ));
    }
}
