package it.pierami.cattracker;

import android.content.Context;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Handler;
import android.os.Looper;

public final class AlarmController {
    private static final long PATTERN_INTERVAL_MS = 1_600L;
    private static final long SECOND_BEEP_DELAY_MS = 320L;
    private static final int BEEP_DURATION_MS = 180;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ToneGenerator toneGenerator = new ToneGenerator(
        AudioManager.STREAM_ALARM,
        100
    );
    private boolean active;

    private final Runnable secondBeep = () -> {
        if (active) {
            toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, BEEP_DURATION_MS);
        }
    };

    private final Runnable beepPattern = new Runnable() {
        @Override
        public void run() {
            if (!active) {
                return;
            }
            toneGenerator.startTone(ToneGenerator.TONE_PROP_BEEP, BEEP_DURATION_MS);
            handler.postDelayed(secondBeep, SECOND_BEEP_DELAY_MS);
            handler.postDelayed(this, PATTERN_INTERVAL_MS);
        }
    };

    public AlarmController(Context context) {
    }

    public synchronized void setActive(boolean shouldBeActive) {
        if (shouldBeActive == active) {
            return;
        }

        active = shouldBeActive;
        if (active) {
            handler.post(beepPattern);
        } else {
            handler.removeCallbacks(beepPattern);
            handler.removeCallbacks(secondBeep);
            toneGenerator.stopTone();
        }
    }

    public synchronized void stop() {
        active = false;
        handler.removeCallbacks(beepPattern);
        handler.removeCallbacks(secondBeep);
        toneGenerator.stopTone();
        toneGenerator.release();
    }
}
