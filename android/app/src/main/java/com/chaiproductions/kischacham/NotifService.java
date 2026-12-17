package com.chaiproductions.kischacham;

import android.app.Notification;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.regex.Pattern;

/** קורא התראות של תשלום (Google Wallet, מקס, כאל, הודעות SMS מחברות האשראי) ושומר אותן עד שהאפליקציה נפתחת. */
public class NotifService extends NotificationListenerService {
  static final String PREFS = "kis";
  static final String KEY = "pending";
  static final Pattern AMOUNT = Pattern.compile("(₪|ש\"ח|ש״ח|שח|ILS|NIS)");
  static final Pattern CARDWORDS = Pattern.compile("(יתרה|תנועות|עו\"ש|עו״ש|חריגה|מסגרת|עסק|חיוב|רכיש|אושר|כרטיס|שולם|תשלום|זיכוי|Max|MAX|מקס|כאל|Cal|CAL|ויזה|Visa|Mastercard|מאסטרקארד|••|\\*\\*)");

  @Override public void onNotificationPosted(StatusBarNotification sbn) {
    try {
      String pkg = sbn.getPackageName();
      if (getPackageName().equals(pkg)) return;
      Notification n = sbn.getNotification(); if (n == null) return;
      Bundle e = n.extras; if (e == null) return;
      String title = str(e.getCharSequence(Notification.EXTRA_TITLE));
      String text = str(e.getCharSequence(Notification.EXTRA_BIG_TEXT));
      if (text.isEmpty()) text = str(e.getCharSequence(Notification.EXTRA_TEXT));
      String all = title + " " + text;
      boolean wallet = pkg.contains("walletnfcrel") || pkg.contains("samsung.android.spay") || pkg.contains("wallet");
      if (!AMOUNT.matcher(all).find() && !all.matches("(?s).*\\d+[.,]\\d{2}.*")) return;
      if (!wallet && !CARDWORDS.matcher(all).find()) return;
      save(this, pkg, title, text, sbn.getPostTime(), sbn.getKey());
    } catch (Throwable ignored) {}
  }

  static String str(CharSequence c) { return c == null ? "" : c.toString().trim(); }

  static synchronized void save(Context ctx, String pkg, String title, String text, long time, String key) throws Exception {
    SharedPreferences p = ctx.getSharedPreferences(PREFS, MODE_PRIVATE);
    JSONArray arr = new JSONArray(p.getString(KEY, "[]"));
    String id = Integer.toHexString((key + "|" + title + "|" + text).hashCode());
    for (int i = 0; i < arr.length(); i++) if (id.equals(arr.getJSONObject(i).optString("id"))) return;
    JSONObject o = new JSONObject();
    o.put("id", id); o.put("pkg", pkg); o.put("title", title); o.put("text", text); o.put("time", time);
    arr.put(o);
    while (arr.length() > 300) arr.remove(0);
    p.edit().putString(KEY, arr.toString()).apply();
  }
}
