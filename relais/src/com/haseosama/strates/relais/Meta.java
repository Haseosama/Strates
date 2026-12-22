package com.haseosama.strates.relais;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** API officielles de Meta. Sans dépendance à Android, pour pouvoir être testé sur un PC. */
class Meta {
    String ig = "https://graph.instagram.com";
    String fb = "https://graph.facebook.com/v26.0";

    static class Account { String kind, id, name, token, picture = ""; long renewed; }

    static class Item {
        String uid, pkg, app, who, body, url = "", picture = "", avatar = "";
        long t;
        boolean mine;
    }

    static class MetaException extends IOException {
        final int code;
        MetaException(int code, String m) { super(m); this.code = code; }
        boolean expired() { return code == 190; }
    }

    /* ---------- comptes ---------- */

    List<Account> connect(String kind, String token) throws Exception {
        List<Account> out = new ArrayList<Account>();
        if (kind.equals("ig")) {
            JSONObject me = get(ig + "/me?fields=user_id,username,profile_picture_url", token);
            out.add(account("ig", me.optString("user_id", me.optString("id")), me.getString("username"), token,
                    me.optString("profile_picture_url")));
            return out;
        }
        JSONArray pages = null;
        try {
            pages = get(fb + "/me/accounts?fields=id,name,access_token,picture%7Burl%7D&limit=50", token).optJSONArray("data");
        } catch (MetaException e) {
            if (e.expired()) throw e;   // sinon : c'est peut-être déjà un jeton de Page
        }
        if (pages != null) for (int i = 0; i < pages.length(); i++) {
            JSONObject p = pages.getJSONObject(i);
            if (p.has("access_token"))
                out.add(account("fb", p.getString("id"), p.getString("name"), p.getString("access_token"), picture(p)));
        }
        if (out.isEmpty() && pages == null) {
            JSONObject p = get(fb + "/me?fields=id,name,category,picture%7Burl%7D", token);
            if (p.has("category")) out.add(account("fb", p.getString("id"), p.getString("name"), token, picture(p)));
        }
        return out;
    }

    private static Account account(String kind, String id, String name, String token, String picture) {
        Account a = new Account();
        a.kind = kind; a.id = id; a.name = name; a.token = token; a.picture = picture; a.renewed = System.currentTimeMillis();
        return a;
    }

    private static String picture(JSONObject o) {
        JSONObject p = o.optJSONObject("picture");
        JSONObject d = p == null ? null : p.optJSONObject("data");
        return d == null ? "" : d.optString("url");
    }

    /** Un jeton Instagram vaut 60 jours et se prolonge ; un jeton de Page n'en a pas besoin. */
    boolean renew(Account a) throws Exception {
        if (!a.kind.equals("ig") || System.currentTimeMillis() - a.renewed < 7 * 86400000L) return false;
        JSONObject o = get(ig + "/refresh_access_token?grant_type=ig_refresh_token", a.token);
        a.token = o.getString("access_token");
        a.renewed = System.currentTimeMillis();
        return true;
    }

    /* ---------- publications et commentaires ---------- */

    List<Item> fetch(Account a) throws Exception { return a.kind.equals("ig") ? instagram(a) : facebook(a); }

    private List<Item> instagram(Account a) throws Exception {
        List<Item> out = new ArrayList<Item>();
        JSONArray d = data(get(ig + "/me/media?fields=id,caption,media_type,media_url,thumbnail_url,permalink,timestamp,"
                + "comments_count&limit=25", a.token));
        for (int i = 0; i < d.length(); i++) {
            JSONObject m = d.getJSONObject(i);
            Item p = item("ig" + m.getString("id"), "com.instagram.android", "Instagram", a.name, m.optString("caption"),
                    m.getString("timestamp"), m.optString("permalink"), true);
            p.picture = "VIDEO".equals(m.optString("media_type")) ? m.optString("thumbnail_url") : m.optString("media_url");
            p.avatar = a.picture;
            out.add(p);
            if (m.optInt("comments_count") == 0) continue;
            JSONArray c = data(get(ig + "/" + m.getString("id") + "/comments?fields=id,text,username,timestamp&limit=50", a.token));
            for (int k = 0; k < c.length(); k++) {
                JSONObject q = c.getJSONObject(k);
                String who = q.optString("username");
                if (who.equals(a.name)) continue;
                out.add(item("igc" + q.getString("id"), "com.instagram.android", "Instagram",
                        who.isEmpty() ? "Quelqu'un sur Instagram" : who, under(q.optString("text"), m.optString("caption")),
                        q.getString("timestamp"), m.optString("permalink"), false));
            }
        }
        return out;
    }

    private List<Item> facebook(Account a) throws Exception {
        List<Item> out = new ArrayList<Item>();
        JSONArray d = data(get(fb + "/" + a.id + "/feed?fields=id,message,story,created_time,full_picture,permalink_url,"
                + "from%7Bid,name%7D,comments.limit(50)%7Bid,message,created_time,permalink_url,from%7Bid,name%7D%7D&limit=25", a.token));
        for (int i = 0; i < d.length(); i++) {
            JSONObject m = d.getJSONObject(i);
            JSONObject from = m.optJSONObject("from");
            boolean mine = from == null || from.optString("id").equals(a.id);
            String text = m.optString("message", m.optString("story"));
            Item p = item("fb" + m.getString("id"), "com.facebook.katana", "Facebook", mine ? a.name : from.optString("name"),
                    text, m.getString("created_time"), m.optString("permalink_url"), mine);
            p.picture = m.optString("full_picture");
            if (mine) p.avatar = a.picture;
            out.add(p);
            JSONObject box = m.optJSONObject("comments");
            if (box == null) continue;
            JSONArray c = data(box);
            for (int k = 0; k < c.length(); k++) {
                JSONObject q = c.getJSONObject(k), f = q.optJSONObject("from");
                if (f != null && f.optString("id").equals(a.id)) continue;
                out.add(item("fbc" + q.getString("id"), "com.facebook.katana", "Facebook",
                        f == null ? "Quelqu'un sur Facebook" : f.optString("name"), under(q.optString("message"), text),
                        q.getString("created_time"), q.optString("permalink_url", m.optString("permalink_url")), false));
            }
        }
        return out;
    }

    private static Item item(String uid, String pkg, String app, String who, String body, String time, String url, boolean mine)
            throws ParseException {
        Item i = new Item();
        i.uid = uid; i.pkg = pkg; i.app = app; i.who = who; i.url = url; i.mine = mine;
        i.body = body.isEmpty() ? "Publication sans texte" : body;
        i.t = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).parse(time).getTime();
        return i;
    }

    private static String under(String text, String caption) {
        String c = caption.replace('\n', ' ').trim();
        if (c.length() > 60) c = c.substring(0, c.offsetByCodePoints(0, Math.min(57, c.codePointCount(0, c.length())))).trim() + "…";
        return (text.isEmpty() ? "Commentaire sans texte" : text) + "\n\n" + (c.isEmpty() ? "Sous ta publication" : "Sous « " + c + " »");
    }

    private static JSONArray data(JSONObject o) { JSONArray a = o.optJSONArray("data"); return a == null ? new JSONArray() : a; }

    private JSONObject get(String url, String token) throws IOException, JSONException {
        HttpURLConnection c = (HttpURLConnection) new URL(url + (url.contains("?") ? "&" : "?") + "access_token="
                + URLEncoder.encode(token, "UTF-8")).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        try {
            int s = c.getResponseCode();
            String body = new String(read(s < 400 ? c.getInputStream() : c.getErrorStream(), 8 << 20), "UTF-8");
            JSONObject o;
            try { o = new JSONObject(body); } catch (JSONException e) { throw new MetaException(s, "Réponse illisible de Meta (" + s + ")"); }
            JSONObject e = o.optJSONObject("error");
            if (e != null) throw new MetaException(e.optInt("code", s), e.optString("message", "Erreur " + s));
            if (s >= 400) throw new MetaException(s, "Erreur " + s);
            return o;
        } finally { c.disconnect(); }
    }

    static byte[] download(String url) throws IOException {
        if (!url.startsWith("https://")) throw new IOException("adresse refusée");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        try { return read(c.getInputStream(), 12 << 20); } finally { c.disconnect(); }
    }

    private static byte[] read(InputStream in, int max) throws IOException {
        if (in == null) return new byte[0];
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        for (int n; (n = in.read(b)) > 0; ) {
            o.write(b, 0, n);
            if (o.size() > max) throw new IOException("fichier trop lourd");
        }
        return o.toByteArray();
    }
}
