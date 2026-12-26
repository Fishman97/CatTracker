package eu.pierami.cattracker;

import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.Window;

final class MapSystemBars {
    private MapSystemBars() {}

    static void configure(Window window) {
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.setNavigationBarContrastEnforced(false);
        }
        window.getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        );
    }
}
