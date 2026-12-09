package rw.slideos.launcher;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The SlideOS lock screen. Swiping up hands over to the phone's own unlock. */
public class LockActivity extends Activity {
    private WebView web;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private KeyguardManager km;
    private boolean pageReady;
    private float insetTop, insetBottom;
    private boolean unlocking;

    private final Runnable notifWatcher = new Runnable() { @Override public void run() {
        js("window.onNotifs && onNotifs()");
    }};

    private final BroadcastReceiver unlocked = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { close(); }
    };

    // If the page ever fails to draw, never leave the phone stuck behind a blank screen.
    private final Runnable watchdog = new Runnable() { @Override public void run() {
        if (!pageReady) close();
    }};

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        setShowWhenLocked(true);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        buildWebView();
        MediaListener.listeners.add(notifWatcher);
        registerReceiver(unlocked, new IntentFilter(Intent.ACTION_USER_PRESENT));
        ui.postDelayed(watchdog, 4000);
    }

    private void buildWebView() {
        web = new WebView(this);
        web.setBackgroundColor(0xFF000000);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setTextZoom(100);
        web.addJavascriptInterface(new Bridge(), "SlideLock");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!"slide.icon".equals(u.getHost())) return null;
                List<String> seg = u.getPathSegments();
                if (seg.size() < 2) return null;
                byte[] data = "pic".equals(seg.get(0)) ? Notifs.picBytes(LockActivity.this, seg.get(1))
                        : Main.iconBytes(LockActivity.this, seg.get(1));
                if (data == null) return null;
                Map<String, String> h = new HashMap<>();
                h.put("Access-Control-Allow-Origin", "*");
                return new WebResourceResponse("image/png", null, 200, "OK", h, new ByteArrayInputStream(data));
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
            @Override public void onPageFinished(WebView v, String url) { pageReady = true; pushInsets(); }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                close();
                return true;
            }
        });
        web.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets ins) {
                float d = getResources().getDisplayMetrics().density;
                insetTop = ins.getStableInsetTop() / d;
                insetBottom = ins.getStableInsetBottom() / d;
                pushInsets();
                return ins.consumeSystemWindowInsets();
            }
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/lock.html");
    }

    private void pushInsets() {
        if (pageReady) js("window.setInsets && setInsets(" + insetTop + "," + insetBottom + ")");
    }

    private void js(final String code) {
        ui.post(new Runnable() { @Override public void run() {
            if (web != null) web.evaluateJavascript(code, null);
        }});
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        unlocking = false;
        js("window.onShow && onShow()");
    }

    @Override protected void onResume() {
        super.onResume();
        unlocking = false;
        js("window.onShow && onShow()");
    }

    @Override public void onBackPressed() { unlock(null); }

    private void close() {
        if (isFinishing()) return;
        finish();
        overridePendingTransition(0, android.R.anim.fade_out);
    }

    /** Asks the phone to unlock (face, fingerprint or PIN), then runs "after". */
    private void unlock(final Runnable after) {
        if (unlocking) return;
        if (!km.isKeyguardLocked()) {
            if (after != null) after.run();
            close();
            return;
        }
        unlocking = true;
        km.requestDismissKeyguard(this, new KeyguardManager.KeyguardDismissCallback() {
            @Override public void onDismissSucceeded() {
                unlocking = false;
                if (after != null) after.run();
                close();
            }
            @Override public void onDismissCancelled() { unlocking = false; js("window.onUnlockCancelled && onUnlockCancelled()"); }
            @Override public void onDismissError() { unlocking = false; js("window.onUnlockCancelled && onUnlockCancelled()"); }
        });
    }

    @Override protected void onDestroy() {
        ui.removeCallbacks(watchdog);
        MediaListener.listeners.remove(notifWatcher);
        try { unregisterReceiver(unlocked); } catch (Exception ignored) { }
        if (web != null) { web.destroy(); web = null; }
        super.onDestroy();
    }

    public class Bridge {
        @JavascriptInterface public String notifs() { return Notifs.list(LockActivity.this, true); }
        @JavascriptInterface public boolean is24() { return android.text.format.DateFormat.is24HourFormat(LockActivity.this); }
        @JavascriptInterface public boolean secure() { return km.isKeyguardSecure(); }

        @JavascriptInterface public void unlock() {
            ui.post(new Runnable() { @Override public void run() { LockActivity.this.unlock(null); }});
        }

        /** Unlocks first, then opens the notification. */
        @JavascriptInterface public void openNotif(final String key) {
            ui.post(new Runnable() { @Override public void run() {
                LockActivity.this.unlock(new Runnable() { @Override public void run() {
                    Notifs.open(LockActivity.this, key);
                }});
            }});
        }

        /** Music buttons work without unlocking, like on the phone's own lock screen. */
        @JavascriptInterface public boolean mediaAction(String key, int idx) {
            return Notifs.action(LockActivity.this, key, idx, null);
        }

        @JavascriptInterface public void camera() {
            ui.post(new Runnable() { @Override public void run() {
                try {
                    startActivity(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE));
                } catch (Exception e) {
                    LockActivity.this.unlock(new Runnable() { @Override public void run() {
                        try { startActivity(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                        catch (Exception ignored) { }
                    }});
                }
            }});
        }

        @JavascriptInterface public void haptic() {
            ui.post(new Runnable() { @Override public void run() {
                if (web != null) web.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            }});
        }
    }
}
