package eu.pierami.cattracker;

import java.time.Instant;

public final class PresenceTest {
    private static TrackerData report(Boolean fix, Long position, long age) {
        return new TrackerData(position == null ? 0 : 1, "Milo", "#ABCDEF", position == null ? null : 45.0, position == null ? null : 10.0, null, null, null, null, null, position == null ? null : Instant.ofEpochMilli(position), fix, fix == null ? null : Instant.ofEpochMilli(20_000), Instant.EPOCH, Instant.EPOCH, 0L, age);
    }

    public static void main(String[] args) {
        assert !TrackerData.reliableAccuracy(null, 25);
        assert !TrackerData.reliableAccuracy(Float.NaN, 25);
        assert !TrackerData.reliableAccuracy(-1f, 25);
        assert !TrackerData.reliableAccuracy(25.1f, 25);
        assert TrackerData.reliableAccuracy(25f, 25);
        TrackerData delayed = new TrackerData(0, "Milo", "#ABCDEF", null, null, null, null, null, null, null, null, false, Instant.EPOCH, Instant.EPOCH, Instant.ofEpochMilli(14_500), 1000, -1);
        assert delayed.expiresIn(1400) == 101;
        assert delayed.stateAt(2500) == TrackerData.State.OFFLINE;
        TrackerData startup = report(false, null, -1);
        assert !startup.hasPosition();
        assert startup.stateAt(20_001) == TrackerData.State.WAITING;
        assert startup.updateAge(20_001) == 20_001;
        assert startup.stateAt(35_000) == TrackerData.State.WAITING;
        assert startup.stateAt(35_001) == TrackerData.State.OFFLINE;
        TrackerData lost = report(false, 19_000L, 10);
        assert lost.hasPosition();
        assert lost.stateAt(20_001) == TrackerData.State.WAITING;
        assert lost.updateAge(31_000) == 12_000;
        assert report(true, 20_000L, 100).stateAt(20_001) == TrackerData.State.ACTIVE;
        assert report(true, 20_000L, 100).stateAt(35_001) == TrackerData.State.OFFLINE;
        assert report(null, 20_000L, 100).stateAt(20_001) == TrackerData.State.ACTIVE;
        assert report(null, 20_000L, 100).stateAt(35_001) == TrackerData.State.UNKNOWN;
        assert report(null, 20_000L, 4_294_967_296L).stateAt(20_001) == TrackerData.State.UNKNOWN;
        assert report(null, 20_000L, 3000).stateAt(20_001) == TrackerData.State.UNKNOWN;
        assert report(null, 20_000L, 2000).stateAt(34_000) == TrackerData.State.UNKNOWN;
        assert report(true, 20_000L, 2500).stateAt(33_000) == TrackerData.State.ACTIVE;
        assert report(true, null, 0).stateAt(20_001) == TrackerData.State.UNKNOWN;
    }
}
