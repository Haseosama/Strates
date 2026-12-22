package com.haseosama.strates.relais;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.*;

/** Vérifie Meta.java contre un faux serveur : voir tests/lancer.sh */
public class MetaTest {
    static final Map<String, String> R = new HashMap<>();
    static final List<String> seen = new ArrayList<>();
    static void ok(boolean b, String m) { if (!b) throw new AssertionError(m); System.out.println("ok  " + m); }

    public static void main(String[] x) throws Exception {
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.createContext("/", e -> {
            String q = e.getRequestURI().getQuery(), p = e.getRequestURI().getPath();
            seen.add(p);
            String body = q.contains("access_token=mauvais") ? "{\"error\":{\"message\":\"Invalid OAuth\",\"code\":190}}"
                    : q.contains("access_token=page") && p.equals("/fb/me/accounts") ? "{\"error\":{\"message\":\"no field accounts\",\"code\":100}}" : R.get(p);
            byte[] b = (body == null ? "<html>" : body).getBytes("UTF-8");
            e.sendResponseHeaders(body == null ? 500 : body.contains("\"error\"") ? 400 : 200, b.length);
            e.getResponseBody().write(b); e.close();
        });
        s.start();
        Meta m = new Meta();
        m.ig = "http://127.0.0.1:" + s.getAddress().getPort() + "/ig"; m.fb = m.ig.replace("/ig", "/fb");
        R.put("/ig/me", "{\"user_id\":\"1\",\"username\":\"moi\",\"profile_picture_url\":\"https://x/a.jpg\"}");
        R.put("/ig/me/media", "{\"data\":[{\"id\":\"10\",\"caption\":\"Usine\\nabandonnée\",\"media_type\":\"IMAGE\",\"media_url\":\"https://x/1.jpg\",\"permalink\":\"https://i/p/1\",\"timestamp\":\"2026-12-20T10:00:00+0000\",\"comments_count\":2},"
                + "{\"id\":\"11\",\"media_type\":\"VIDEO\",\"media_url\":\"https://x/v.mp4\",\"thumbnail_url\":\"https://x/t.jpg\",\"timestamp\":\"2026-12-19T10:00:00+0000\",\"comments_count\":0}]}");
        R.put("/ig/10/comments", "{\"data\":[{\"id\":\"c1\",\"text\":\"Superbe !\",\"username\":\"ana\",\"timestamp\":\"2026-12-20T11:00:00+0000\"},{\"id\":\"c2\",\"text\":\"merci\",\"username\":\"moi\",\"timestamp\":\"2026-12-20T12:00:00+0000\"}]}");
        R.put("/ig/refresh_access_token", "{\"access_token\":\"neuf\",\"expires_in\":5183944}");
        Meta.Account a = m.connect("ig", "bon&=é").get(0);
        ok(a.name.equals("moi") && a.id.equals("1"), "connexion Instagram");
        List<Meta.Item> l = m.fetch(a);
        ok(l.size() == 3, "mon propre commentaire est ignoré");
        ok(l.get(0).mine && l.get(0).t == java.time.Instant.parse("2026-12-20T10:00:00Z").toEpochMilli(), "publication à moi, bonne heure");
        ok(l.get(1).who.equals("ana") && l.get(1).body.equals("Superbe !\n\nSous « Usine abandonnée »"), "commentaire et légende");
        ok(l.get(2).picture.equals("https://x/t.jpg") && l.get(2).body.equals("Publication sans texte"), "vignette de vidéo");
        ok(!seen.contains("/ig/11/comments"), "pas d'appel inutile");
        ok(!m.renew(a), "jeton récent gardé"); a.renewed = 0; ok(m.renew(a) && a.token.equals("neuf"), "jeton prolongé");
        try { m.connect("ig", "mauvais"); ok(false, ""); } catch (Meta.MetaException e) { ok(e.expired(), "jeton refusé reconnu"); }

        R.put("/fb/me/accounts", "{\"data\":[{\"id\":\"7\",\"name\":\"Ma Page\",\"access_token\":\"p7\",\"picture\":{\"data\":{\"url\":\"https://x/p.jpg\"}}}]}");
        R.put("/fb/7/feed", "{\"data\":[{\"id\":\"7_1\",\"message\":\"Salut\",\"created_time\":\"2026-12-20T10:00:00+0000\",\"from\":{\"id\":\"7\",\"name\":\"Ma Page\"},\"comments\":{\"data\":[{\"id\":\"1_2\",\"message\":\"Top\",\"created_time\":\"2026-12-20T10:05:00+0000\"}]}},"
                + "{\"id\":\"7_2\",\"message\":\"Bonjour la page\",\"created_time\":\"2026-12-20T10:00:00+0000\",\"from\":{\"id\":\"9\",\"name\":\"Zoé\"}}]}");
        Meta.Account f = m.connect("fb", "bon").get(0);
        ok(f.token.equals("p7") && f.picture.endsWith("p.jpg"), "jeton de Page récupéré");
        l = m.fetch(f);
        ok(l.size() == 3 && l.get(1).who.equals("Quelqu'un sur Facebook") && !l.get(2).mine && l.get(2).who.equals("Zoé"), "fil de la Page");
        R.put("/fb/me", "{\"id\":\"7\",\"name\":\"Ma Page\",\"category\":\"Photo\"}");
        ok(m.connect("fb", "page").size() == 1, "jeton de Page collé directement");
        R.put("/fb/me/accounts", "{\"data\":[]}"); ok(m.connect("fb", "bon").isEmpty(), "aucune Page");
        R.remove("/ig/me/media");
        try { m.fetch(a); ok(false, ""); } catch (Meta.MetaException e) { ok(e.code == 500, "réponse illisible gérée"); }
        s.stop(0);
    }
}
