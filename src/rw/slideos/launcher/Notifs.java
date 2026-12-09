package rw.slideos.launcher;

import android.app.Notification;
import android.app.RemoteInput;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Reads and acts on the phone's notifications for the home screen and the lock screen. */
final class Notifs {
    private Notifs() { }


    static StatusBarNotification findNotif(String key) {
        MediaListener l = MediaListener.live;
        if (l == null || key == null) return null;
        try {
            StatusBarNotification[] all = l.getActiveNotifications(new String[] { key });
            if (all != null && all.length > 0) return all[0];
        } catch (Exception ignored) { }
        return null;
    }

    /** The notification's own picture (a contact photo, a thumbnail), as a PNG. */
    static byte[] picBytes(Context ctx, String key) {
        StatusBarNotification s = findNotif(key);
        if (s == null) return null;
        try {
            Icon ic = s.getNotification().getLargeIcon();
            if (ic == null) return null;
            Drawable d = ic.loadDrawable(ctx);
            if (d == null) return null;
            int S = 132;
            Bitmap bm = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bm);
            d.setBounds(0, 0, S, S);
            d.draw(c);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bm.compress(Bitmap.CompressFormat.PNG, 100, out);
            bm.recycle();
            return out.toByteArray();
        } catch (Exception e) { return null; }
    }

    static boolean listenerAllowed(Context ctx) {
        String flat = Settings.Secure.getString(ctx.getContentResolver(), "enabled_notification_listeners");
        return flat != null && flat.contains(ctx.getPackageName());
    }

    private static String str(CharSequence c) { return c == null ? "" : c.toString().trim(); }

    /** Active notifications, newest first. "null" when SlideOS isn't allowed to read them. */
    static String list(Context ctx) { return list(ctx, false); }

    /** For the lock screen: follows the phone's "notifications on lock screen" settings. */
    static String list(Context ctx, boolean lock) {
        boolean showPrivate = true;
        if (lock) {
            if (Settings.Secure.getInt(ctx.getContentResolver(), "lock_screen_show_notifications", 1) == 0) return "[]";
            showPrivate = Settings.Secure.getInt(ctx.getContentResolver(), "lock_screen_allow_private_notifications", 1) != 0;
        }
        MediaListener l = MediaListener.live;
        if (l == null) {
            if (!listenerAllowed(ctx)) return "null";
            try { NotificationListenerService.requestRebind(new ComponentName(ctx, MediaListener.class)); } catch (Exception ignored) { }
            return "[]";
        }
        StatusBarNotification[] all;
        try { all = l.getActiveNotifications(); } catch (Exception e) { return "[]"; }
        if (all == null) return "[]";
        List<StatusBarNotification> list = new ArrayList<>();
        Set<String> groupsWithChildren = new HashSet<>();
        for (StatusBarNotification s : all) {
            if ((s.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) == 0) groupsWithChildren.add(s.getGroupKey());
        }
        for (StatusBarNotification s : all) {
            Notification n = s.getNotification();
            if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0 && groupsWithChildren.contains(s.getGroupKey())) continue;
            if (ctx.getPackageName().equals(s.getPackageName())) continue;
            list.add(s);
        }
        Collections.sort(list, new java.util.Comparator<StatusBarNotification>() {
            @Override public int compare(StatusBarNotification a, StatusBarNotification b) {
                return Long.compare(b.getPostTime(), a.getPostTime());
            }
        });
        JSONArray arr = new JSONArray();
        PackageManager pm = ctx.getPackageManager();
        for (StatusBarNotification s : list) {
            try {
                Notification n = s.getNotification();
                boolean media = n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION);
                boolean hide = false;
                if (lock && !media) {
                    if (n.visibility == Notification.VISIBILITY_SECRET) continue;
                    if (!showPrivate && n.visibility != Notification.VISIBILITY_PUBLIC) {
                        if (n.publicVersion != null) n = n.publicVersion; else hide = true;
                    }
                }
                Bundle x = n.extras;
                String title = str(x.getCharSequence(Notification.EXTRA_TITLE));
                String text = str(x.getCharSequence(Notification.EXTRA_BIG_TEXT));
                if (text.isEmpty()) text = str(x.getCharSequence(Notification.EXTRA_TEXT));
                if (text.isEmpty()) {
                    CharSequence[] lines = x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
                    if (lines != null && lines.length > 0) text = str(lines[lines.length - 1]);
                }
                if (hide) { title = ""; text = "Unlock to see this"; }
                if (title.isEmpty() && text.isEmpty()) continue;
                JSONObject o = new JSONObject();
                o.put("key", s.getKey());
                o.put("pkg", s.getPackageName());
                String app;
                try { app = pm.getApplicationLabel(pm.getApplicationInfo(s.getPackageName(), 0)).toString(); }
                catch (Exception e) { app = s.getPackageName(); }
                o.put("app", app);
                o.put("title", title);
                o.put("text", text);
                o.put("sub", str(x.getCharSequence(Notification.EXTRA_SUB_TEXT)));
                o.put("time", s.getPostTime());
                o.put("clear", s.isClearable());
                o.put("pic", !hide && n.getLargeIcon() != null);
                o.put("media", media);
                JSONArray acts = new JSONArray();
                if (n.actions != null && (!lock || media)) {
                    for (int i = 0; i < n.actions.length && acts.length() < 3; i++) {
                        Notification.Action a = n.actions[i];
                        if (a == null || a.actionIntent == null || str(a.title).isEmpty()) continue;
                        JSONObject ao = new JSONObject();
                        ao.put("i", i);
                        ao.put("t", str(a.title));
                        RemoteInput[] ri = a.getRemoteInputs();
                        ao.put("reply", ri != null && ri.length > 0);
                        acts.put(ao);
                    }
                }
                o.put("acts", acts);
                arr.put(o);
            } catch (Exception ignored) { }
        }
        return arr.toString();
    }

    static boolean open(Context ctx, String key) {
        StatusBarNotification s = findNotif(key);
        if (s == null) return false;
        Notification n = s.getNotification();
        boolean ok = false;
        if (n.contentIntent != null) {
            try { n.contentIntent.send(); ok = true; } catch (Exception ignored) { }
        }
        if (!ok) {
            Intent i = ctx.getPackageManager().getLaunchIntentForPackage(s.getPackageName());
            if (i != null) try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); ok = true; } catch (Exception ignored) { }
        }
        if (ok && (n.flags & Notification.FLAG_AUTO_CANCEL) != 0) {
            MediaListener l = MediaListener.live;
            if (l != null) try { l.cancelNotification(key); } catch (Exception ignored) { }
        }
        return ok;
    }

    static void dismiss(String key) {
        MediaListener l = MediaListener.live;
        if (l != null) try { l.cancelNotification(key); } catch (Exception ignored) { }
    }

    static void clearAll() {
        MediaListener l = MediaListener.live;
        if (l != null) try { l.cancelAllNotifications(); } catch (Exception ignored) { }
    }

    /** Presses one of the notification's buttons; with text, answers a reply button. */
    static boolean action(Context ctx, String key, int idx, String reply) {
        StatusBarNotification s = findNotif(key);
        if (s == null) return false;
        Notification n = s.getNotification();
        if (n.actions == null || idx < 0 || idx >= n.actions.length) return false;
        Notification.Action a = n.actions[idx];
        try {
            RemoteInput[] ri = a.getRemoteInputs();
            if (ri != null && ri.length > 0 && reply != null) {
                Intent in = new Intent();
                Bundle b = new Bundle();
                for (RemoteInput r : ri) b.putCharSequence(r.getResultKey(), reply);
                RemoteInput.addResultsToIntent(ri, in, b);
                a.actionIntent.send(ctx, 0, in);
            } else {
                a.actionIntent.send();
            }
            return true;
        } catch (Exception e) { return false; }
    }

}
