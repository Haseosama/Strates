package com.haseosama.strates.relais;

import android.app.Activity;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

public class RelayActivity extends Activity {
    private static final int NUIT = 0xFF11131C, PAN = 0xFF1B1E2B, CRAIE = 0xFFEEF0F6, BRUME = 0xFFA3A9BD, AMBRE = 0xFFF2A65A;
    private LinearLayout col;
    private String message = "";
    private boolean busy;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        final ScrollView s = new ScrollView(this);
        s.setBackgroundColor(NUIT);
        s.setClipToPadding(false);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(20), dp(20), dp(32));
        s.addView(col);
        s.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets i) {
                s.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom());
                return i.consumeSystemWindowInsets();
            }
        });
        setContentView(s);
        show();
        SyncJob.schedule(this);
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView text(String s, float size, int color, int top) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color); t.setLineSpacing(0, 1.15f);
        t.setPadding(0, dp(top), 0, 0);
        col.addView(t);
        return t;
    }

    private Button button(String s, boolean main, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s); b.setAllCaps(false); b.setTextSize(16); b.setTextColor(main ? NUIT : CRAIE);
        b.setEnabled(!busy); b.setAlpha(busy ? .5f : 1);
        b.setStateListAnimator(null);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(16));
        if (main) g.setColor(AMBRE); else { g.setColor(PAN); g.setStroke(dp(1), 0xFF4A5068); }
        b.setBackground(g);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(52));
        p.topMargin = dp(10);
        b.setOnClickListener(l);
        col.addView(b, p);
        return b;
    }

    private void show() {
        col.removeAllViews();
        text("Strates Relais", 28, CRAIE, 0);
        text("Va chercher tes publications Instagram et Facebook et leurs commentaires, puis les dépose dans Strates.", 16, BRUME, 6);
        if (!message.isEmpty()) {
            TextView m = text(message, 16, CRAIE, 14);
            GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(14)); g.setColor(PAN);
            m.setBackground(g); m.setPadding(dp(16), dp(14), dp(16), dp(14));
            ((LinearLayout.LayoutParams) m.getLayoutParams()).topMargin = dp(16);
        }
        final List<Meta.Account> all = Vault.load(this);
        for (final Meta.Account a : all) {
            text((a.kind.equals("ig") ? "Instagram : " : "Facebook : ") + a.name, 18, CRAIE, 22);
            text(status(Vault.prefs(this).getString("etat" + a.kind + a.id, "")), 14, BRUME, 2);
            button("Retirer ce compte", false, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try { Vault.remove(RelayActivity.this, a); } catch (Exception ignored) { }
                    Vault.prefs(RelayActivity.this).edit().remove("sent" + a.kind + a.id).remove("etat" + a.kind + a.id).apply();
                    SyncJob.schedule(RelayActivity.this);
                    message = a.name + " est retiré. Ses cartes restent dans Strates.";
                    show();
                }
            });
        }
        if (!all.isEmpty()) button(busy ? "Un instant…" : "Actualiser maintenant", true, new View.OnClickListener() {
            @Override public void onClick(View v) { work(null, null); }
        });
        connect("ig", "Ajouter Instagram", "Il faut un compte professionnel (créateur ou entreprise). Crée un jeton d'accès dans ton espace développeur Meta, puis colle-le ici.",
                "https://developers.facebook.com/apps/", "Ouvrir l'espace développeur");
        connect("fb", "Ajouter une Page Facebook", "Meta n'ouvre que les Pages que tu gères, pas ton profil personnel. Colle un jeton longue durée avec pages_show_list, pages_read_engagement et pages_read_user_content.",
                "https://developers.facebook.com/tools/explorer/", "Ouvrir l'explorateur Meta");
        text("Tes jetons sont chiffrés sur ce téléphone et ne sont envoyés qu'à Meta. Ne les partage avec personne.", 14, BRUME, 26);
    }

    private void connect(final String kind, String title, String help, final String link, String linkText) {
        text(title, 20, CRAIE, 34);
        text(help, 15, BRUME, 4);
        button(linkText, false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(link))); } catch (Exception ignored) { }
            }
        });
        final EditText e = new EditText(this);
        e.setHint("Jeton d'accès"); e.setHintTextColor(BRUME); e.setTextColor(CRAIE); e.setTextSize(16); e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        e.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        e.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(dp(16)); g.setColor(PAN); g.setStroke(dp(1), 0xFF4A5068);
        e.setBackground(g); e.setPadding(dp(16), 0, dp(16), 0);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(52));
        p.topMargin = dp(10);
        col.addView(e, p);
        button(busy ? "Un instant…" : "Connecter", true, new View.OnClickListener() {
            @Override public void onClick(View v) {
                String t = e.getText().toString().trim();
                if (t.isEmpty()) { e.requestFocus(); return; }
                work(kind, t);
            }
        });
    }

    private String status(String s) {
        if (s.isEmpty()) return "Pas encore synchronisé";
        String[] p = s.split("\\|", 3);
        if (!p[0].equals("ok")) return s.substring(4);
        return "À jour, " + DateUtils.getRelativeTimeSpanString(Long.parseLong(p[1])) + ". Nouvelles cartes : " + p[2];
    }

    /** Connecte un compte si un jeton est donné, puis synchronise. */
    private void work(final String kind, final String token) {
        busy = true;
        message = kind == null ? "" : "Connexion à Meta…";
        show();
        new Thread() {
            @Override public void run() {
                String m = "";
                if (kind != null) try {
                    List<Meta.Account> l = new Meta().connect(kind, token);
                    for (Meta.Account a : l) { Vault.put(RelayActivity.this, a); m += (m.isEmpty() ? "" : ", ") + a.name; }
                    m = l.isEmpty() ? "Ce jeton ne donne accès à aucune Page. Vérifie que tu gères une Page et que tu l'as cochée en créant le jeton." : "Connecté : " + m;
                } catch (Meta.MetaException e) {
                    m = e.expired() ? "Meta refuse ce jeton : il est incomplet ou n'est plus valable." : "Meta répond : " + e.getMessage();
                } catch (java.io.IOException e) {
                    m = "Pas de connexion à Meta. Vérifie Internet puis réessaie.";
                } catch (Exception e) {
                    m = "Ce jeton n'a pas pu être utilisé.";
                }
                SyncJob.schedule(RelayActivity.this);
                SyncJob.sync(RelayActivity.this);
                final String r = m;
                runOnUiThread(new Runnable() { @Override public void run() { busy = false; message = r; if (!isDestroyed()) show(); } });
            }
        }.start();
    }
}
