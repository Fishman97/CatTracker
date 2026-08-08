package eu.pierami.cattracker;

import java.time.Instant;

public final class TrackerData {
    public final long id;
    public final String trackerId;
    public final String color;
    public final double latitude;
    public final double longitude;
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
        double latitude,
        double longitude,
        Double altitudeMeters,
        Double speedKmh,
        Integer satellites,
        Double hdop,
        Integer wifiRssi,
        Instant receivedAt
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
    }
}
