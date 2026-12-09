package rw.slideos.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioManager;
import android.os.IBinder;

/**
 * Keeps the SlideOS lock screen ready: when the screen turns off it puts the lock screen
 * in place, so it is the first thing seen when the phone wakes up. The phone's own
 * lock (PIN, fingerprint, face) still sits behind it.
 */
public class LockService extends Service {
    static final String PREFS = "slideos";

    static boolean enabled(Context c) {
        return c.getSharedPreferences(PREFS, MODE_PRIVATE).getBoolean("lock", true);
    }

    static void start(Context c) {
        if (!enabled(c)) return;
        try { c.startForegroundService(new Intent(c, LockService.class)); } catch (Exception ignored) { }
    }

    static void setEnabled(Context c, boolean on) {
        c.getSharedPreferences(PREFS, MODE_PRIVATE).edit().putBoolean("lock", on).apply();
        if (on) start(c); else c.stopService(new Intent(c, LockService.class));
    }

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            if (!Intent.ACTION_SCREEN_OFF.equals(i.getAction())) return;
            // The screen also goes dark against your ear during a call; leave calls alone.
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null && am.getMode() != AudioManager.MODE_NORMAL) return;
            try {
                startActivity(new Intent(LockService.this, LockActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION
                                | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));
            } catch (Exception ignored) { }
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel ch = new NotificationChannel("lock", "Lock screen", NotificationManager.IMPORTANCE_MIN);
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, "lock")
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("SlideOS lock screen is on")
                .setContentIntent(open)
                .setOngoing(true)
                .build();
        startForeground(7, n);
        registerReceiver(screen, new IntentFilter(Intent.ACTION_SCREEN_OFF));
    }

    @Override public int onStartCommand(Intent i, int flags, int id) { return START_STICKY; }

    @Override public void onDestroy() {
        try { unregisterReceiver(screen); } catch (Exception ignored) { }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }

    /** Starts the lock screen again after the phone restarts or SlideOS is updated. */
    public static class Boot extends BroadcastReceiver {
        @Override public void onReceive(Context c, Intent i) { start(c); }
    }
}
