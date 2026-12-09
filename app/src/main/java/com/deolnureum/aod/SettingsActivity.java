package com.deolnureum.aod;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** 설정 화면 (코드로만 구성, 외부 라이브러리 없음) */
public class SettingsActivity extends Activity {
    private TextView permState;
    private Switch enable;

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView label(String t, int sizeSp, boolean bold) {
        TextView v = new TextView(this);
        v.setText(t); v.setTextSize(sizeSp); v.setTextColor(Color.rgb(26, 24, 20));
        if (bold) v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(0, dp(14), 0, dp(4));
        return v;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(28), dp(22), dp(28));
        root.setBackgroundColor(Color.rgb(232, 219, 183));
        ScrollView sv = new ScrollView(this); sv.addView(root); setContentView(sv);

        root.addView(label("덜누름 AOD", 28, true));
        TextView sub = label("화면이 꺼지면 80년대 컴퓨터 화면 같은 시계를 띄웁니다. 시계를 누르면 닫혀요.", 15, false);
        root.addView(sub);

        // 화면 고르기
        root.addView(label("화면", 17, true));
        RadioGroup rg = new RadioGroup(this);
        String[][] styles = {{"hello", "헬로 (그림판 hello)"}, {"folk", "폴킨토시 (충전독 화면)"}, {"mini", "미니 컴퓨터 (밤하늘)"}, {"desk", "데스크톱"}, {"paint", "그림판"}};
        String cur = Prefs.style(this);
        for (String[] s : styles) {
            RadioButton r = new RadioButton(this); r.setText(s[1]); r.setTextSize(16); r.setTag(s[0]);
            r.setMinHeight(dp(44)); r.setId(View.generateViewId());
            rg.addView(r); if (s[0].equals(cur)) r.setChecked(true);
        }
        rg.setOnCheckedChangeListener((g, id) -> {
            View v = g.findViewById(id);
            if (v != null) Prefs.get(this).edit().putString(Prefs.STYLE, (String) v.getTag()).apply();
        });
        root.addView(rg);

        // 헬로 화면에 쓸 글자
        root.addView(label("헬로 화면 글자", 17, true));
        root.addView(choice(Prefs.HELLO_WORD, Prefs.helloWord(this), new String[][]{{"hello", "hello (손글씨)"}, {"time", "시계 (손글씨 시간)"}}));

        // 배경색
        root.addView(label("배경", 17, true));
        root.addView(choice(Prefs.AOD_BG, Prefs.aodBg(this), new String[][]{{"light", "밝은 배경 (헬로는 아이보리)"}, {"black", "검은 배경 (배터리·번인 절약)"}}));

        Button preview = new Button(this); preview.setText("미리 보기");
        preview.setOnClickListener(v -> startActivity(new Intent(this, AodActivity.class).putExtra(AodActivity.EXTRA_PREVIEW, true)));
        root.addView(preview);

        // 켜기
        root.addView(label("자동 실행", 17, true));
        enable = new Switch(this); enable.setText("화면이 꺼지면 시계 띄우기"); enable.setTextSize(16); enable.setMinHeight(dp(48));
        enable.setChecked(Prefs.enabled(this));
        enable.setOnCheckedChangeListener((v, on) -> {
            Prefs.get(this).edit().putBoolean(Prefs.ENABLED, on).apply();
            if (on) { askNotification(); AodService.start(this); } else AodService.stop(this);
        });
        root.addView(enable);

        Switch onlyCharge = new Switch(this); onlyCharge.setText("충전 중일 때만 (배터리 절약)"); onlyCharge.setTextSize(16);
        onlyCharge.setMinHeight(dp(48)); onlyCharge.setChecked(Prefs.onlyCharging(this));
        onlyCharge.setOnCheckedChangeListener((v, on) -> Prefs.get(this).edit().putBoolean(Prefs.ONLY_CHARGING, on).apply());
        root.addView(onlyCharge);

        // 밝기
        final TextView bl = label("밝기: " + Prefs.brightness(this) + "%", 17, true);
        root.addView(bl);
        SeekBar sb = new SeekBar(this); sb.setMax(60); sb.setProgress(Prefs.brightness(this)); sb.setMinimumHeight(dp(44));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { int v = Math.max(1, p); bl.setText("밝기: " + v + "%"); Prefs.get(SettingsActivity.this).edit().putInt(Prefs.BRIGHTNESS, v).apply(); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        root.addView(sb);

        // 충전 안 할 때 자동 꺼짐
        final TextView tl = label(timeoutText(Prefs.timeoutMin(this)), 17, true);
        root.addView(tl);
        SeekBar tb = new SeekBar(this); tb.setMax(60); tb.setProgress(Prefs.timeoutMin(this)); tb.setMinimumHeight(dp(44));
        tb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { tl.setText(timeoutText(p)); Prefs.get(SettingsActivity.this).edit().putInt(Prefs.TIMEOUT_MIN, p).apply(); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        root.addView(tb);

        // 권한
        root.addView(label("필요한 권한", 17, true));
        permState = label("", 15, false); root.addView(permState);
        Button overlay = new Button(this); overlay.setText("'다른 앱 위에 표시' 허용하기");
        overlay.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        root.addView(overlay);
        Button batt = new Button(this); batt.setText("배터리 사용량 제한 없음으로 (앱 정보 열기)");
        batt.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
        root.addView(batt);
        if (Build.VERSION.SDK_INT >= 34) {
            Button fsi = new Button(this); fsi.setText("'전체 화면 알림' 허용하기");
            fsi.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getPackageName()))));
            root.addView(fsi);
        }

        TextView note = label("· 삼성 기본 AOD는 설정 → 잠금화면 및 AOD에서 꺼 두면 겹치지 않아요.\n· 시계는 1분마다 1픽셀씩 움직여 번인을 막아요.\n· 밝은 배경은 화면 대부분이 켜져서 배터리를 더 써요. 충전독에 거치해 쓸 때 추천해요.", 14, false);
        note.setGravity(Gravity.START); root.addView(note);
    }

    /** 라디오 버튼 묶음: 고르면 바로 저장 */
    private RadioGroup choice(String key, String cur, String[][] items) {
        RadioGroup g = new RadioGroup(this);
        for (String[] s : items) {
            RadioButton r = new RadioButton(this); r.setText(s[1]); r.setTextSize(16); r.setTag(s[0]);
            r.setMinHeight(dp(44)); r.setId(View.generateViewId());
            g.addView(r); if (s[0].equals(cur)) r.setChecked(true);
        }
        g.setOnCheckedChangeListener((gr, id) -> {
            View v = gr.findViewById(id);
            if (v != null) Prefs.get(this).edit().putString(key, (String) v.getTag()).apply();
        });
        return g;
    }

    private String timeoutText(int m) { return m == 0 ? "충전 안 할 때 자동 꺼짐: 끄지 않음" : "충전 안 할 때 자동 꺼짐: " + m + "분 뒤"; }

    private void askNotification() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
    }

    @Override protected void onResume() {
        super.onResume();
        boolean ok = Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(this);
        String t = ok ? "✓ 다른 앱 위에 표시: 허용됨" : "✗ 다른 앱 위에 표시: 허용 필요";
        if (Build.VERSION.SDK_INT >= 34) {
            android.app.NotificationManager nm = getSystemService(android.app.NotificationManager.class);
            boolean f = nm != null && nm.canUseFullScreenIntent();
            t += f ? "\n✓ 전체 화면 알림: 허용됨" : "\n✗ 전체 화면 알림: 허용 필요";
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            t += "\n✗ 알림: 허용 필요 (자동 실행을 켜면 물어봐요)";
        permState.setText(t);
        if (Prefs.enabled(this)) AodService.start(this);
    }
}
