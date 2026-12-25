package dev.pi0trdotsys.homebrewweather;

import android.webkit.WebView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import java.net.URI;

/** Back in the settings, the radar and the other screens returns to the forecast; only on the forecast does it leave the app. */
final class BackButton {

    private BackButton() {}

    /** The forecast is the page at the root of the app's address. An address that can't be read counts as it, so Back never gets stuck. */
    static boolean isForecast(String url) {
        if (url == null) return true;
        try {
            String path = URI.create(url).getPath();
            return path == null || path.isEmpty() || path.equals("/") || path.equals("/index.html");
        } catch (IllegalArgumentException e) {
            return true;
        }
    }

    static void install(AppCompatActivity activity, WebView webView) {
        activity.getOnBackPressedDispatcher().addCallback(activity, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (isForecast(webView.getUrl())) {
                    setEnabled(false);
                    activity.getOnBackPressedDispatcher().onBackPressed();
                    setEnabled(true);
                } else if (webView.canGoBack()) {
                    webView.goBack();
                } else {
                    // A screen opened by a notification: there may be nothing before it to go back to.
                    webView.evaluateJavascript("location.replace('/')", null);
                }
            }
        });
    }
}
