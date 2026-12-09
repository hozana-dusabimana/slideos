package rw.slideos.launcher;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Lets the launcher read the active music session and the phone's notifications,
 * and tells the launcher whenever a notification arrives or goes away.
 */
public class MediaListener extends NotificationListenerService {
    static volatile MediaListener live;
    static final CopyOnWriteArrayList<Runnable> listeners = new CopyOnWriteArrayList<>();

    @Override public void onListenerConnected() { live = this; ping(); }
    @Override public void onListenerDisconnected() { if (live == this) live = null; }
    @Override public void onDestroy() { if (live == this) live = null; super.onDestroy(); }
    @Override public void onNotificationPosted(StatusBarNotification s) { ping(); }
    @Override public void onNotificationRemoved(StatusBarNotification s) { ping(); }

    private static void ping() {
        for (Runnable r : listeners) r.run();
    }
}
