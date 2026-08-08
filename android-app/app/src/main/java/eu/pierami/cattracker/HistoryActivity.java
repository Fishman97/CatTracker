package eu.pierami.cattracker;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ImageButton;
import android.widget.TextView;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class HistoryActivity extends Activity {
    private static final DateTimeFormatter DATE_FORMATTER =
        DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy");

    private View root;
    private View header;
    private TextView dateButton;
    private ImageButton nextDayButton;
    private WebView mapWebView;
    private LocalDate selectedDate = LocalDate.now();
    private boolean mapReady;
    private int navigationInsetBottom;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureSystemBars();
        setContentView(R.layout.activity_history);

        root = findViewById(R.id.historyRoot);
        header = findViewById(R.id.historyHeader);
        dateButton = findViewById(R.id.historyDateButton);
        nextDayButton = findViewById(R.id.nextDayButton);
        mapWebView = findViewById(R.id.historyMapWebView);

        applySystemBarInsets();
        configureMap();
        findViewById(R.id.historyBackButton).setOnClickListener(view -> finish());
        findViewById(R.id.previousDayButton).setOnClickListener(view -> changeDay(-1));
        nextDayButton.setOnClickListener(view -> changeDay(1));
        dateButton.setOnClickListener(view -> showDatePicker());
        displaySelectedDate();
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
        final int headerBaseTop = header.getPaddingTop();
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            header.setPadding(
                header.getPaddingLeft(),
                headerBaseTop + insets.getSystemWindowInsetTop(),
                header.getPaddingRight(),
                header.getPaddingBottom()
            );
            navigationInsetBottom = insets.getSystemWindowInsetBottom();
            applyMapNavigationInset();
            return insets;
        });
        root.requestApplyInsets();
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
        mapWebView.addJavascriptInterface(
            new HistoryMapConfigBridge(),
            "CatTrackerHistoryConfig"
        );
        mapWebView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                mapReady = true;
                applyMapNavigationInset();
            }
        });
    }

    private void showDatePicker() {
        DatePickerDialog dialog = new DatePickerDialog(
            this,
            (picker, year, month, day) -> selectDate(LocalDate.of(year, month + 1, day)),
            selectedDate.getYear(),
            selectedDate.getMonthValue() - 1,
            selectedDate.getDayOfMonth()
        );
        dialog.getDatePicker().setMaxDate(System.currentTimeMillis());
        dialog.show();
    }

    private void changeDay(int offset) {
        LocalDate candidate = selectedDate.plusDays(offset);
        if (!candidate.isAfter(LocalDate.now())) {
            selectDate(candidate);
        }
    }

    private void selectDate(LocalDate date) {
        selectedDate = date;
        displaySelectedDate();
    }

    private void displaySelectedDate() {
        dateButton.setText(selectedDate.format(
            DATE_FORMATTER.withLocale(Locale.getDefault())
        ));
        boolean canMoveForward = selectedDate.isBefore(LocalDate.now());
        nextDayButton.setEnabled(canMoveForward);
        nextDayButton.setAlpha(canMoveForward ? 1.0f : 0.35f);
        mapReady = false;
        mapWebView.loadUrl("file:///android_asset/history_map.html");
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

    private final class HistoryMapConfigBridge {
        @JavascriptInterface
        public String getServerBaseUrl() {
            return AppConfig.SERVER_BASE_URL;
        }

        @JavascriptInterface
        public String getReaderApiToken() {
            return AppSecrets.READER_API_TOKEN;
        }

        @JavascriptInterface
        public String getFromIso() {
            return selectedDate
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toString();
        }

        @JavascriptInterface
        public String getToIso() {
            return selectedDate
                .plusDays(1)
                .atStartOfDay(ZoneId.systemDefault())
                .toInstant()
                .toString();
        }

        @JavascriptInterface
        public String getDateLabel() {
            return selectedDate.format(
                DATE_FORMATTER.withLocale(Locale.getDefault())
            );
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapWebView.onResume();
    }

    @Override
    protected void onPause() {
        mapWebView.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        mapWebView.destroy();
        super.onDestroy();
    }
}
