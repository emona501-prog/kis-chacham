package com.chaiproductions.kischacham;

import android.app.Activity;
import android.content.ComponentName;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.widget.Toast;
import org.json.JSONArray;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.net.URLEncoder;

public class MainActivity extends Activity {
  static final String SITE = "https://emona501-prog.github.io/kis-chacham/";
  WebView web;
  ValueCallback<Uri[]> fileCb;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    web = new WebView(this);
    setContentView(web);
    WebSettings s = web.getSettings();
    s.setJavaScriptEnabled(true);
    s.setDomStorageEnabled(true);
    s.setDatabaseEnabled(true);
    s.setAllowFileAccess(false);
    s.setMediaPlaybackRequiresUserGesture(false);
    s.setUserAgentString(s.getUserAgentString() + " KisChachamApp/1");
    web.addJavascriptInterface(new Bridge(), "KisNative");
    web.setWebViewClient(new WebViewClient() {
      @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
        Uri u = r.getUrl();
        if (u.toString().startsWith(SITE) || "script.google.com".equals(u.getHost()) || "script.googleusercontent.com".equals(u.getHost())) return false;
        try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) {}
        return true;
      }
    });
    web.setWebChromeClient(new WebChromeClient() {
      @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
        if (fileCb != null) fileCb.onReceiveValue(null);
        fileCb = cb;
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
        try { startActivityForResult(Intent.createChooser(i, "בחירת קבצים"), 41); } catch (Exception e) { fileCb = null; return false; }
        return true;
      }
    });
    web.loadUrl(urlFor(getIntent()));
  }

  String urlFor(Intent it) {
    if (it != null && Intent.ACTION_SEND.equals(it.getAction())) {
      String t = it.getStringExtra(Intent.EXTRA_TEXT);
      if (t != null) try { return SITE + "?text=" + URLEncoder.encode(t, "UTF-8"); } catch (Exception ignored) {}
    }
    return SITE;
  }

  @Override protected void onNewIntent(Intent it) {
    super.onNewIntent(it);
    if (it != null && Intent.ACTION_SEND.equals(it.getAction())) web.loadUrl(urlFor(it));
  }

  @Override protected void onResume() {
    super.onResume();
    if (web != null) web.evaluateJavascript("window.kisNativeTick && window.kisNativeTick()", null);
  }

  @Override protected void onActivityResult(int req, int res, Intent data) {
    if (req == 41 && fileCb != null) {
      Uri[] out = null;
      if (res == RESULT_OK && data != null) {
        if (data.getClipData() != null) {
          int n = data.getClipData().getItemCount(); out = new Uri[n];
          for (int i = 0; i < n; i++) out[i] = data.getClipData().getItemAt(i).getUri();
        } else if (data.getData() != null) out = new Uri[]{data.getData()};
      }
      fileCb.onReceiveValue(out); fileCb = null; return;
    }
    super.onActivityResult(req, res, data);
  }

  @Override public void onBackPressed() {
    web.evaluateJavascript("(function(){try{if(document.getElementById('ov')){closeModal();return 1}if(typeof navStack!=='undefined'&&(navStack.length||curView!=='home')){history.back();return 1}}catch(e){}return 0})()", v -> {
      if (!"1".equals(v)) MainActivity.super.onBackPressed();
    });
  }

  class Bridge {
    @JavascriptInterface public String pending() { return getSharedPreferences(NotifService.PREFS, MODE_PRIVATE).getString(NotifService.KEY, "[]"); }
    @JavascriptInterface public void done(String idsJson) {
      try {
        JSONArray ids = new JSONArray(idsJson);
        SharedPreferences p = getSharedPreferences(NotifService.PREFS, MODE_PRIVATE);
        JSONArray arr = new JSONArray(p.getString(NotifService.KEY, "[]")), keep = new JSONArray();
        outer: for (int i = 0; i < arr.length(); i++) {
          String id = arr.getJSONObject(i).optString("id");
          for (int j = 0; j < ids.length(); j++) if (id.equals(ids.getString(j))) continue outer;
          keep.put(arr.getJSONObject(i));
        }
        p.edit().putString(NotifService.KEY, keep.toString()).apply();
      } catch (Exception ignored) {}
    }
    @JavascriptInterface public boolean hasAccess() {
      String flat = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
      return flat != null && flat.contains(new ComponentName(MainActivity.this, NotifService.class).flattenToString());
    }
    @JavascriptInterface public void openAccess() {
      runOnUiThread(() -> { try { startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); } catch (Exception e) { Toast.makeText(MainActivity.this, "פתחו הגדרות ← התראות ← גישה להתראות", Toast.LENGTH_LONG).show(); } });
    }
    @JavascriptInterface public boolean saveFile(String name, String text) {
      try {
        OutputStream os;
        if (Build.VERSION.SDK_INT >= 29) {
          ContentValues cv = new ContentValues();
          cv.put(MediaStore.Downloads.DISPLAY_NAME, name);
          cv.put(MediaStore.Downloads.MIME_TYPE, name.endsWith(".csv") ? "text/csv" : "application/json");
          Uri u = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
          os = getContentResolver().openOutputStream(u);
        } else {
          File f = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), name);
          os = new FileOutputStream(f);
        }
        os.write(text.getBytes("UTF-8")); os.close();
        return true;
      } catch (Exception e) { return false; }
    }
    @JavascriptInterface public void shareText(String name, String text) {
      runOnUiThread(() -> {
        try {
          File f = new File(getCacheDir(), name);
          FileOutputStream o = new FileOutputStream(f); o.write(text.getBytes("UTF-8")); o.close();
          Intent i = new Intent(Intent.ACTION_SEND); i.setType("text/plain"); i.putExtra(Intent.EXTRA_TEXT, text); i.putExtra(Intent.EXTRA_SUBJECT, name);
          startActivity(Intent.createChooser(i, "שיתוף"));
        } catch (Exception ignored) {}
      });
    }
  }
}
