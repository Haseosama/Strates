package com.haseosama.strates;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashSet;
import java.util.Set;

/** Historique local : une ligne par message reçu ou envoyé depuis l'appli. */
final class Store extends SQLiteOpenHelper {
    private static Store instance;
    private final Context ctx;

    static synchronized Store get(Context c) {
        if (instance == null) instance = new Store(c.getApplicationContext());
        return instance;
    }

    private Store(Context c) {
        super(c, "strates.db", null, 2);
        ctx = c;
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE item(id INTEGER PRIMARY KEY AUTOINCREMENT, uid TEXT UNIQUE, pkg TEXT, app TEXT,"
                + " cat TEXT, who TEXT, grp TEXT, body TEXT, t INTEGER, sent INTEGER, av TEXT, pic TEXT, skey TEXT, url TEXT)");
        db.execSQL("CREATE INDEX item_t ON item(t)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int a, int b) {
        if (a < 2) db.execSQL("ALTER TABLE item ADD COLUMN url TEXT");
    }

    SharedPreferences prefs() { return ctx.getSharedPreferences("strates", Context.MODE_PRIVATE); }

    Set<String> hidden() { return new HashSet<String>(prefs().getStringSet("hidden", new HashSet<String>())); }

    /** window > 0 : ignore un contenu identique déjà vu dans cet intervalle (ms). */
    boolean add(String uid, String pkg, String app, String cat, String who, String grp, String body,
                long t, boolean sent, String av, String pic, String skey, long window) {
        SQLiteDatabase db = getWritableDatabase();
        if (window > 0) {
            Cursor c = db.rawQuery("SELECT 1 FROM item WHERE pkg=? AND body=? AND sent=? AND (sent=1 OR who=?)"
                            + " AND t BETWEEN ? AND ? LIMIT 1",
                    new String[]{pkg, body, sent ? "1" : "0", who, "" + (t - window), "" + (t + window)});
            try { if (c.moveToFirst()) return false; } finally { c.close(); }
        }
        ContentValues v = new ContentValues();
        v.put("uid", uid); v.put("pkg", pkg); v.put("app", app); v.put("cat", cat);
        v.put("who", who); v.put("grp", grp); v.put("body", body); v.put("t", t);
        v.put("sent", sent ? 1 : 0); v.put("av", av); v.put("pic", pic); v.put("skey", skey);
        return db.insertWithOnConflict("item", null, v, SQLiteDatabase.CONFLICT_IGNORE) >= 0;
    }

    /** Élément déposé par Strates Relais (voir Feed). */
    boolean addFeed(ContentValues in) {
        String pkg = s(in, "pkg"), uid = s(in, "uid");
        Long t = in.getAsLong("t");
        if (pkg.isEmpty() || uid.isEmpty() || t == null || hidden().contains(pkg)) return false;
        if (t < System.currentTimeMillis() - prefs().getInt("days", 90) * 86400000L) return false;
        String url = s(in, "url");
        ContentValues v = new ContentValues();
        v.put("uid", "feed:" + uid); v.put("pkg", pkg); v.put("app", s(in, "app")); v.put("cat", "social");
        v.put("who", s(in, "who")); v.put("grp", ""); v.put("body", s(in, "body")); v.put("t", t);
        v.put("sent", Boolean.TRUE.equals(in.getAsBoolean("sent")) ? 1 : 0);
        v.put("av", image(s(in, "av"))); v.put("pic", image(s(in, "pic"))); v.put("skey", "");
        v.put("url", url.startsWith("https://") ? url : "");
        return getWritableDatabase().insertWithOnConflict("item", null, v, SQLiteDatabase.CONFLICT_IGNORE) >= 0;
    }

    private static String s(ContentValues v, String k) { String x = v.getAsString(k); return x == null ? "" : x; }

    static String image(String n) { return n.matches("[pa]_[A-Za-z0-9]{1,80}\\.(jpg|png)") ? n : ""; }

    void load(JSONArray out, int max) throws Exception {
        Set<String> hidden = hidden();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,pkg,app,cat,who,grp,body,t,sent,av,pic,skey,url FROM item ORDER BY t DESC LIMIT " + max, null);
        try {
            while (c.moveToNext()) {
                if (hidden.contains(c.getString(1))) continue;
                JSONObject o = new JSONObject();
                o.put("id", "n" + c.getLong(0)).put("src", "n").put("pkg", c.getString(1)).put("app", c.getString(2))
                        .put("cat", c.getString(3)).put("who", c.getString(4)).put("group", c.getString(5))
                        .put("text", c.getString(6)).put("t", c.getLong(7)).put("out", c.getInt(8) == 1)
                        .put("av", url(c.getString(9))).put("pic", url(c.getString(10))).put("key", c.getString(11))
                        .put("url", c.isNull(12) ? "" : c.getString(12))
                        .put("icon", url("i_" + c.getString(1) + ".png"));
                out.put(o);
            }
        } finally { c.close(); }
    }

    JSONArray apps() throws Exception {
        Set<String> hidden = hidden();
        JSONArray a = new JSONArray();
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT pkg, MAX(app), COUNT(*) FROM item GROUP BY pkg ORDER BY 3 DESC", null);
        try {
            while (c.moveToNext())
                a.put(new JSONObject().put("pkg", c.getString(0)).put("app", c.getString(1)).put("n", c.getInt(2))
                        .put("hidden", hidden.contains(c.getString(0))).put("icon", url("i_" + c.getString(0) + ".png")));
        } finally { c.close(); }
        return a;
    }

    void delete(long id) {
        getWritableDatabase().delete("item", "id=?", new String[]{"" + id});
        sweep();
    }

    void clear() {
        getWritableDatabase().delete("item", null, null);
        File[] fs = dir().listFiles();
        if (fs != null) for (File f : fs) f.delete();
    }

    void prune() {
        long keep = prefs().getInt("days", 90) * 86400000L;
        getWritableDatabase().delete("item", "t<?", new String[]{"" + (System.currentTimeMillis() - keep)});
        sweep();
    }

    /** Efface les photos dont plus aucun message ne se sert. */
    private void sweep() {
        Set<String> used = new HashSet<String>();
        Cursor c = getReadableDatabase().rawQuery("SELECT DISTINCT pic FROM item WHERE pic<>''", null);
        try { while (c.moveToNext()) used.add(c.getString(0)); } finally { c.close(); }
        File[] fs = dir().listFiles();
        long recent = System.currentTimeMillis() - 60000;
        if (fs != null) for (File f : fs)
            if (f.getName().startsWith("p_") && f.lastModified() < recent && !used.contains(f.getName())) f.delete();
    }

    File dir() {
        File d = new File(ctx.getFilesDir(), "img");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    String url(String name) {
        if (name == null || name.isEmpty()) return "";
        File f = new File(dir(), name);
        return f.exists() ? "file://" + f.getAbsolutePath() : "";
    }

    String save(String name, Drawable d, int max) {
        if (d == null) return "";
        int w = Math.max(1, d.getIntrinsicWidth()), h = Math.max(1, d.getIntrinsicHeight());
        float k = Math.min(1f, max / (float) Math.max(w, h));
        w = Math.max(1, Math.round(w * k)); h = Math.max(1, Math.round(h * k));
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, w, h);
        d.draw(new Canvas(b));
        return save(name, b, max);
    }

    String save(String name, Bitmap b, int max) {
        if (b == null) return "";
        try {
            float k = Math.min(1f, max / (float) Math.max(b.getWidth(), b.getHeight()));
            if (b.getConfig() == null || "HARDWARE".equals(b.getConfig().name())) b = b.copy(Bitmap.Config.ARGB_8888, false);
            if (k < 1f) b = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)),
                    Math.max(1, Math.round(b.getHeight() * k)), true);
            FileOutputStream o = new FileOutputStream(new File(dir(), name));
            try {
                b.compress(name.endsWith(".jpg") ? Bitmap.CompressFormat.JPEG : Bitmap.CompressFormat.PNG, 85, o);
            } finally { o.close(); }
            return name;
        } catch (Exception e) { return ""; }
    }
}
