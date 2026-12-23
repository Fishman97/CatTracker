package eu.pierami.cattracker;

import java.time.Instant;

public final class TrackerData {
    public enum State { ACTIVE, WAITING, OFFLINE, UNKNOWN }

    private static final long TIMEOUT_MS = 15_000L;
    private final Boolean gpsFix;
    private final Instant lastSeen;
    private final Instant firstSeen;
    private final long serverOffsetMs;
    private final int locationAgeMs;
    public final long id;
    public final String trackerId;
    public final String color;
    public final Double latitude;
    public final Double longitude;
    public final Double altitudeMeters;
    public final Double speedKmh;
    public final Integer satellites;
    public final Double hdop;
    public final Integer wifiRssi;
    public final Instant receivedAt;

    public TrackerData(
        long id,
        String trackerId,
        String color,
        Double latitude,
        Double longitude,
        Double altitudeMeters,
        Double speedKmh,
        Integer satellites,
        Double hdop,
        Integer wifiRssi,
        Instant receivedAt,
        Boolean gpsFix,
        Instant lastSeen,
        Instant firstSeen,
        Instant serverTime,
        long requestStartedMs,
        int locationAgeMs
    ) {
        this.id = id;
        this.trackerId = trackerId;
        this.color = color;
        this.latitude = latitude;
        this.longitude = longitude;
        this.altitudeMeters = altitudeMeters;
        this.speedKmh = speedKmh;
        this.satellites = satellites;
        this.hdop = hdop;
        this.wifiRssi = wifiRssi;
        this.receivedAt = receivedAt;
        this.gpsFix = gpsFix;
        this.lastSeen = lastSeen;
        this.firstSeen = firstSeen;
        // Count the full round trip so delayed responses cannot extend freshness.
        this.serverOffsetMs = serverTime == null ? 0 : serverTime.toEpochMilli() - requestStartedMs;
        this.locationAgeMs = locationAgeMs;
    }

    public boolean hasPosition() {
        return latitude != null && longitude != null && receivedAt != null;
    }

    public long updateAge(long now) {
        Instant reference = hasPosition() ? receivedAt : firstSeen;
        return reference == null ? 0L : Math.max(0L, now + serverOffsetMs - reference.toEpochMilli());
    }

    public State stateAt(long now) {
        long serverNow = now + serverOffsetMs;
        boolean hasPresence = gpsFix != null && lastSeen != null;
        if (hasPresence) {
            long age = serverNow - lastSeen.toEpochMilli();
            if (age < 0) return State.UNKNOWN;
            if (age > TIMEOUT_MS) return State.OFFLINE;
            if (!gpsFix) return State.WAITING;
        }
        if (!hasPosition() || locationAgeMs < 0 || locationAgeMs >= 3000) return State.UNKNOWN;
        long age = serverNow - receivedAt.toEpochMilli();
        // Marked fixes already passed the firmware and API age gate. Both clocks
        // expire from receipt so a valid report cannot outlive its GPS status.
        long fixAge = hasPresence ? age : age + locationAgeMs;
        return age >= 0 && fixAge <= TIMEOUT_MS ? State.ACTIVE : State.UNKNOWN;
    }
}
