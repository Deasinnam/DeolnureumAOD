package com.deolnureum.aod;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.media.AudioManager;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.speech.tts.TextToSpeech;
import android.util.DisplayMetrics;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

import java.util.Calendar;
import java.util.Locale;

/**
 * 블루투스 키보드(키 3개)를 받아 모드별 기능을 실행하는 접근성 서비스.
 * 한 번 / 두 번 누르기, 왼쪽+오른쪽 동시 누르기 = 다음 모드.
 */
public class KeyService extends AccessibilityService {
    static volatile KeyService instance;
    /** 설정 화면에서 키를 등록할 때: 0 왼쪽, 1 가운데, 2 오른쪽, -1 없음 */
    static volatile int learnSlot = -1;
    interface Listener { void onKey(String id, String device, boolean bound); }
    static volatile Listener listener;

    private static final long DOUBLE_MS = 380, COMBO_MS = 250;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int pendingKey = -1;
    private long pendingT;
    private Runnable pendingRun;
    private TextToSpeech tts;
    private boolean ttsReady;
    private View keepOn;          // 화면 꺼짐 방지용 1px 창
    private boolean autoScroll;
    private final Runnable scrollTick = new Runnable() {
        @Override public void run() {
            if (!autoScroll) return;
            pageNext(0.35f);
            handler.postDelayed(this, 3500);
        }
    };
    private final Runnable timerDone = this::onTimerDone;

    // ───────── 연결 ─────────
    @Override protected void onServiceConnected() {
        instance = this;
        tts = new TextToSpeech(this, st -> {
            ttsReady = st == TextToSpeech.SUCCESS;
            if (ttsReady) tts.setLanguage(Locale.KOREAN);
        });
        long te = Prefs.timerEnd(this);
        if (te > System.currentTimeMillis()) handler.postDelayed(timerDone, te - System.currentTimeMillis());
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {}
    @Override public void onInterrupt() {}

    @Override public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        setKeepOn(false);
        if (tts != null) tts.shutdown();
        if (instance == this) instance = null;
        super.onDestroy();
    }

    static boolean running() { return instance != null; }

    // ───────── 키 받기 ─────────
    static String keyId(KeyEvent e) {
        StringBuilder b = new StringBuilder();
        if (e.isCtrlPressed()) b.append("Ctrl+");
        if (e.isAltPressed()) b.append("Alt+");
        if (e.isShiftPressed()) b.append("Shift+");
        if (e.isMetaPressed()) b.append("Meta+");
        String k = KeyEvent.keyCodeToString(e.getKeyCode());
        if (k.startsWith("KEYCODE_")) k = k.substring(8);
        return b.append(k).toString();
    }

    static String deviceName(KeyEvent e) {
        return e.getDevice() != null ? e.getDevice().getName() : "";
    }

    @Override protected boolean onKeyEvent(KeyEvent e) {
        if (KeyEvent.isModifierKey(e.getKeyCode())) return false;
        String id = keyId(e), dev = deviceName(e);

        // 등록(학습) 중이면 이 키를 저장
        if (learnSlot >= 0) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                Prefs.get(this).edit().putString(Prefs.KEY_PREFIX + learnSlot, id).putString(Prefs.KEY_DEV, dev).apply();
                learnSlot = -1;
                Listener l = listener; if (l != null) handler.post(() -> l.onKey(id, dev, true));
            }
            return true;
        }

        int slot = -1;
        if (Prefs.buttonsOn(this)) {
            String want = Prefs.keyDevice(this);
            if (want.isEmpty() || want.equals(dev)) {
                for (int s = 0; s < 3; s++) if (id.equals(Prefs.key(this, s))) { slot = s; break; }
            }
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
            Listener l = listener; boolean bound = slot >= 0;
            if (l != null) handler.post(() -> l.onKey(id, dev, bound));
            if (slot >= 0) press(slot);
        }
        return slot >= 0;   // 등록된 키만 가로챔 (다른 키는 원래대로)
    }

    private void press(int k) {
        long now = SystemClock.uptimeMillis();
        if (pendingKey >= 0) {
            boolean combo = (pendingKey == 0 && k == 2) || (pendingKey == 2 && k == 0);
            if (combo && now - pendingT < COMBO_MS) { cancelPending(); nextMode(); return; }
            if (pendingKey == k && now - pendingT < DOUBLE_MS) { cancelPending(); fire(k, true); return; }
            int old = pendingKey; cancelPending(); fire(old, false);
        }
        pendingKey = k; pendingT = now;
        pendingRun = () -> { pendingKey = -1; fire(k, false); };
        handler.postDelayed(pendingRun, DOUBLE_MS);
    }

    private void cancelPending() {
        if (pendingRun != null) handler.removeCallbacks(pendingRun);
        pendingRun = null; pendingKey = -1;
    }

    // ───────── 모드 ─────────
    private void nextMode() {
        String cur = Prefs.mode(this);
        int i = 0;
        for (int j = 0; j < Prefs.ALL_MODES.length; j++) if (Prefs.ALL_MODES[j].equals(cur)) i = j;
        String next = cur;
        for (int n = 1; n <= Prefs.ALL_MODES.length; n++) {
            String m = Prefs.ALL_MODES[(i + n) % Prefs.ALL_MODES.length];
            if (Prefs.modeOn(this, m)) { next = m; break; }
        }
        Prefs.get(this).edit().putString(Prefs.MODE, next).apply();
        int idx = 0;
        for (int j = 0; j < Prefs.ALL_MODES.length; j++) if (Prefs.ALL_MODES[j].equals(next)) idx = j;
        buzz(idx + 1);
        say(this, Prefs.modeName(next) + " 모드");
        changed();
    }

    private void fire(int k, boolean dbl) {
        String m = Prefs.mode(this);
        if (AlarmActivity.ringing()) {     // 알람이 울리면 어느 모드든: 가운데 두 번 = 끄기, 나머지 = 다시 울림
            AlarmActivity a = AlarmActivity.instance;
            if (a != null) a.runOnUiThread(k == 1 && dbl ? a::dismiss : a::snooze);
            return;
        }
        buzz(dbl ? 2 : 1);
        switch (m) {
            case "ent": ent(k, dbl); break;
            case "focus": focus(k, dbl); break;
            case "read": read(k, dbl); break;
            default: alarm(k, dbl);
        }
        changed();
    }

    // ① 알람 모드
    private static final String[] STYLES = {"hello", "folk", "mini", "desk", "paint"};
    private static final String[] STYLE_NAMES = {"헬로", "폴킨토시", "미니 컴퓨터", "데스크톱", "그림판"};

    private void alarm(int k, boolean dbl) {
        if (k == 0 && !dbl) {               // AOD 켜기/끄기
            AodActivity a = AodActivity.instance;
            if (a != null) a.runOnUiThread(a::finish);
            else {
                try { startActivity(new Intent(this, AodActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
                catch (RuntimeException ex) { say(this, "시계를 띄우지 못했어요"); }
            }
        } else if (k == 0) {                // 화면 스타일 바꾸기
            String cur = Prefs.style(this); int i = 0;
            for (int j = 0; j < STYLES.length; j++) if (STYLES[j].equals(cur)) i = j;
            int n = (i + 1) % STYLES.length;
            Prefs.get(this).edit().putString(Prefs.STYLE, STYLES[n]).apply();
            AodActivity a = AodActivity.instance;
            if (a != null) a.runOnUiThread(a::reload);
            toast(STYLE_NAMES[n] + " 화면");
        } else if (k == 1 && !dbl) {        // 밝기 어둡게/보통
            boolean d = !Prefs.dim(this);
            Prefs.get(this).edit().putBoolean(Prefs.DIM, d).apply();
            AodActivity a = AodActivity.instance;
            if (a != null) a.runOnUiThread(a::applyBrightness);
            toast(d ? "화면 아주 어둡게" : "화면 밝기 보통");
        } else if (k == 1) {                // 울리는 알람이 없을 때: 다시 울림 예약 취소
            Prefs.get(this).edit().putLong(Prefs.SNOOZE_AT, 0).putLong(Prefs.NAP_AT, 0).apply();
            Alarm.schedule(this);
            say(this, "다시 울림과 낮잠 알람을 지웠어요");
        } else if (!dbl) {                  // 다음 알람 켜기/끄기
            boolean on = !Prefs.alarmOn(this);
            Prefs.get(this).edit().putBoolean(Prefs.ALARM_ON, on).apply();
            Alarm.schedule(this);
            say(this, on ? spokenTime(Prefs.alarmH(this), Prefs.alarmM(this)) + " 알람을 켰어요" : "알람을 껐어요");
        } else {                            // 낮잠 +30분
            long now = System.currentTimeMillis(), nap = Prefs.napAt(this);
            nap = (nap > now ? nap : now) + 30 * 60_000L;
            Prefs.get(this).edit().putLong(Prefs.NAP_AT, nap).apply();
            Alarm.schedule(this);
            long min = Math.round((nap - now) / 60_000.0);
            say(this, "낮잠 알람 " + min + "분 뒤, " + spokenClock(nap));
        }
    }

    // ② 엔터테인 모드
    private void ent(int k, boolean dbl) {
        AudioManager am = getSystemService(AudioManager.class);
        DisplayMetrics d = getResources().getDisplayMetrics();
        if (k == 0 && !dbl) { if (am != null) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); }
        else if (k == 2 && !dbl) { if (am != null) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); }
        else if (k == 1 && !dbl) {
            Intent n = getPackageManager().getLaunchIntentForPackage("com.netflix.mediaclient");
            if (n == null) { toast("넷플릭스 앱이 없어요"); return; }
            n.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(n); } catch (RuntimeException ex) { toast("넷플릭스를 열지 못했어요"); }
        } else if (k == 1) media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
        else if (k == 0) doubleTap(d.widthPixels * 0.22f, d.heightPixels * 0.5f);   // 10초 뒤로 (화면 왼쪽 두 번 탭)
        else doubleTap(d.widthPixels * 0.78f, d.heightPixels * 0.5f);               // 10초 앞으로
    }

    private void media(int code) {
        AudioManager am = getSystemService(AudioManager.class);
        if (am == null) return;
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
    }

    // ③ 집중 모드
    private void focus(int k, boolean dbl) {
        if (k == 0 && !dbl) {               // 소리 → 진동 → 무음
            AudioManager am = getSystemService(AudioManager.class);
            if (am == null) return;
            int cur = am.getRingerMode();
            int next = cur == AudioManager.RINGER_MODE_NORMAL ? AudioManager.RINGER_MODE_VIBRATE
                    : cur == AudioManager.RINGER_MODE_VIBRATE ? AudioManager.RINGER_MODE_SILENT : AudioManager.RINGER_MODE_NORMAL;
            try {
                am.setRingerMode(next);
                toast(next == AudioManager.RINGER_MODE_NORMAL ? "소리" : next == AudioManager.RINGER_MODE_VIBRATE ? "진동" : "무음");
            } catch (SecurityException ex) {
                toast("무음으로 바꾸려면 '방해 금지 권한'을 허용해 주세요");
            }
        } else if (k == 0) {                // 방해 금지 켜기/끄기
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm == null) return;
            if (!nm.isNotificationPolicyAccessGranted()) { toast("설정에서 '방해 금지 권한'을 허용해 주세요"); return; }
            boolean on = nm.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_ALL;
            nm.setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_PRIORITY : NotificationManager.INTERRUPTION_FILTER_ALL);
            say(this, on ? "방해 금지를 켰어요" : "방해 금지를 껐어요");
        } else if (k == 1) {                // 25분 집중 / 5분 휴식
            String kind = dbl ? "휴식" : "집중";
            long now = System.currentTimeMillis();
            if (!dbl && Prefs.timerEnd(this) > now && "집중".equals(Prefs.timerKind(this))) { stopTimer(); say(this, "집중 타이머를 멈췄어요"); return; }
            startTimer(kind, (dbl ? 5 : 25) * 60_000L);
            say(this, kind + " " + (dbl ? 5 : 25) + "분 시작");
        } else if (!dbl) {                  // 시각과 남은 시간 안내
            Calendar c = Calendar.getInstance();
            String s = "지금 " + spokenTime(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
            long left = Prefs.timerEnd(this) - System.currentTimeMillis();
            if (left > 0) s += ", " + Prefs.timerKind(this) + " " + Math.max(1, Math.round(left / 60_000.0)) + "분 남았어요";
            say(this, s);
        } else {                            // 타이머 +5분
            long now = System.currentTimeMillis(), te = Prefs.timerEnd(this);
            if (te <= now) { startTimer("집중", 5 * 60_000L); say(this, "집중 5분 시작"); return; }
            startTimer(Prefs.timerKind(this), te - now + 5 * 60_000L);
            say(this, "5분 늘렸어요");
        }
    }

    private void startTimer(String kind, long ms) {
        handler.removeCallbacks(timerDone);
        Prefs.get(this).edit().putLong(Prefs.TIMER_END, System.currentTimeMillis() + ms).putString(Prefs.TIMER_KIND, kind).apply();
        handler.postDelayed(timerDone, ms);
    }

    private void stopTimer() {
        handler.removeCallbacks(timerDone);
        Prefs.get(this).edit().putLong(Prefs.TIMER_END, 0).apply();
    }

    private void onTimerDone() {
        String kind = Prefs.timerKind(this);
        Prefs.get(this).edit().putLong(Prefs.TIMER_END, 0).apply();
        try { RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)).play(); } catch (Exception ignored) {}
        buzz(3);
        say(this, kind + " 시간이 끝났어요");
        changed();
    }

    // ④ 읽기 모드
    private void read(int k, boolean dbl) {
        DisplayMetrics d = getResources().getDisplayMetrics();
        boolean tap = "tap".equals(Prefs.readStyle(this));
        if (k == 0 && !dbl) {
            if (tap) tap(d.widthPixels * 0.08f, d.heightPixels * 0.5f); else pagePrev(0.7f);
        } else if (k == 0) {                // 맨 위로
            for (int i = 0; i < 6; i++) handler.postDelayed(() -> pagePrev(0.85f), i * 220L);
        } else if (k == 1 && !dbl) {        // 화면 꺼짐 방지
            boolean on = keepOn == null;
            setKeepOn(on);
            toast(on ? "화면 꺼짐 방지 켜짐" : "화면 꺼짐 방지 꺼짐");
        } else if (k == 1) {                // 자동 스크롤
            autoScroll = !autoScroll;
            handler.removeCallbacks(scrollTick);
            if (autoScroll) handler.postDelayed(scrollTick, 1500);
            toast(autoScroll ? "자동 스크롤 시작" : "자동 스크롤 멈춤");
        } else if (!dbl) {
            if (tap) tap(d.widthPixels * 0.92f, d.heightPixels * 0.5f); else pageNext(0.7f);
        } else pageNext(0.9f);              // 쇼츠·릴스 다음 영상
    }

    private void pageNext(float frac) {
        DisplayMetrics d = getResources().getDisplayMetrics();
        float x = d.widthPixels * 0.5f, h = d.heightPixels;
        swipe(x, h * (0.5f + frac / 2), x, h * (0.5f - frac / 2), 250);
    }

    private void pagePrev(float frac) {
        DisplayMetrics d = getResources().getDisplayMetrics();
        float x = d.widthPixels * 0.5f, h = d.heightPixels;
        swipe(x, h * (0.5f - frac / 2), x, h * (0.5f + frac / 2), 250);
    }

    private void swipe(float x1, float y1, float x2, float y2, long dur) {
        Path p = new Path(); p.moveTo(x1, y1); p.lineTo(x2, y2);
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, dur)).build(), null, null);
    }

    private void tap(float x, float y) {
        Path p = new Path(); p.moveTo(x, y);
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 40)).build(), null, null);
    }

    private void doubleTap(float x, float y) {
        Path p = new Path(); p.moveTo(x, y);
        dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, 40))
                .addStroke(new GestureDescription.StrokeDescription(p, 140, 40)).build(), null, null);
    }

    private void setKeepOn(boolean on) {
        WindowManager wm = getSystemService(WindowManager.class);
        if (wm == null) return;
        if (on && keepOn == null) {
            keepOn = new View(this);
            keepOn.setKeepScreenOn(true);
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(1, 1,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                    PixelFormat.TRANSLUCENT);
            try { wm.addView(keepOn, lp); } catch (RuntimeException ex) { keepOn = null; }
        } else if (!on && keepOn != null) {
            try { wm.removeView(keepOn); } catch (RuntimeException ignored) {}
            keepOn = null;
        }
    }

    // ───────── 알림 도우미 ─────────
    private void buzz(int n) {
        Vibrator v = getSystemService(Vibrator.class);
        if (v == null || Build.VERSION.SDK_INT < 26) return;
        long[] w = new long[n * 2];
        for (int i = 0; i < n; i++) { w[i * 2] = i == 0 ? 0 : 90; w[i * 2 + 1] = 45; }
        v.vibrate(VibrationEffect.createWaveform(w, -1));
    }

    private void toast(String s) { handler.post(() -> Toast.makeText(this, s, Toast.LENGTH_SHORT).show()); }

    /** 화면에 띄우고, 서비스가 켜져 있으면 소리로도 읽어 줌 */
    static void say(Context c, String s) {
        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(c.getApplicationContext(), s, Toast.LENGTH_SHORT).show());
        KeyService k = instance;
        if (k != null && k.ttsReady) k.tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, "dnr");
    }

    /** AOD 화면의 상태 줄 새로 고침 */
    static void changed() {
        AodActivity a = AodActivity.instance;
        if (a != null) a.runOnUiThread(a::refreshStatus);
    }

    static String spokenTime(int h, int m) {
        String ap = h < 12 ? "오전" : "오후";
        int hh = h % 12 == 0 ? 12 : h % 12;
        return ap + " " + hh + "시" + (m == 0 ? "" : " " + m + "분");
    }

    static String spokenClock(long t) {
        Calendar c = Calendar.getInstance(); c.setTimeInMillis(t);
        return spokenTime(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE));
    }
}
