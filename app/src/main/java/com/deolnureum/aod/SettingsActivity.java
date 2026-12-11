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
import android.widget.CheckBox;
import android.app.TimePickerDialog;
import android.app.NotificationManager;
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
    private TextView keyState, lastKey;
    private final Button[] learnBtn = new Button[3];
    private Button alarmTime;
    private Switch alarmSw;
    private static final String[] SLOT = {"왼쪽", "가운데", "오른쪽"};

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

        buttonSection(root);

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

    /** 블루투스 키보드(키 3개) 버튼 기능 */
    private void buttonSection(LinearLayout root) {
        root.addView(label("버튼 (블루투스 키보드)", 20, true));
        root.addView(label("키 3개짜리 키보드로 모드별 기능을 실행해요. 한 번 / 두 번 누르기, 왼쪽+오른쪽 동시 누르기 = 다음 모드.", 14, false));
        keyState = label("", 15, false); root.addView(keyState);
        Button acc = new Button(this); acc.setText("접근성에서 '덜누름 버튼' 켜기");
        acc.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        root.addView(acc);

        Switch on = new Switch(this); on.setText("버튼 기능 사용"); on.setTextSize(16); on.setMinHeight(dp(48));
        on.setChecked(Prefs.buttonsOn(this));
        on.setOnCheckedChangeListener((v, b) -> Prefs.get(this).edit().putBoolean(Prefs.BUTTONS_ON, b).apply());
        root.addView(on);

        root.addView(label("키 등록 (버튼을 누른 뒤 키보드의 해당 키를 누르세요)", 15, true));
        for (int i = 0; i < 3; i++) {
            final int slot = i;
            learnBtn[i] = new Button(this);
            learnBtn[i].setOnClickListener(v -> {
                if (!KeyService.running()) { keyState.setText("✗ 먼저 접근성에서 '덜누름 버튼'을 켜 주세요"); return; }
                KeyService.learnSlot = slot;
                learnBtn[slot].setText(SLOT[slot] + " 키: 지금 키보드의 키를 누르세요…");
            });
            root.addView(learnBtn[i]);
        }
        Button reset = new Button(this); reset.setText("기본값으로 (Ctrl+C / Ctrl+V / Ctrl+X, 모든 키보드)");
        reset.setOnClickListener(v -> {
            android.content.SharedPreferences.Editor e = Prefs.get(this).edit();
            for (int i = 0; i < 3; i++) e.remove(Prefs.KEY_PREFIX + i);
            e.remove(Prefs.KEY_DEV).apply();
            updateKeys();
        });
        root.addView(reset);
        lastKey = label("마지막으로 받은 키: -", 14, false); root.addView(lastKey);

        root.addView(label("쓸 모드", 15, true));
        String[][] modes = {{"alarm", "① 알람: AOD 켜기·끄기 / 스타일 / 밝기 / 알람 / 낮잠"}, {"ent", "② 엔터테인: 볼륨 / 넷플릭스 / 재생 / 10초 이동"},
                {"focus", "③ 집중: 소리·진동·무음 / 방해 금지 / 25분 타이머"}, {"read", "④ 읽기: 페이지 넘김 / 화면 켜 두기 / 자동 스크롤"}};
        for (String[] m : modes) {
            CheckBox cb = new CheckBox(this); cb.setText(m[1]); cb.setTextSize(15); cb.setMinHeight(dp(44));
            cb.setChecked(Prefs.modeOn(this, m[0]));
            cb.setOnCheckedChangeListener((v, b) -> Prefs.setModeOn(this, m[0], b));
            root.addView(cb);
        }

        root.addView(label("읽기 모드 넘기는 방식", 15, true));
        root.addView(choice(Prefs.READ_STYLE, Prefs.readStyle(this), new String[][]{{"swipe", "위아래로 넘기기 (웹툰·웹페이지·쇼츠)"}, {"tap", "좌우 탭 (전자책)"}}));

        root.addView(label("매일 알람", 15, true));
        alarmSw = new Switch(this); alarmSw.setText("매일 알람 켜기"); alarmSw.setTextSize(16); alarmSw.setMinHeight(dp(48));
        alarmSw.setChecked(Prefs.alarmOn(this));
        alarmSw.setOnCheckedChangeListener((v, b) -> { Prefs.get(this).edit().putBoolean(Prefs.ALARM_ON, b).apply(); Alarm.schedule(this); });
        root.addView(alarmSw);
        alarmTime = new Button(this);
        alarmTime.setOnClickListener(v -> new TimePickerDialog(this, (tp, h, m) -> {
            Prefs.get(this).edit().putInt(Prefs.ALARM_H, h).putInt(Prefs.ALARM_M, m).putBoolean(Prefs.ALARM_ON, true).apply();
            alarmSw.setChecked(true); Alarm.schedule(this); updateKeys();
        }, Prefs.alarmH(this), Prefs.alarmM(this), true).show());
        root.addView(alarmTime);

        Button dnd = new Button(this); dnd.setText("'방해 금지 권한' 허용하기 (집중 모드 무음·방해 금지용)");
        dnd.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)));
        root.addView(dnd);
        if (Build.VERSION.SDK_INT >= 31 && Build.VERSION.SDK_INT < 33) {
            Button ex = new Button(this); ex.setText("'정확한 알람' 허용하기");
            ex.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName()))));
            root.addView(ex);
        }
        root.addView(label("· 알람이 울리면 어느 모드든 버튼 아무거나 = 5분 뒤 다시, 가운데 두 번 = 끄기.\n· 넷플릭스·볼륨·페이지 넘김은 앱이 꺼져 있어도 동작해요.\n· 등록한 키는 다른 앱에서 가로채져요. 끄려면 '버튼 기능 사용'을 끄세요.", 13, false));
        updateKeys();
    }

    private void updateKeys() {
        if (keyState == null) return;
        boolean run = KeyService.running();
        String dev = Prefs.keyDevice(this);
        keyState.setText((run ? "✓ 덜누름 버튼: 켜짐" : "✗ 덜누름 버튼: 꺼짐 (접근성에서 켜 주세요)")
                + "\n지금 모드: " + Prefs.modeName(Prefs.mode(this))
                + "\n키보드: " + (dev.isEmpty() ? "모든 키보드" : dev));
        for (int i = 0; i < 3; i++) if (KeyService.learnSlot != i) learnBtn[i].setText(SLOT[i] + " 키: " + Prefs.key(this, i) + "  (다시 등록)");
        alarmTime.setText("알람 시각: " + Alarm.dailyText(this) + "  (바꾸기)");
        if (alarmSw != null) alarmSw.setChecked(Prefs.alarmOn(this));
    }

    @Override protected void onPause() {
        super.onPause();
        KeyService.listener = null;
        KeyService.learnSlot = -1;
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
        updateKeys();
        KeyService.listener = (id, dev, bound) -> {
            lastKey.setText("마지막으로 받은 키: " + id + (dev.isEmpty() ? "" : "  (" + dev + ")") + (bound ? "  ✓ 등록된 키" : ""));
            updateKeys();
        };
        if (Prefs.enabled(this)) AodService.start(this);
    }
}
