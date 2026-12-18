package com.appstudio.webapp;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ContentValues;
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

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/**
 * 앱 안에 포함된 웹앱(assets/www/index.html)을 전체 화면 WebView 로 실행한다.
 * - 인터넷 연결 없이 동작한다(모든 자원이 앱 안에 들어 있음).
 * - localStorage 를 켜 두어 기록이 기기에 저장된다.
 * - 웹뷰에는 다운로드 기능이 없으므로, 페이지가 만든 이미지(data URL)를
 *   갤러리에 저장해 주는 PiggyBridge 를 열어 둔다.
 * - 뒤로 가기: 웹 히스토리가 있으면 뒤로, 없으면 두 번 눌러 종료.
 */
public class MainActivity extends Activity {

    private static final String START_URL = "file:///android_asset/www/index.html";
    private static final long EXIT_INTERVAL_MS = 2000L;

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
        webView.addJavascriptInterface(new ShareBridge(), "PiggyBridge");

        setContentView(webView);

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState);
        } else {
            webView.loadUrl(START_URL);
        }
    }

    /**
     * 웹앱(assets/www)이 만든 PNG 를 갤러리에 저장한다.
     * 웹뷰는 <a download> 로 파일을 내려받지 못해, 인증샷 저장을 이 다리로 처리한다.
     * 반환값: "ok:<uri 또는 경로>" 또는 "fail:<이유>"
     */
    private class ShareBridge {

        @JavascriptInterface
        public String saveImage(String dataUrl, String fileName) {
            try {
                if (dataUrl == null) return "fail:no-data";
                int comma = dataUrl.indexOf(',');
                if (comma < 0) return "fail:no-data";

                byte[] bytes = Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT);
                String name = (fileName == null || fileName.trim().isEmpty())
                        ? "chicken-piggy.png" : fileName.trim();
                if (!name.toLowerCase().endsWith(".png")) name = name + ".png";

                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
                    values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                    values.put(MediaStore.Images.Media.RELATIVE_PATH,
                            Environment.DIRECTORY_PICTURES + "/치킨 저금통");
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
                File dir = new File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "치킨 저금통");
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
