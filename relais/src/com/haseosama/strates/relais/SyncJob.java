package com.haseosama.strates.relais;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.IOException;
import java.io.OutputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Va chercher les nouveautés toutes les 30 minutes et les dépose dans Strates. */
public class SyncJob extends JobService {
    private static final Uri FEED = Uri.parse("content://com.haseosama.strates.feed");

    static void schedule(Context c) {
        JobScheduler s = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (Vault.load(c).isEmpty()) { s.cancel(1); return; }
        for (JobInfo j : s.getAllPendingJobs()) if (j.getId() == 1) return;
        s.schedule(new JobInfo.Builder(1, new ComponentName(c, SyncJob.class)).setPeriodic(30 * 60000L)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
    }

    @Override public boolean onStartJob(final JobParameters p) {
        new Thread() {
            @Override public void run() {
                sync(SyncJob.this);
                jobFinished(p, false);
            }
        }.start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { return false; }

    static synchronized void sync(Context c) {
        Meta meta = new Meta();
        SharedPreferences prefs = Vault.prefs(c);
        for (Meta.Account a : Vault.load(c)) {
            String k = a.kind + a.id, status;
            Set<String> sent = new HashSet<String>(prefs.getStringSet("sent" + k, new HashSet<String>()));
            int added = 0;
            try {
                try { if (meta.renew(a)) Vault.update(c, a); } catch (IOException ignored) { }   // retenté au prochain passage
                for (Meta.Item i : meta.fetch(a)) {
                    if (sent.contains(i.uid)) continue;
                    if (deliver(c, i)) added++;
                    sent.add(i.uid);
                }
                status = "ok|" + System.currentTimeMillis() + "|" + added;
            } catch (SecurityException e) {
                status = "err|Strates refuse le dépôt. Réinstalle les deux applis depuis le même dépôt.";
            } catch (IllegalArgumentException e) {
                status = "err|Installe d'abord Strates 1.3 ou plus récent.";
            } catch (Meta.MetaException e) {
                status = "err|" + (e.expired() ? "Le jeton n'est plus valable. Crée-en un nouveau et colle-le ci-dessous." : "Meta répond : " + e.getMessage());
            } catch (IOException e) {
                status = "err|Pas de connexion. Nouvel essai automatique.";
            } catch (Exception e) {
                status = "err|Réponse inattendue de Meta.";
            }
            prefs.edit().putStringSet("sent" + k, sent).putString("etat" + k, status).apply();
        }
    }

    private static boolean deliver(Context c, Meta.Item i) {
        if (c.getPackageManager().resolveContentProvider(FEED.getAuthority(), 0) == null) throw new IllegalArgumentException();
        ContentValues v = new ContentValues();
        v.put("uid", i.uid); v.put("pkg", i.pkg); v.put("app", i.app); v.put("who", i.who); v.put("body", i.body);
        v.put("t", i.t); v.put("url", i.url); v.put("sent", i.mine);
        v.put("pic", image(c, i.picture, "p_" + clean(i.uid) + ".jpg", 1080));
        v.put("av", image(c, i.avatar, "a_" + clean(i.pkg + i.who) + ".png", 192));
        return c.getContentResolver().insert(FEED, v) != null;
    }

    private static String clean(String s) { String r = s.replaceAll("[^A-Za-z0-9]", ""); return r.length() > 80 ? r.substring(r.length() - 80) : r; }

    private static String image(Context c, String url, String name, int max) {
        if (url.isEmpty()) return "";
        try {
            byte[] d = Meta.download(url);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(d, 0, d.length, o);
            int n = 1;
            while (Math.max(o.outWidth, o.outHeight) / (n * 2) >= max) n *= 2;
            o.inJustDecodeBounds = false;
            o.inSampleSize = n;
            Bitmap b = BitmapFactory.decodeByteArray(d, 0, d.length, o);
            if (b == null) return "";
            OutputStream out = c.getContentResolver().openOutputStream(Uri.withAppendedPath(FEED, name), "w");
            try { b.compress(name.endsWith(".png") ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 85, out); }
            finally { out.close(); }
            return name;
        } catch (IOException e) { return ""; }
    }
}
