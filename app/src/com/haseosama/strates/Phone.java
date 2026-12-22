package com.haseosama.strates;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.provider.Telephony;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Lit le journal d'appels et les SMS déjà présents sur le téléphone (accès facultatifs). */
final class Phone {
    private static final Map<String, String[]> CONTACTS = new HashMap<String, String[]>();

    static boolean can(Context c, String p) {
        return c.checkSelfPermission("android.permission." + p) == PackageManager.PERMISSION_GRANTED;
    }

    static synchronized void forget() { CONTACTS.clear(); }

    static synchronized void load(Context c, JSONArray out) {
        long since = System.currentTimeMillis() - Store.get(c).prefs().getInt("days", 90) * 86400000L;
        if (can(c, "READ_CALL_LOG")) try { calls(c, out, since); } catch (Exception ignored) { }
        if (can(c, "READ_SMS")) try { sms(c, out, since); } catch (Exception ignored) { }
    }

    private static void calls(Context c, JSONArray out, long since) throws Exception {
        Cursor q = c.getContentResolver().query(CallLog.Calls.CONTENT_URI, new String[]{"_id", CallLog.Calls.NUMBER,
                        CallLog.Calls.CACHED_NAME, CallLog.Calls.DATE, CallLog.Calls.TYPE, CallLog.Calls.DURATION},
                CallLog.Calls.DATE + ">?", new String[]{"" + since}, CallLog.Calls.DATE + " DESC");
        if (q == null) return;
        try {
            for (int i = 0; i < 400 && q.moveToNext(); i++) {
                String num = q.getString(1) == null ? "" : q.getString(1);
                String[] who = contact(c, num);
                String name = !who[0].isEmpty() ? who[0] : q.getString(2);
                if (name == null || name.isEmpty()) name = num.isEmpty() ? "Numéro masqué" : num;
                int type = q.getInt(4);
                out.put(new JSONObject().put("id", "c" + q.getLong(0)).put("src", "c").put("pkg", "").put("app", "Appel")
                        .put("cat", "call").put("who", name).put("group", "").put("text", "").put("t", q.getLong(3))
                        .put("out", type == CallLog.Calls.OUTGOING_TYPE).put("ctype", type).put("dur", q.getLong(5))
                        .put("num", num).put("av", who[1]).put("pic", "").put("key", "").put("icon", ""));
            }
        } finally { q.close(); }
    }

    private static void sms(Context c, JSONArray out, long since) throws Exception {
        String def = Telephony.Sms.getDefaultSmsPackage(c);
        Cursor q = c.getContentResolver().query(Uri.parse("content://sms"),
                new String[]{"_id", "address", "body", "date", "type"}, "date>? AND type IN (1,2)",
                new String[]{"" + since}, "date DESC");
        if (q == null) return;
        try {
            for (int i = 0; i < 800 && q.moveToNext(); i++) {
                String num = q.getString(1) == null ? "" : q.getString(1);
                String[] who = contact(c, num);
                out.put(new JSONObject().put("id", "s" + q.getLong(0)).put("src", "s").put("pkg", def == null ? "" : def)
                        .put("app", "SMS").put("cat", "msg").put("who", who[0].isEmpty() ? num : who[0]).put("group", "")
                        .put("text", q.getString(2) == null ? "" : q.getString(2)).put("t", q.getLong(3))
                        .put("out", q.getInt(4) == 2).put("num", num).put("av", who[1]).put("pic", "").put("key", "")
                        .put("icon", ""));
            }
        } finally { q.close(); }
    }

    /** {nom, photo} pour un numéro ; chaînes vides si inconnu. */
    private static String[] contact(Context c, String num) {
        if (num.isEmpty() || !can(c, "READ_CONTACTS")) return new String[]{"", ""};
        String[] hit = CONTACTS.get(num);
        if (hit != null) return hit;
        String[] r = {"", ""};
        try {
            ContentResolver cr = c.getContentResolver();
            Cursor q = cr.query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(num)),
                    new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.PHOTO_THUMBNAIL_URI},
                    null, null, null);
            if (q != null) try {
                if (q.moveToFirst()) {
                    r[0] = q.getString(0) == null ? "" : q.getString(0);
                    if (q.getString(1) != null) {
                        Store db = Store.get(c);
                        String name = "c_" + Capture.hash(num) + ".png";
                        InputStream in = cr.openInputStream(Uri.parse(q.getString(1)));
                        try { r[1] = db.url(db.save(name, BitmapFactory.decodeStream(in), 192)); }
                        finally { if (in != null) in.close(); }
                    }
                }
            } finally { q.close(); }
        } catch (Exception ignored) { }
        CONTACTS.put(num, r);
        return r;
    }
}
