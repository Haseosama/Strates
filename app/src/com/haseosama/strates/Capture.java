package com.haseosama.strates;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Parcelable;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.io.File;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** Reçoit les notifications, les trie et les range dans l'historique. */
public class Capture extends NotificationListenerService {
    static volatile boolean connected;
    static volatile Runnable onChange;

    /** Actions encore utilisables (répondre, ouvrir), gardées en mémoire tant que le service vit. */
    static final Map<String, Notification.Action> REPLY = lru();
    static final Map<String, PendingIntent> OPEN = lru();

    private static <T> Map<String, T> lru() {
        return Collections.synchronizedMap(new LinkedHashMap<String, T>(64, .75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, T> e) { return size() > 300; }
        });
    }

    private static final Set<String> SKIP_CAT = new HashSet<String>(Arrays.asList(
            "progress", "service", "sys", "transport", "navigation", "alarm", "err",
            "stopwatch", "workout", "location_sharing"));
    private static final Set<String> SOCIAL = new HashSet<String>(Arrays.asList(
            "com.instagram.android", "com.instagram.barcelona", "com.facebook.katana", "com.facebook.lite",
            "com.twitter.android", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.reddit.frontpage",
            "com.linkedin.android", "com.pinterest", "com.google.android.youtube", "tv.twitch.android.app",
            "xyz.blueskyweb.app", "org.joinmastodon.android", "com.bereal.ft", "com.tumblr", "com.facebook.pages.app"));
    private static final Set<String> CHAT = new HashSet<String>(Arrays.asList(
            "com.whatsapp", "com.whatsapp.w4b", "com.facebook.orca", "org.telegram.messenger", "org.thoughtcrime.securesms",
            "com.discord", "com.snapchat.android", "com.google.android.apps.messaging", "com.android.mms",
            "com.samsung.android.messaging", "com.viber.voip", "com.Slack", "com.microsoft.teams", "com.skype.raider"));
    private static final Set<String> MAIL = new HashSet<String>(Arrays.asList(
            "com.google.android.gm", "com.microsoft.office.outlook", "com.yahoo.mobile.client.android.mail",
            "ch.protonmail.android", "com.android.email", "com.samsung.android.email.provider", "com.fsck.k9",
            "net.thunderbird.android", "com.orange.mail.fr", "eu.faircode.email"));

    private HandlerThread thread;
    private Handler work;

    @Override public void onCreate() {
        super.onCreate();
        thread = new HandlerThread("capture");
        thread.start();
        work = new Handler(thread.getLooper());
    }

    @Override public void onDestroy() {
        connected = false;
        thread.quitSafely();
        super.onDestroy();
    }

    @Override public void onListenerConnected() {
        connected = true;
        work.post(new Runnable() {
            @Override public void run() {
                try {
                    Store.get(Capture.this).prune();
                    StatusBarNotification[] all = getActiveNotifications();
                    if (all != null) for (StatusBarNotification s : all) handle(s);
                } catch (Exception ignored) { }
                changed();
            }
        });
    }

    // Appelé par Android 7+ ; absent des stubs utilisés pour compiler, d'où l'absence de @Override.
    public void onListenerDisconnected() { connected = false; }

    @Override public void onNotificationPosted(final StatusBarNotification s) {
        work.post(new Runnable() {
            @Override public void run() {
                try { if (handle(s)) changed(); } catch (Exception ignored) { }
            }
        });
    }

    @Override public void onNotificationRemoved(StatusBarNotification s) { }

    static void changed() {
        Runnable r = onChange;
        if (r != null) r.run();
    }

    static String str(CharSequence c) { return c == null ? "" : c.toString().trim(); }

    static String hash(String s) {
        long h = 1125899906842597L;
        for (int i = 0; i < s.length(); i++) h = 31 * h + s.charAt(i);
        return Long.toHexString(h);
    }

    static String category(String pkg, String cat) {
        if ("call".equals(cat) || "missed_call".equals(cat)) return "call";
        if (MAIL.contains(pkg) || "email".equals(cat)) return "mail";
        if (CHAT.contains(pkg) || "msg".equals(cat)) return "msg";
        if (SOCIAL.contains(pkg) || "social".equals(cat)) return "social";
        return "other";
    }

    private boolean handle(StatusBarNotification s) {
        String pkg = s.getPackageName();
        Notification n = s.getNotification();
        if (n == null || pkg.equals(getPackageName()) || pkg.equals("android") || pkg.equals("com.android.systemui")) return false;
        if ((n.flags & (Notification.FLAG_ONGOING_EVENT | Notification.FLAG_FOREGROUND_SERVICE)) != 0) return false;
        // Un résumé de groupe fait doublon, sauf quand un réseau social n'envoie que lui.
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0 && (!SOCIAL.contains(pkg) || hasChildren(s))) return false;
        if (n.category != null && SKIP_CAT.contains(n.category)) return false;
        Store db = Store.get(this);
        if (db.hidden().contains(pkg)) return false;

        Bundle x = n.extras;
        if (x == null || x.containsKey("android.mediaSession")) return false;
        String key = s.getKey(), cat = category(pkg, n.category), app = appName(pkg);
        // Les appels classiques viennent du journal d'appels dès que l'accès est donné.
        if ("call".equals(cat) && (pkg.contains("dialer") || pkg.contains("telecom") || pkg.contains("incallui"))
                && checkSelfPermission("android.permission.READ_CALL_LOG") == PackageManager.PERMISSION_GRANTED) return false;

        String title = str(x.getCharSequence(Notification.EXTRA_TITLE));
        String text = str(x.getCharSequence(Notification.EXTRA_TEXT));
        String big = str(x.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (big.length() > text.length()) text = big;
        if (text.isEmpty()) {
            CharSequence[] lines = x.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if (lines != null) {
                StringBuilder b = new StringBuilder();
                for (CharSequence l : lines) b.append(b.length() > 0 ? "\n" : "").append(str(l));
                text = b.toString();
            }
        }

        if (n.contentIntent != null) OPEN.put(key, n.contentIntent);
        if (n.actions != null) for (Notification.Action a : n.actions)
            if (a != null && a.actionIntent != null && a.getRemoteInputs() != null)
                for (RemoteInput r : a.getRemoteInputs()) if (r.getAllowFreeFormInput()) { REPLY.put(key, a); break; }

        saveIcon(db, pkg);
        String pic = "";
        Object p = x.get(Notification.EXTRA_PICTURE);
        if (p == null) p = x.get("android.pictureIcon");
        String picName = "p_" + hash(key + title + text + s.getPostTime()) + ".jpg";

        Parcelable[] msgs = x.getParcelableArray("android.messages");
        if (msgs != null && msgs.length > 0) {
            String conv = str(x.getCharSequence("android.conversationTitle"));
            boolean group = x.getBoolean("android.isGroupConversation", !conv.isEmpty());
            if (group && conv.isEmpty()) conv = title;
            String self = str(x.getCharSequence("android.selfDisplayName"));
            String av = avatar(db, n, pkg, group ? conv : title);
            boolean any = false;
            for (Parcelable q : msgs) {
                if (!(q instanceof Bundle)) continue;
                Bundle m = (Bundle) q;
                String body = str(m.getCharSequence("text"));
                String who = str(m.getCharSequence("sender"));
                long t = m.getLong("time", s.getPostTime());
                if (t <= 0) t = s.getPostTime();
                boolean out = who.isEmpty() || who.equals(self); // expéditeur absent = soi-même
                if (out) who = group ? conv : title;
                if (body.isEmpty() || who.isEmpty()) continue;
                String mine = q == msgs[msgs.length - 1] ? store(db, p, picName) : "";
                any |= db.add(hash(pkg + "|" + (group ? conv : who) + "|" + out + "|" + t + "|" + body), pkg, app, cat, who,
                        group ? conv : "", body, t, out, av, mine, key, out ? 120000 : 0);
            }
            return any;
        }

        if (title.isEmpty() && text.isEmpty()) return false;
        if (title.isEmpty()) title = app;
        pic = store(db, p, picName);
        long t = s.getPostTime();
        return db.add(hash(key + "|" + title + "|" + text + "|" + t), pkg, app, cat, title, "", text, t, false,
                avatar(db, n, pkg, title), pic, key, 600000);
    }

    private boolean hasChildren(StatusBarNotification s) {
        StatusBarNotification[] all = getActiveNotifications();
        if (all != null) for (StatusBarNotification o : all)
            if (!o.getKey().equals(s.getKey()) && s.getGroupKey().equals(o.getGroupKey())) return true;
        return false;
    }

    private String store(Store db, Object p, String name) {
        if (p instanceof Bitmap) return db.save(name, (Bitmap) p, 1080);
        if (p instanceof Icon) try { return db.save(name, ((Icon) p).loadDrawable(this), 1080); } catch (Exception ignored) { }
        return "";
    }

    private String avatar(Store db, Notification n, String pkg, String who) {
        try {
            Icon i = n.getLargeIcon();
            if (i != null) return db.save("a_" + hash(pkg + who) + ".png", i.loadDrawable(this), 192);
        } catch (Exception ignored) { }
        return "";
    }

    private void saveIcon(Store db, String pkg) { saveIcon(this, db, pkg); }

    static void saveIcon(Context c, Store db, String pkg) {
        String name = "i_" + pkg + ".png";
        if (new File(db.dir(), name).exists()) return;
        try { db.save(name, c.getPackageManager().getApplicationIcon(pkg), 144); } catch (Exception ignored) { }
    }

    private String appName(String pkg) {
        PackageManager pm = getPackageManager();
        try { return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); } catch (Exception e) { return pkg; }
    }

    static boolean reply(Context c, String key, String text) {
        Notification.Action a = REPLY.get(key);
        if (a == null) return false;
        try {
            Bundle b = new Bundle();
            for (RemoteInput r : a.getRemoteInputs()) if (r.getAllowFreeFormInput()) b.putCharSequence(r.getResultKey(), text);
            Intent i = new Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
            RemoteInput.addResultsToIntent(a.getRemoteInputs(), i, b);
            a.actionIntent.send(c, 0, i);
            return true;
        } catch (PendingIntent.CanceledException e) {
            REPLY.remove(key);
            return false;
        }
    }

    /** Relance l'écoute si le système l'a coupée (fréquent sur HyperOS). */
    static void rebind(Context c) {
        try {
            NotificationListenerService.class.getMethod("requestRebind", ComponentName.class)
                    .invoke(null, new ComponentName(c, Capture.class));
        } catch (Exception ignored) { }
    }
}
