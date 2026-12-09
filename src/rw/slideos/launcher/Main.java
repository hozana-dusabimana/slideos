package rw.slideos.launcher;

import android.Manifest;
import android.app.Activity;
import android.app.AppOpsManager;
import android.app.NotificationManager;
import android.app.SearchManager;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.location.Location;
import android.location.LocationManager;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.provider.CalendarContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.provider.Telephony;
import android.telephony.TelephonyManager;
import android.text.format.DateFormat;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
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
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class Main extends Activity {

    private WebView web;
    private final Handler ui = new Handler(Looper.getMainLooper());
    static final Map<String, byte[]> iconCache = new ConcurrentHashMap<>();
    private volatile boolean torchOn = false;
    private String torchId = null;
    private float insetTop = 24, insetBottom = 0, keyboard = 0;
    private boolean pageReady = false;
    private byte[] artBytes = null;
    private String artKey = "";
    private int artVersion = 0;

    private final BroadcastReceiver appsChanged = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            iconCache.clear();
            js("window.onAppsChanged && onAppsChanged()");
        }
    };

    private final Runnable notifWatcher = new Runnable() { @Override public void run() {
        js("window.onNotifs && onNotifs()");
    }};

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Window w = getWindow();
        w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        w.setStatusBarColor(Color.TRANSPARENT);
        w.setNavigationBarColor(Color.TRANSPARENT);
        w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);

        WebView.setWebContentsDebuggingEnabled(true);
        buildWebView();
        MediaListener.listeners.add(notifWatcher);
        LockService.start(this);

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(appsChanged, f);

        try {
            CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Boolean flash = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash != null && flash) { torchId = id; break; }
            }
            cm.registerTorchCallback(new CameraManager.TorchCallback() {
                @Override public void onTorchModeChanged(String id, boolean enabled) {
                    if (id.equals(torchId)) torchOn = enabled;
                }
            }, ui);
        } catch (Exception ignored) { }
    }

    private void buildWebView() {
        web = new WebView(this);
        web.setBackgroundColor(0xFF000000);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setTextZoom(100);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!"slide.icon".equals(u.getHost())) return null;
                List<String> seg = u.getPathSegments();
                if (seg.size() < 2) return null;
                byte[] data;
                String mime = "image/png";
                if ("art".equals(seg.get(0))) { data = artBytes; mime = "image/jpeg"; }
                else if ("pic".equals(seg.get(0))) data = Notifs.picBytes(Main.this, seg.get(1));
                else data = iconBytes(Main.this, seg.get(1));
                if (data == null) return null;
                Map<String, String> h = new HashMap<>();
                h.put("Access-Control-Allow-Origin", "*");
                h.put("Cache-Control", "max-age=86400");
                return new WebResourceResponse(mime, null, 200, "OK", h, new ByteArrayInputStream(data));
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
            @Override public void onPageFinished(WebView v, String url) { pageReady = true; pushInsets(); }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                ((android.view.ViewGroup) v.getParent()).removeView(v);
                v.destroy();
                pageReady = false;
                buildWebView();
                return true;
            }
        });
        web.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets ins) {
                float d = getResources().getDisplayMetrics().density;
                insetTop = ins.getStableInsetTop() / d;
                insetBottom = ins.getStableInsetBottom() / d;
                keyboard = Math.max(0, ins.getSystemWindowInsetBottom() - ins.getStableInsetBottom()) / d;
                pushInsets();
                return ins.consumeSystemWindowInsets();
            }
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    private void pushInsets() {
        if (pageReady) js("window.setInsets && setInsets(" + insetTop + "," + insetBottom + "," + keyboard + ")");
    }

    private void js(final String code) {
        ui.post(new Runnable() { @Override public void run() {
            if (web != null) web.evaluateJavascript(code, null);
        }});
    }

    @Override protected void onResume() { super.onResume(); js("window.onResumeApp && onResumeApp()"); }
    @Override protected void onPause() { super.onPause(); js("window.onPauseApp && onPauseApp()"); }
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (Intent.ACTION_MAIN.equals(i.getAction())) js("window.goHome && goHome()");
    }
    @Override public void onBackPressed() { js("window.onBack && onBack()"); }
    @Override protected void onDestroy() {
        MediaListener.listeners.remove(notifWatcher);
        try { unregisterReceiver(appsChanged); } catch (Exception ignored) { }
        super.onDestroy();
    }
    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        js("window.refreshAll && refreshAll()");
    }

    // ---------- icons ----------

    static byte[] iconBytes(Context ctx, String pkg) {
        byte[] hit = iconCache.get(pkg);
        if (hit != null) return hit;
        PackageManager pm = ctx.getPackageManager();
        Drawable d;
        try { d = pm.getApplicationIcon(pkg); } catch (Exception e) { d = pm.getDefaultActivityIcon(); }
        int S = 144;
        Bitmap bm = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        if (d instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable a = (AdaptiveIconDrawable) d;
            Path p = new Path();
            p.addRoundRect(new RectF(0, 0, S, S), S * 0.28f, S * 0.28f, Path.Direction.CW);
            c.clipPath(p);
            int pad = S / 4;
            Drawable bg = a.getBackground(), fg = a.getForeground();
            if (bg != null) { bg.setBounds(-pad, -pad, S + pad, S + pad); bg.draw(c); } else c.drawColor(Color.WHITE);
            if (fg != null) { fg.setBounds(-pad, -pad, S + pad, S + pad); fg.draw(c); }
        } else {
            d.setBounds(0, 0, S, S);
            d.draw(c);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bm.compress(Bitmap.CompressFormat.PNG, 100, out);
        bm.recycle();
        byte[] b = out.toByteArray();
        iconCache.put(pkg, b);
        return b;
    }

    // ---------- helpers ----------

    private boolean start(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private String resolvePkg(Intent i) {
        PackageManager pm = getPackageManager();
        try {
            ResolveInfo ri = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null && !"android".equals(ri.activityInfo.packageName)
                    && pm.getLaunchIntentForPackage(ri.activityInfo.packageName) != null)
                return ri.activityInfo.packageName;
            for (ResolveInfo r : pm.queryIntentActivities(i, 0)) {
                String p = r.activityInfo.packageName;
                if (pm.getLaunchIntentForPackage(p) != null) return p;
            }
        } catch (Exception ignored) { }
        return null;
    }

    private boolean hasMediaAccess() {
        String f = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return f != null && f.contains(getPackageName());
    }

    private MediaController controller() {
        try {
            MediaSessionManager m = (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
            List<MediaController> list = m.getActiveSessions(new ComponentName(this, MediaListener.class));
            MediaController best = null;
            for (MediaController mc : list) {
                PlaybackState st = mc.getPlaybackState();
                if (st != null && st.getState() == PlaybackState.STATE_PLAYING) return mc;
                if (best == null && mc.getMetadata() != null) best = mc;
            }
            return best;
        } catch (Exception e) {
            return null;
        }
    }

    private static String firstText(MediaMetadata md, String... keys) {
        for (String k : keys) {
            CharSequence t = md.getText(k);
            if (t != null && t.length() > 0) return t.toString();
        }
        return "";
    }

    private Set<String> homePackages() {
        Set<String> s = new HashSet<>();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo r : getPackageManager().queryIntentActivities(i, 0)) s.add(r.activityInfo.packageName);
        return s;
    }

    // ---------- bridge ----------

    public class Bridge {

        @JavascriptInterface
        public String apps() {
            JSONArray arr = new JSONArray();
            PackageManager pm = getPackageManager();
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            for (ResolveInfo r : pm.queryIntentActivities(i, 0)) {
                try {
                    if (getPackageName().equals(r.activityInfo.packageName)) continue;
                    JSONObject o = new JSONObject();
                    o.put("pkg", r.activityInfo.packageName);
                    o.put("cls", r.activityInfo.name);
                    o.put("label", r.loadLabel(pm).toString());
                    ApplicationInfo ai = r.activityInfo.applicationInfo;
                    o.put("cat", ai.category);
                    o.put("sys", (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0);
                    arr.put(o);
                } catch (Exception ignored) { }
            }
            return arr.toString();
        }

        @JavascriptInterface
        public boolean launch(String pkg, String cls) {
            Intent i;
            if (cls != null && cls.length() > 0) {
                i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                i.setComponent(new ComponentName(pkg, cls));
            } else {
                i = getPackageManager().getLaunchIntentForPackage(pkg);
                if (i == null) return false;
            }
            i.addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            return start(i);
        }

        @JavascriptInterface
        public String dock() {
            JSONObject o = new JSONObject();
            try {
                o.put("phone", resolvePkg(new Intent(Intent.ACTION_DIAL)));
                String sms = Telephony.Sms.getDefaultSmsPackage(Main.this);
                o.put("sms", sms != null ? sms : resolvePkg(new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))));
                o.put("browser", resolvePkg(new Intent(Intent.ACTION_VIEW, Uri.parse("http://example.com"))));
                Intent g = new Intent(Intent.ACTION_VIEW);
                g.setDataAndType(Uri.parse("content://media/external/images/media/1"), "image/*");
                o.put("gallery", resolvePkg(g));
                o.put("camera", resolvePkg(new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)));
                o.put("calendar", resolvePkg(new Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build())));
            } catch (Exception ignored) { }
            return o.toString();
        }

        @JavascriptInterface
        public String state() {
            JSONObject o = new JSONObject();
            ContentResolver cr = getContentResolver();
            try {
                WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
                o.put("wifi", wm != null && (wm.getWifiState() == WifiManager.WIFI_STATE_ENABLED || wm.getWifiState() == WifiManager.WIFI_STATE_ENABLING));
                BluetoothAdapter ba = BluetoothAdapter.getDefaultAdapter();
                o.put("bt", ba != null && (ba.getState() == BluetoothAdapter.STATE_ON || ba.getState() == BluetoothAdapter.STATE_TURNING_ON));
                o.put("air", Settings.Global.getInt(cr, Settings.Global.AIRPLANE_MODE_ON, 0) == 1);
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                o.put("dnd", nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL);
                o.put("canDnd", nm.isNotificationPolicyAccessGranted());
                o.put("torch", torchOn);
                o.put("hasTorch", torchId != null);
                o.put("rotLock", Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 1) == 0);
                o.put("bright", Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128));
                o.put("brightMax", brightMax());
                o.put("canWrite", Settings.System.canWrite(Main.this));
                AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                o.put("vol", am.getStreamVolume(AudioManager.STREAM_MUSIC));
                o.put("volMax", am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
                NetworkCapabilities nc = cm.getNetworkCapabilities(cm.getActiveNetwork());
                String net = "Offline";
                if (nc != null) {
                    if (nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) net = "Wi-Fi";
                    else if (nc.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) net = "Mobile data";
                    else net = "Online";
                }
                o.put("net", net);
                o.put("online", nc != null && nc.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED));
                TelephonyManager tm = (TelephonyManager) getSystemService(TELEPHONY_SERVICE);
                o.put("carrier", tm != null ? tm.getNetworkOperatorName() : "");
                BatteryManager bm = (BatteryManager) getSystemService(BATTERY_SERVICE);
                o.put("battery", bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY));
                o.put("charging", bm.isCharging());
            } catch (Exception ignored) { }
            return o.toString();
        }

        @JavascriptInterface
        public String toggle(String what) {
            ContentResolver cr = getContentResolver();
            try {
                switch (what) {
                    case "wifi": {
                        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
                        if (!wm.setWifiEnabled(!wm.isWifiEnabled())) start(new Intent(Settings.Panel.ACTION_WIFI));
                        break;
                    }
                    case "bt": {
                        BluetoothAdapter ba = BluetoothAdapter.getDefaultAdapter();
                        if (ba == null) break;
                        boolean ok = ba.isEnabled() ? ba.disable() : ba.enable();
                        if (!ok) start(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
                        break;
                    }
                    case "air":
                        start(new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS));
                        break;
                    case "dnd": {
                        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                        if (nm.isNotificationPolicyAccessGranted()) {
                            boolean on = nm.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL;
                            nm.setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_ALL
                                    : NotificationManager.INTERRUPTION_FILTER_PRIORITY);
                        } else start(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
                        break;
                    }
                    case "torch": {
                        if (torchId != null) {
                            CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
                            cm.setTorchMode(torchId, !torchOn);
                            torchOn = !torchOn;
                        }
                        break;
                    }
                    case "rot":
                        if (Settings.System.canWrite(Main.this)) {
                            boolean locked = Settings.System.getInt(cr, Settings.System.ACCELEROMETER_ROTATION, 1) == 0;
                            Settings.System.putInt(cr, Settings.System.ACCELEROMETER_ROTATION, locked ? 1 : 0);
                        } else openWriteSettings();
                        break;
                }
            } catch (Exception ignored) { }
            return state();
        }

        @JavascriptInterface
        public boolean setBrightness(int v) {
            if (!Settings.System.canWrite(Main.this)) { openWriteSettings(); return false; }
            ContentResolver cr = getContentResolver();
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, Math.max(1, Math.min(brightMax(), v)));
            return true;
        }

        @JavascriptInterface
        public void setVolume(int v) {
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            am.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0);
        }

        @JavascriptInterface
        public boolean open(String what) {
            switch (what) {
                case "internet": return start(new Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
                        || start(new Intent(Settings.ACTION_WIRELESS_SETTINGS));
                case "wifi": return start(new Intent(Settings.ACTION_WIFI_SETTINGS));
                case "bt": return start(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
                case "settings": return start(new Intent(Settings.ACTION_SETTINGS));
                case "display": return start(new Intent(Settings.ACTION_DISPLAY_SETTINGS));
                case "sound": return start(new Intent(Settings.ACTION_SOUND_SETTINGS));
                case "battery": return start(new Intent(Intent.ACTION_POWER_USAGE_SUMMARY));
                case "media": return start(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                case "usage": return start(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                case "calendar": {
                    Uri u = CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
                            .appendPath(String.valueOf(System.currentTimeMillis())).build();
                    return start(new Intent(Intent.ACTION_VIEW, u));
                }
                case "newEvent": return start(new Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI));
                case "weather": {
                    Intent i = new Intent(Intent.ACTION_WEB_SEARCH);
                    i.putExtra(SearchManager.QUERY, "weather");
                    return start(i) || start(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=weather")));
                }
                case "voice": return start(new Intent(Intent.ACTION_VOICE_COMMAND)) || start(new Intent(Intent.ACTION_ASSIST));
            }
            return false;
        }

        @JavascriptInterface
        public boolean ask(String q) {
            Intent i = new Intent(Intent.ACTION_WEB_SEARCH);
            i.putExtra(SearchManager.QUERY, q);
            return start(i) || start(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))));
        }

        @JavascriptInterface
        public void appInfo(String pkg) {
            start(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg)));
        }

        @JavascriptInterface
        public void uninstall(String pkg) {
            start(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg)));
        }

        @JavascriptInterface public String notifs() { return Notifs.list(Main.this); }
        @JavascriptInterface public boolean notifOpen(String key) { return Notifs.open(Main.this, key); }
        @JavascriptInterface public void notifDismiss(String key) { Notifs.dismiss(key); }
        @JavascriptInterface public void notifClearAll() { Notifs.clearAll(); }
        @JavascriptInterface public boolean notifAction(String key, int idx, String reply) { return Notifs.action(Main.this, key, idx, reply); }

        @JavascriptInterface
        public void notifications() {
            try {
                Object sb = getSystemService("statusbar");
                Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sb);
            } catch (Exception ignored) { }
        }

        @JavascriptInterface
        public void haptic() {
            ui.post(new Runnable() { @Override public void run() {
                if (web != null) web.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            }});
        }

        @JavascriptInterface
        public void toast(final String msg) {
            ui.post(new Runnable() { @Override public void run() {
                Toast.makeText(Main.this, msg, Toast.LENGTH_SHORT).show();
            }});
        }

        @JavascriptInterface
        public boolean is24() { return DateFormat.is24HourFormat(Main.this); }

        @JavascriptInterface
        public String location() {
            try {
                if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED)
                    return "null";
                LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
                Location best = null;
                for (String p : lm.getProviders(true)) {
                    Location l = lm.getLastKnownLocation(p);
                    if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
                }
                if (best == null) return "null";
                return "{\"lat\":" + best.getLatitude() + ",\"lon\":" + best.getLongitude() + "}";
            } catch (Exception e) {
                return "null";
            }
        }

        @JavascriptInterface
        public String media() {
            JSONObject o = new JSONObject();
            try {
                o.put("access", hasMediaAccess());
                MediaController mc = controller();
                if (mc == null) return o.toString();
                o.put("pkg", mc.getPackageName());
                MediaMetadata md = mc.getMetadata();
                if (md != null) {
                    String title = firstText(md, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
                    String artist = firstText(md, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
                            MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE, MediaMetadata.METADATA_KEY_ALBUM);
                    o.put("title", title);
                    o.put("artist", artist);
                    o.put("dur", md.getLong(MediaMetadata.METADATA_KEY_DURATION));
                    Bitmap art = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                    if (art == null) art = md.getBitmap(MediaMetadata.METADATA_KEY_ART);
                    if (art == null) art = md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
                    if (art != null) {
                        String key = title + "|" + artist + "|" + art.getWidth() + "x" + art.getHeight();
                        synchronized (Main.this) {
                            if (!key.equals(artKey)) {
                                Bitmap sc = Bitmap.createScaledBitmap(art, 256, 256 * art.getHeight() / Math.max(1, art.getWidth()), true);
                                ByteArrayOutputStream out = new ByteArrayOutputStream();
                                sc.compress(Bitmap.CompressFormat.JPEG, 88, out);
                                artBytes = out.toByteArray();
                                artKey = key;
                                artVersion++;
                            }
                        }
                        o.put("art", artVersion);
                    }
                }
                PlaybackState st = mc.getPlaybackState();
                if (st != null) {
                    boolean playing = st.getState() == PlaybackState.STATE_PLAYING;
                    long pos = st.getPosition();
                    if (playing && st.getLastPositionUpdateTime() > 0)
                        pos += (long) ((SystemClock.elapsedRealtime() - st.getLastPositionUpdateTime()) * st.getPlaybackSpeed());
                    o.put("playing", playing);
                    o.put("pos", pos);
                }
            } catch (Exception ignored) { }
            return o.toString();
        }

        @JavascriptInterface
        public void mediaCmd(String c) {
            MediaController mc = controller();
            if (mc != null) {
                MediaController.TransportControls t = mc.getTransportControls();
                switch (c) {
                    case "play": t.play(); break;
                    case "pause": t.pause(); break;
                    case "next": t.skipToNext(); break;
                    case "prev": t.skipToPrevious(); break;
                }
                return;
            }
            int code = "next".equals(c) ? KeyEvent.KEYCODE_MEDIA_NEXT
                    : "prev".equals(c) ? KeyEvent.KEYCODE_MEDIA_PREVIOUS : KeyEvent.KEYCODE_MEDIA_PLAY;
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        }

        @JavascriptInterface
        public String events() {
            if (checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return "null";
            JSONArray arr = new JSONArray();
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
            long start = c.getTimeInMillis(), end = start + 86400000L;
            Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
            ContentUris.appendId(b, start);
            ContentUris.appendId(b, end);
            Cursor cur = null;
            try {
                cur = getContentResolver().query(b.build(), new String[]{
                        CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                        CalendarContract.Instances.END, CalendarContract.Instances.DISPLAY_COLOR,
                        CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_ID},
                        null, null, CalendarContract.Instances.BEGIN + " ASC");
                while (cur != null && cur.moveToNext()) {
                    JSONObject o = new JSONObject();
                    o.put("title", cur.getString(0));
                    o.put("begin", cur.getLong(1));
                    o.put("end", cur.getLong(2));
                    o.put("color", cur.getInt(3));
                    o.put("allDay", cur.getInt(4) == 1);
                    o.put("id", cur.getLong(5));
                    arr.put(o);
                }
            } catch (Exception ignored) {
            } finally {
                if (cur != null) cur.close();
            }
            return arr.toString();
        }

        @JavascriptInterface
        public void openEvent(long id) {
            start(new Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)));
        }

        @JavascriptInterface
        public void requestCalendar() {
            ui.post(new Runnable() { @Override public void run() {
                requestPermissions(new String[]{Manifest.permission.READ_CALENDAR, Manifest.permission.ACCESS_COARSE_LOCATION}, 7);
            }});
        }

        @JavascriptInterface
        public String recents() {
            try {
                AppOpsManager aom = (AppOpsManager) getSystemService(APP_OPS_SERVICE);
                if (aom.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), getPackageName())
                        != AppOpsManager.MODE_ALLOWED) return "null";
                UsageStatsManager usm = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
                long now = System.currentTimeMillis();
                Map<String, UsageStats> m = usm.queryAndAggregateUsageStats(now - 3 * 86400000L, now);
                List<UsageStats> list = new ArrayList<>(m.values());
                Collections.sort(list, new java.util.Comparator<UsageStats>() {
                    @Override public int compare(UsageStats a, UsageStats b) {
                        return Long.compare(b.getLastTimeUsed(), a.getLastTimeUsed());
                    }
                });
                Set<String> homes = homePackages();
                PackageManager pm = getPackageManager();
                JSONArray arr = new JSONArray();
                for (UsageStats u : list) {
                    String p = u.getPackageName();
                    if (p.equals(getPackageName()) || homes.contains(p) || u.getTotalTimeInForeground() < 1000) continue;
                    if (pm.getLaunchIntentForPackage(p) == null) continue;
                    JSONObject o = new JSONObject();
                    o.put("pkg", p);
                    o.put("label", pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString());
                    o.put("last", u.getLastTimeUsed());
                    arr.put(o);
                    if (arr.length() >= 10) break;
                }
                return arr.toString();
            } catch (Exception e) {
                return "[]";
            }
        }
    }

    /** Some phones (this MediaTek/Unisoc Infinix) use a 0-4095 brightness range instead of 0-255. */
    private int brightMax() {
        int max = 255;
        try {
            int id = android.content.res.Resources.getSystem().getIdentifier("config_screenBrightnessSettingMaximum", "integer", "android");
            if (id != 0) max = Math.max(max, android.content.res.Resources.getSystem().getInteger(id));
        } catch (Exception ignored) { }
        int cur = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 0);
        if (cur > max) max = cur > 1023 ? 4095 : 1023;
        return max;
    }

    private void openWriteSettings() {
        start(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName())));
    }
}
