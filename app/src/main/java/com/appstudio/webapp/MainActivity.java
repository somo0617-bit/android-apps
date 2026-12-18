package com.appstudio.webapp;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.Calendar;

/**
 * 앱 안에 포함된 웹앱(assets/www/index.html)을 전체 화면 WebView 로 실행한다.
 * - 인터넷 연결 없이 동작한다(모든 자원이 앱 안에 들어 있음).
 * - localStorage 를 켜 두어 기록이 기기에 저장된다.
 * - 웹뷰에는 다운로드 기능이 없으므로, 페이지가 만든 이미지(data URL)를
 *   갤러리에 저장해 주는 다리(saveImage / saveImageTo)를 열어 둔다.
 * - 약 복용 알림(가족 건강관리)을 위해 하루 반복 로컬 알림을 예약하는
 *   scheduleReminders / cancelReminders 도 같은 다리에 둔다.
 * - 뒤로 가기: 웹 히스토리가 있으면 뒤로, 없으면 두 번 눌러 종료.
 */
public class MainActivity extends Activity {

    private static final String START_URL = "file:///android_asset/www/index.html";
    private static final long EXIT_INTERVAL_MS = 2000L;
    private static final int REMINDER_BASE_CODE = 4100;
    private static final int REMINDER_PERMISSION_CODE = 4101;

    private WebView webView;
    private long lastBackAt = 0L;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        webView.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        webView.setBackgroundColor(Color.WHITE);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        s.setMediaPlaybackRequiresUserGesture(false);

        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient());
        ShareBridge bridge = new ShareBridge();
        webView.addJavascriptInterface(bridge, "PiggyBridge");
        webView.addJavascriptInterface(bridge, "AppBridge");

        setContentView(webView);

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(START_URL);
        }
    }

    /**
     * 웹앱(assets/www)이 만든 PNG 를 갤러리에 저장하고, 약 복용 알림을 예약한다.
     * 반환값: "ok:<uri 또는 경로>" 또는 "fail:<이유>"
     */
    private class ShareBridge {

        /** 치킨 저금통 인증샷 저장(기존 호출 그대로 동작). */
        @JavascriptInterface
        public String saveImage(String dataUrl, String fileName) {
            return saveImageTo(dataUrl, fileName, "치킨 저금통");
        }

        /** 폴더 이름을 지정해 PNG 를 갤러리에 저장한다(가족 건강관리 등). */
        @JavascriptInterface
        public String saveImageTo(String dataUrl, String fileName, String folderName) {
            try {
                if (dataUrl == null) return "fail:no-data";
                int comma = dataUrl.indexOf(',');
                if (comma < 0) return "fail:no-data";

                byte[] bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT);
                String name = (fileName == null || fileName.trim().isEmpty())
                        ? "share-card.png" : fileName.trim();
                if (!name.toLowerCase().endsWith(".png")) name = name + ".png";
                String folder = (folderName == null || folderName.trim().isEmpty())
                        ? "치킨 저금통" : folderName.trim();

                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
                    values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                    values.put(MediaStore.Images.Media.RELATIVE_PATH,
                            Environment.DIRECTORY_PICTURES + "/" + folder);
                    values.put(MediaStore.Images.Media.IS_PENDING, 1);

                    Uri uri = getContentResolver()
                            .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                    if (uri == null) return "fail:insert";

                    OutputStream out = getContentResolver().openOutputStream(uri);
                    if (out == null) return "fail:stream";
                    out.write(bytes);
                    out.close();

                    values.clear();
                    values.put(MediaStore.Images.Media.IS_PENDING, 0);
                    getContentResolver().update(uri, values, null, null);
                    return "ok:" + uri;
                }

                // Android 9 이하: 권한 없이 쓸 수 있는 앱 전용 폴더에 저장한다.
                File dir = new File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), folder);
                if (!dir.exists() && !dir.mkdirs()) return "fail:mkdir";
                File file = new File(dir, name);
                FileOutputStream fos = new FileOutputStream(file);
                fos.write(bytes);
                fos.close();
                return "ok:" + file.getAbsolutePath();
            } catch (Exception e) {
                return "fail:" + e.getClass().getSimpleName();
            }
        }

        /**
         * 하루마다 반복되는 약 복용 알림을 예약한다.
         * json 예: [{"slot":"morning","hour":8,"minute":0,"title":"…","body":"…"}, …]
         */
        @JavascriptInterface
        public String scheduleReminders(String json) {
            try {
                if (json == null) return "fail:no-data";
                JSONArray arr = new JSONArray(json);
                AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
                if (am == null) return "fail:no-alarm";

                ensureNotificationPermission();

                int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
                if (Build.VERSION.SDK_INT >= 23) piFlags |= PendingIntent.FLAG_IMMUTABLE;

                int scheduled = 0;
                for (int i = 0; i < arr.length() && i < 6; i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;

                    int hour = o.optInt("hour", -1);
                    int minute = o.optInt("minute", 0);
                    if (hour < 0 || hour > 23) continue;
                    if (minute < 0) minute = 0;
                    if (minute > 59) minute = 59;

                    String title = o.optString("title", "약 먹을 시간이에요");
                    String body = o.optString("body", "약 드실 시간이에요. 눌러서 복용 체크 하세요.");

                    Intent intent = new Intent(MainActivity.this, ReminderReceiver.class);
                    intent.putExtra("title", title);
                    intent.putExtra("body", body);
                    PendingIntent pi = PendingIntent.getBroadcast(
                            MainActivity.this, REMINDER_BASE_CODE + i, intent, piFlags);

                    am.cancel(pi);

                    Calendar c = Calendar.getInstance();
                    c.set(Calendar.HOUR_OF_DAY, hour);
                    c.set(Calendar.MINUTE, minute);
                    c.set(Calendar.SECOND, 0);
                    c.set(Calendar.MILLISECOND, 0);
                    if (c.getTimeInMillis() <= System.currentTimeMillis()) {
                        c.add(Calendar.DAY_OF_YEAR, 1);
                    }
                    am.setRepeating(AlarmManager.RTC_WAKEUP,
                            c.getTimeInMillis(), AlarmManager.INTERVAL_DAY, pi);
                    scheduled++;
                }
                return "ok:" + scheduled;
            } catch (Exception e) {
                return "fail:" + e.getClass().getSimpleName();
            }
        }

        /** 예약된 약 알림을 모두 끈다. */
        @JavascriptInterface
        public String cancelReminders() {
            try {
                AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
                if (am == null) return "fail:no-alarm";

                int piFlags = PendingIntent.FLAG_UPDATE_CURRENT;
                if (Build.VERSION.SDK_INT >= 23) piFlags |= PendingIntent.FLAG_IMMUTABLE;

                for (int i = 0; i < 6; i++) {
                    Intent intent = new Intent(MainActivity.this, ReminderReceiver.class);
                    PendingIntent pi = PendingIntent.getBroadcast(
                            MainActivity.this, REMINDER_BASE_CODE + i, intent, piFlags);
                    am.cancel(pi);
                }
                return "ok";
            } catch (Exception e) {
                return "fail:" + e.getClass().getSimpleName();
            }
        }
    }

    /** Android 13 이상에서는 알림 권한을 사용자에게 한 번 물어야 한다. */
    private void ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return;
        try {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED) {
                return;
            }
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    try {
                        requestPermissions(
                                new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                                REMINDER_PERMISSION_CODE);
                    } catch (Exception e) {
                        // 권한 창을 못 띄워도 예약은 그대로 진행한다.
                    }
                }
            });
        } catch (Exception e) {
            // 권한 확인 실패는 무시한다.
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (webView != null) {
            webView.saveState(outState);
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastBackAt < EXIT_INTERVAL_MS) {
            super.onBackPressed();
            return;
        }
        lastBackAt = now;
        Toast.makeText(this, R.string.exit_hint, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.setWebChromeClient(null);
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
