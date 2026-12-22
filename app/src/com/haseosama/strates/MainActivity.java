package com.haseosama.strates;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Set;

public class MainActivity extends Activity {
    private static final String RELAY = "com.haseosama.strates.relais";
    private WebView web;
    private boolean ready;
    private String insets = "";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        web.setBackgroundColor(0xFF11131C);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(true);      // photos et icônes de notre propre dossier privé
        s.setAllowContentAccess(false);
        s.setDomStorageEnabled(true);    // mémorise l'aspect des cartes
        s.setTextZoom(100);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, String url) { return true; }
            @Override public void onPageFinished(WebView v, String url) {
                ready = true;
                sendInsets();
            }
        });
        web.addJavascriptInterface(new Bridge(), "Native");
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        setContentView(web);
        web.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public WindowInsets onApplyWindowInsets(View v, WindowInsets i) {
                float d = getResources().getDisplayMetrics().density;
                insets = i.getSystemWindowInsetTop() / d + "," + i.getSystemWindowInsetBottom() / d + ","
                        + i.getSystemWindowInsetLeft() / d + "," + i.getSystemWindowInsetRight() / d;
                sendInsets();
                return i.consumeSystemWindowInsets();
            }
        });
        web.loadUrl("file:///android_asset/index.html");
    }

    private void sendInsets() { if (!insets.isEmpty()) js("onInsets(" + insets + ")"); }

    private void js(final String code) {
        runOnUiThread(new Runnable() {
            @Override public void run() { if (ready && web != null) web.evaluateJavascript(code, null); }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        web.onResume();
        Capture.onChange = new Runnable() { @Override public void run() { js("onData()"); } };
        if (listening() && !Capture.connected) Capture.rebind(this);
        js("onData()");
    }

    @Override protected void onPause() {
        Capture.onChange = null;
        web.onPause();
        super.onPause();
    }

    @Override protected void onDestroy() {
        WebView w = web;
        web = null;
        w.destroy();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        web.evaluateJavascript("onBack()", new android.webkit.ValueCallback<String>() {
            @Override public void onReceiveValue(String v) { if (!"true".equals(v)) moveTaskToBack(true); }
        });
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        Phone.forget();
        js("onData()");
    }

    private boolean listening() {
        String on = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        if (on != null) for (String c : on.split(":")) {
            ComponentName n = ComponentName.unflattenFromString(c);
            if (n != null && n.getPackageName().equals(getPackageName())) return true;
        }
        return false;
    }

    /** Android 14+ exige l'accord explicite de l'appli visible pour ouvrir l'écran d'une autre appli. */
    private Bundle launchOptions() {
        try {
            Object o = ActivityOptions.class.getMethod("makeBasic").invoke(null);
            if (Build.VERSION.SDK_INT >= 34)
                o.getClass().getMethod("setPendingIntentBackgroundActivityStartMode", int.class).invoke(o, 1);
            return ((ActivityOptions) o).toBundle();
        } catch (Exception e) { return null; }
    }

    private boolean tryStart(Intent i) {
        try { startActivity(i); return true; } catch (Exception e) { return false; }
    }

    private Intent appInfo() {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()));
    }

    /** Méthodes appelées par l'interface (assets/index.html). */
    private final class Bridge {
        @JavascriptInterface public String load() {
            JSONArray a = new JSONArray();
            try { Store.get(MainActivity.this).load(a, 3000); } catch (Exception ignored) { }
            Phone.load(MainActivity.this, a);
            return a.toString();
        }

        @JavascriptInterface public String state() {
            try {
                Store db = Store.get(MainActivity.this);
                return new JSONObject().put("listen", listening())
                        .put("calls", Phone.can(MainActivity.this, "READ_CALL_LOG"))
                        .put("sms", Phone.can(MainActivity.this, "READ_SMS"))
                        .put("contacts", Phone.can(MainActivity.this, "READ_CONTACTS"))
                        .put("days", db.prefs().getInt("days", 90))
                        .put("xiaomi", Build.MANUFACTURER.toLowerCase().contains("xiaomi"))
                        .put("relay", getPackageManager().getLaunchIntentForPackage(RELAY) != null)
                        .put("apps", db.apps()).toString();
            } catch (Exception e) { return "{}"; }
        }

        @JavascriptInterface public boolean canReply(String key) { return Capture.REPLY.containsKey(key); }

        @JavascriptInterface public boolean reply(String key, String text, String pkg, String app, String who, String group, String av) {
            if (!Capture.reply(MainActivity.this, key, text)) return false;
            long t = System.currentTimeMillis();
            String file = av.isEmpty() ? "" : av.substring(av.lastIndexOf('/') + 1);
            Store.get(MainActivity.this).add("me" + t, pkg, app, "msg", who, group, text, t, true, file, "", key, 0);
            js("onData()");
            return true;
        }

        @JavascriptInterface public void open(final String key, final String pkg, final String num, final String src, final String url) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if ("c".equals(src)) { tryStart(new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", num, null))); return; }
                    if ("s".equals(src)) { tryStart(new Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", num, null))); return; }
                    PendingIntent p = Capture.OPEN.get(key);
                    if (p != null) try {
                        startIntentSender(p.getIntentSender(), null, 0, 0, 0, launchOptions());
                        return;
                    } catch (Exception ignored) { }
                    if (url.startsWith("https://")) {
                        Intent v = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                        if (tryStart(new Intent(v).setPackage(pkg)) || tryStart(v)) return;
                    }
                    Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
                    if (i != null) tryStart(i);
                }
            });
        }

        @JavascriptInterface public void ask(final String what) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    if (what.equals("listen")) {
                        ComponentName me = new ComponentName(MainActivity.this, Capture.class);
                        Intent i = new Intent("android.settings.NOTIFICATION_LISTENER_DETAIL_SETTINGS")
                                .putExtra("android.provider.extra.NOTIFICATION_LISTENER_COMPONENT_NAME", me.flattenToString());
                        if (!tryStart(i)) tryStart(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"));
                    } else if (what.equals("info")) {
                        tryStart(appInfo());
                    } else if (what.equals("relay")) {
                        Intent i = getPackageManager().getLaunchIntentForPackage(RELAY);
                        if (i != null) tryStart(i);
                    } else if (what.equals("autostart")) {
                        Intent i = new Intent().setComponent(new ComponentName("com.miui.securitycenter",
                                "com.miui.permcenter.autostart.AutoStartManagementActivity"));
                        if (!tryStart(i)) tryStart(appInfo());
                    } else if (what.equals("calls")) {
                        requestPermissions(new String[]{"android.permission.READ_CALL_LOG", "android.permission.READ_CONTACTS"}, 1);
                    } else if (what.equals("sms")) {
                        requestPermissions(new String[]{"android.permission.READ_SMS", "android.permission.READ_CONTACTS"}, 2);
                    }
                }
            });
        }

        @JavascriptInterface public void hide(String pkg, boolean on) {
            Store db = Store.get(MainActivity.this);
            Set<String> h = db.hidden();
            if (on) h.add(pkg); else h.remove(pkg);
            db.prefs().edit().putStringSet("hidden", h).apply();
        }

        @JavascriptInterface public void days(int n) {
            Store db = Store.get(MainActivity.this);
            db.prefs().edit().putInt("days", n).apply();
            db.prune();
        }

        @JavascriptInterface public void remove(String id) {
            if (id.startsWith("n")) Store.get(MainActivity.this).delete(Long.parseLong(id.substring(1)));
        }

        @JavascriptInterface public void clear() { Store.get(MainActivity.this).clear(); }

        @JavascriptInterface public void tick() {
            runOnUiThread(new Runnable() {
                @Override public void run() { if (web != null) web.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); }
            });
        }
    }
}
