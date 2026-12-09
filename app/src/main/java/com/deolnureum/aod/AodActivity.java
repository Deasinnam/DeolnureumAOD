package com.deolnureum.aod;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;

/** 화면이 꺼지면 잠금화면 위에 뜨는 레트로 시계 (누르면 닫힘) */
public class AodActivity extends Activity {
    static final String EXTRA_PREVIEW = "preview";
    private WebView web;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeout = this::finish;
    private boolean preview;

    private final BroadcastReceiver power = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { scheduleTimeout(); }
    };

    @SuppressLint("SetJavaScriptEnabled")
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        preview = getIntent().getBooleanExtra(EXTRA_PREVIEW, false);
        android.app.NotificationManager nm = getSystemService(android.app.NotificationManager.class);
        if (nm != null) nm.cancel(AodService.SHOW_ID);
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = Math.max(0.01f, Prefs.brightness(this) / 100f);   // 어둡게
        if (Build.VERSION.SDK_INT >= 30) lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;   // 카메라 구멍 쪽까지 꽉 채움
        else if (Build.VERSION.SDK_INT >= 28) lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        getWindow().setAttributes(lp);

        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        web.addJavascriptInterface(new Bridge(), "DeolnureumAOD");
        setContentView(web);
        hideBars();
        web.loadUrl("file:///android_asset/clock.html?aod=1&style=" + Prefs.style(this) + "&bg=" + Prefs.aodBg(this) + "&word=" + Prefs.helloWord(this));
        scheduleTimeout();
    }

    private void scheduleTimeout() {
        handler.removeCallbacks(timeout);
        int min = Prefs.timeoutMin(this);
        if (!preview && min > 0 && !Battery.charging(this)) handler.postDelayed(timeout, min * 60_000L);
    }

    private void hideBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_POWER_CONNECTED);
        f.addAction(Intent.ACTION_POWER_DISCONNECTED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(power, f, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(power, f);
        hideBars();
    }

    @Override protected void onPause() {
        super.onPause();
        try { unregisterReceiver(power); } catch (IllegalArgumentException ignored) {}
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(timeout);
        if (web != null) { web.destroy(); web = null; }
        super.onDestroy();
    }

    /** 페이지에서 부르는 함수 */
    final class Bridge {
        @JavascriptInterface public String battery() {
            return Battery.level(AodActivity.this) + "," + (Battery.charging(AodActivity.this) ? "1" : "0");
        }
        @JavascriptInterface public void close() { runOnUiThread(AodActivity.this::finish); }
        @JavascriptInterface public void save(String style, String dark) {
            Prefs.get(AodActivity.this).edit().putString(Prefs.STYLE, style).apply();
        }
    }
}
