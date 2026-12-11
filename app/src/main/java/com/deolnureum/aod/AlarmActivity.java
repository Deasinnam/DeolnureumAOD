package com.deolnureum.aod;

import android.app.Activity;
import android.app.NotificationManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** 울리는 알람 화면: 버튼(키보드)이나 화면으로 다시 울림 / 끄기 */
public class AlarmActivity extends Activity {
    static volatile AlarmActivity instance;
    static final long SNOOZE_MS = 5 * 60_000L;
    private MediaPlayer player;
    private Vibrator vib;
    private final Handler handler = new Handler(Looper.getMainLooper());

    static boolean ringing() { return instance != null; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        instance = this;
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true); }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.rgb(242, 236, 216));
        int p = Math.round(24 * getResources().getDisplayMetrics().density);
        root.setPadding(p, p, p, p);

        TextView time = new TextView(this);
        time.setText(Alarm.hm(System.currentTimeMillis()));
        time.setTextSize(72); time.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        time.setTextColor(Color.rgb(30, 28, 24)); time.setGravity(Gravity.CENTER);
        root.addView(time);

        TextView hint = new TextView(this);
        hint.setText("버튼 아무거나: 5분 뒤 다시 울림\n가운데 두 번: 알람 끄기");
        hint.setTextSize(16); hint.setTextColor(Color.rgb(74, 69, 59)); hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, p, 0, p);
        root.addView(hint);

        Button snooze = new Button(this); snooze.setText("5분 뒤 다시 울림"); snooze.setTextSize(20);
        snooze.setOnClickListener(v -> snooze());
        root.addView(snooze, new LinearLayout.LayoutParams(-1, Math.round(64 * getResources().getDisplayMetrics().density)));
        Button off = new Button(this); off.setText("알람 끄기"); off.setTextSize(20);
        off.setOnClickListener(v -> dismiss());
        root.addView(off, new LinearLayout.LayoutParams(-1, Math.round(64 * getResources().getDisplayMetrics().density)));
        setContentView(root);

        startSound();
        handler.postDelayed(this::snooze, 10 * 60_000L);   // 10분 동안 안 끄면 자동으로 다시 울림
        KeyService.changed();
    }

    private void startSound() {
        try {
            Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (u == null) u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            player = new MediaPlayer();
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
            player.setDataSource(this, u);
            player.setLooping(true);
            player.prepare();
            player.start();
        } catch (Exception ignored) {}
        vib = getSystemService(Vibrator.class);
        if (vib != null && Build.VERSION.SDK_INT >= 26)
            vib.vibrate(VibrationEffect.createWaveform(new long[]{0, 600, 400}, 0));
    }

    void snooze() {
        Prefs.get(this).edit().putLong(Prefs.SNOOZE_AT, System.currentTimeMillis() + SNOOZE_MS).apply();
        Alarm.schedule(this);
        KeyService.say(this, "5분 뒤에 다시 울려요");
        finish();
    }

    void dismiss() {
        Prefs.get(this).edit().putLong(Prefs.SNOOZE_AT, 0).apply();
        Alarm.schedule(this);
        KeyService.say(this, "알람을 껐어요");
        finish();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (player != null) { try { player.stop(); } catch (Exception ignored) {} player.release(); player = null; }
        if (vib != null) vib.cancel();
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.cancel(AlarmReceiver.RING_ID);
        if (instance == this) instance = null;
        KeyService.changed();
        super.onDestroy();
    }

    @Override public void onBackPressed() { snooze(); }
}
