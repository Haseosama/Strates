package com.haseosama.strates.relais;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Comptes et jetons, chiffrés avec une clé qui ne sort pas du Keystore Android. */
final class Vault {
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("relais", Context.MODE_PRIVATE); }

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias("jetons")) {
            KeyGenerator g = KeyGenerator.getInstance("AES", "AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder("jetons", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes("GCM").setEncryptionPaddings("NoPadding").setKeySize(256).build());
            g.generateKey();
        }
        return (SecretKey) ks.getKey("jetons", null);
    }

    static synchronized List<Meta.Account> load(Context c) {
        List<Meta.Account> out = new ArrayList<Meta.Account>();
        String s = prefs(c).getString("comptes", "");
        if (s.isEmpty()) return out;
        try {
            String[] p = s.split(":");
            Cipher k = Cipher.getInstance("AES/GCM/NoPadding");
            k.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(p[0], Base64.NO_WRAP)));
            JSONArray a = new JSONArray(new String(k.doFinal(Base64.decode(p[1], Base64.NO_WRAP)), "UTF-8"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Meta.Account x = new Meta.Account();
                x.kind = o.getString("kind"); x.id = o.getString("id"); x.name = o.getString("name");
                x.token = o.getString("token"); x.picture = o.optString("picture"); x.renewed = o.optLong("renewed");
                out.add(x);
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static void save(Context c, List<Meta.Account> l) throws Exception {
        JSONArray a = new JSONArray();
        for (Meta.Account x : l) a.put(new JSONObject().put("kind", x.kind).put("id", x.id).put("name", x.name)
                .put("token", x.token).put("picture", x.picture).put("renewed", x.renewed));
        Cipher k = Cipher.getInstance("AES/GCM/NoPadding");
        k.init(Cipher.ENCRYPT_MODE, key());
        byte[] d = k.doFinal(a.toString().getBytes("UTF-8"));
        prefs(c).edit().putString("comptes", Base64.encodeToString(k.getIV(), Base64.NO_WRAP) + ":"
                + Base64.encodeToString(d, Base64.NO_WRAP)).apply();
    }

    private static boolean same(Meta.Account a, Meta.Account b) { return a.kind.equals(b.kind) && a.id.equals(b.id); }

    static synchronized void put(Context c, Meta.Account n) throws Exception {
        List<Meta.Account> l = load(c);
        for (int i = l.size() - 1; i >= 0; i--) if (same(l.get(i), n)) l.remove(i);
        l.add(n);
        save(c, l);
    }

    /** Met à jour un jeton prolongé, sauf si le compte a été retiré entre-temps. */
    static synchronized void update(Context c, Meta.Account n) throws Exception {
        for (Meta.Account a : load(c)) if (same(a, n)) { put(c, n); return; }
    }

    static synchronized void remove(Context c, Meta.Account n) throws Exception {
        List<Meta.Account> l = load(c);
        for (int i = l.size() - 1; i >= 0; i--) if (same(l.get(i), n)) l.remove(i);
        save(c, l);
    }
}
