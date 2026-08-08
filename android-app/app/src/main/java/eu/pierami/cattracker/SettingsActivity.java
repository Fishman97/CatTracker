package eu.pierami.cattracker;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public final class SettingsActivity extends Activity {
    private View root;
    private View header;
    private EditText maxDistanceInput;
    private EditText staleAlarmSecondsInput;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        root = findViewById(R.id.settingsRoot);
        header = findViewById(R.id.settingsHeader);
        maxDistanceInput = findViewById(R.id.maxDistanceInput);
        staleAlarmSecondsInput = findViewById(R.id.staleAlarmSecondsInput);
        Button saveButton = findViewById(R.id.saveSettingsButton);
        Button resetLiveTrailsButton = findViewById(R.id.resetLiveTrailsButton);
        TextView phoneAccuracyDescription = findViewById(
            R.id.phoneAccuracyDescription
        );

        applySystemBarInsets();
        findViewById(R.id.settingsBackButton).setOnClickListener(view -> finish());
        saveButton.setOnClickListener(view -> saveSettings());
        resetLiveTrailsButton.setOnClickListener(view -> confirmLiveTrailReset());

        maxDistanceInput.setText(formatDistance(
            AppPreferences.getMaxDistanceMeters(this)
        ));
        staleAlarmSecondsInput.setText(Integer.toString(
            AppPreferences.getStaleAlarmSeconds(this)
        ));
        phoneAccuracyDescription.setText(String.format(
            Locale.ENGLISH,
            "Distance alarms are paused when phone GPS accuracy is worse than %.0f m. "
                + "This prevents false alarms from imprecise phone positions.",
            AppConfig.MAX_PHONE_ACCURACY_METERS
        ));
    }

    private void applySystemBarInsets() {
        final int headerBaseTop = header.getPaddingTop();
        final int rootBaseBottom = root.getPaddingBottom();

        root.setOnApplyWindowInsetsListener((view, insets) -> {
            header.setPadding(
                header.getPaddingLeft(),
                headerBaseTop + insets.getSystemWindowInsetTop(),
                header.getPaddingRight(),
                header.getPaddingBottom()
            );
            view.setPadding(
                view.getPaddingLeft(),
                view.getPaddingTop(),
                view.getPaddingRight(),
                rootBaseBottom + insets.getSystemWindowInsetBottom()
            );
            return insets;
        });
        root.requestApplyInsets();
    }

    private void saveSettings() {
        String rawDistance = maxDistanceInput.getText().toString().trim();
        float distanceMeters;
        try {
            distanceMeters = Float.parseFloat(rawDistance.replace(',', '.'));
        } catch (NumberFormatException exception) {
            maxDistanceInput.setError("Enter a valid distance");
            return;
        }

        if (distanceMeters < AppConfig.MIN_MAX_DISTANCE_METERS
            || distanceMeters > AppConfig.MAX_MAX_DISTANCE_METERS) {
            maxDistanceInput.setError(String.format(
                Locale.ENGLISH,
                "Choose a value from %.0f to %.0f metres",
                AppConfig.MIN_MAX_DISTANCE_METERS,
                AppConfig.MAX_MAX_DISTANCE_METERS
            ));
            return;
        }

        String rawStaleSeconds = staleAlarmSecondsInput.getText().toString().trim();
        int staleAlarmSeconds;
        try {
            staleAlarmSeconds = Integer.parseInt(rawStaleSeconds);
        } catch (NumberFormatException exception) {
            staleAlarmSecondsInput.setError("Enter a valid number of seconds");
            return;
        }

        if (staleAlarmSeconds < AppConfig.MIN_STALE_ALARM_SECONDS
            || staleAlarmSeconds > AppConfig.MAX_STALE_ALARM_SECONDS) {
            staleAlarmSecondsInput.setError(String.format(
                Locale.ENGLISH,
                "Choose a value from %d to %d seconds",
                AppConfig.MIN_STALE_ALARM_SECONDS,
                AppConfig.MAX_STALE_ALARM_SECONDS
            ));
            return;
        }

        AppPreferences.setMaxDistanceMeters(this, distanceMeters);
        AppPreferences.setStaleAlarmSeconds(this, staleAlarmSeconds);
        Toast.makeText(this, "Settings saved", Toast.LENGTH_SHORT).show();
        finish();
    }

    private void confirmLiveTrailReset() {
        new AlertDialog.Builder(this)
            .setTitle("Start a new live trail?")
            .setMessage(
                "The trails on the main map will restart from the next positions. "
                    + "Saved daily route history will not be deleted."
            )
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Reset trail", (dialog, which) -> {
                AppPreferences.resetLiveTrails(this);
                Toast.makeText(
                    this,
                    "Live trails reset",
                    Toast.LENGTH_SHORT
                ).show();
            })
            .show();
    }

    private static String formatDistance(float distanceMeters) {
        if (distanceMeters == Math.round(distanceMeters)) {
            return Integer.toString(Math.round(distanceMeters));
        }
        return String.format(Locale.ENGLISH, "%.1f", distanceMeters);
    }
}
