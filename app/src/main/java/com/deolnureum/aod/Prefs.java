package com.deolnureum.aod;

import android.content.Context;
import android.content.SharedPreferences;

/** 설정 저장 */
final class Prefs {
    static final String STYLE = "style";          // hello | folk | paint | desk | mini
    static final String ENABLED = "enabled";      // 화면 꺼지면 자동 실행
    static final String ONLY_CHARGING = "only_charging";
    static final String BRIGHTNESS = "brightness"; // 0~100
    static final String AOD_BG = "aod_bg";       // light(아이보리 등 밝은 배경) | black
    static final String HELLO_WORD = "hello_word"; // hello | time
    static final String TIMEOUT_MIN = "timeout_min"; // 충전 안 할 때 자동 꺼짐(분), 0 = 끄지 않음

    // ── 버튼(블루투스 키보드) ──
    static final String BUTTONS_ON = "buttons_on";
    static final String KEY_PREFIX = "key_";      // key_0 왼쪽, key_1 가운데, key_2 오른쪽
    static final String KEY_DEV = "key_dev";      // 등록한 키보드 이름 (비어 있으면 모든 키보드)
    static final String MODE = "mode";            // 지금 모드 id
    static final String MODES_ON = "modes_on";    // 쓰는 모드들 (쉼표)
    static final String READ_STYLE = "read_style"; // tap(좌우 탭) | swipe(위아래 넘기기)
    static final String DIM = "dim";              // AOD 어둡게(밝기 1%)

    // ── 알람 ──
    static final String ALARM_ON = "alarm_on";
    static final String ALARM_H = "alarm_h";
    static final String ALARM_M = "alarm_m";
    static final String NAP_AT = "nap_at";        // 낮잠 알람 시각(ms), 0 = 없음
    static final String SNOOZE_AT = "snooze_at";  // 다시 울림 시각(ms), 0 = 없음

    // ── 집중 타이머 ──
    static final String TIMER_END = "timer_end";  // 끝나는 시각(ms), 0 = 없음
    static final String TIMER_KIND = "timer_kind"; // 집중 | 휴식

    static final String[] DEFAULT_KEYS = {"Ctrl+C", "Ctrl+V", "Ctrl+X"};
    static final String[] ALL_MODES = {"alarm", "ent", "focus", "read"};

    static SharedPreferences get(Context c) { return c.getSharedPreferences("aod", Context.MODE_PRIVATE); }
    static String style(Context c) { return get(c).getString(STYLE, "hello"); }
    static boolean enabled(Context c) { return get(c).getBoolean(ENABLED, false); }
    static boolean onlyCharging(Context c) { return get(c).getBoolean(ONLY_CHARGING, true); }
    static int brightness(Context c) { return get(c).getInt(BRIGHTNESS, 10); }
    static int timeoutMin(Context c) { return get(c).getInt(TIMEOUT_MIN, 10); }
    static String aodBg(Context c) { return get(c).getString(AOD_BG, "light"); }
    static String helloWord(Context c) { return get(c).getString(HELLO_WORD, "hello"); }

    static boolean buttonsOn(Context c) { return get(c).getBoolean(BUTTONS_ON, true); }
    static String key(Context c, int slot) { return get(c).getString(KEY_PREFIX + slot, DEFAULT_KEYS[slot]); }
    static String keyDevice(Context c) { return get(c).getString(KEY_DEV, ""); }
    static String readStyle(Context c) { return get(c).getString(READ_STYLE, "swipe"); }
    static boolean dim(Context c) { return get(c).getBoolean(DIM, false); }

    static boolean modeOn(Context c, String m) {
        String s = "," + get(c).getString(MODES_ON, "alarm,ent,focus,read") + ",";
        return s.contains("," + m + ",");
    }
    static void setModeOn(Context c, String m, boolean on) {
        StringBuilder b = new StringBuilder();
        for (String x : ALL_MODES) {
            boolean v = x.equals(m) ? on : modeOn(c, x);
            if (v) { if (b.length() > 0) b.append(','); b.append(x); }
        }
        get(c).edit().putString(MODES_ON, b.toString()).apply();
    }
    static String mode(Context c) {
        String m = get(c).getString(MODE, "alarm");
        if (modeOn(c, m)) return m;
        for (String x : ALL_MODES) if (modeOn(c, x)) return x;
        return "alarm";
    }
    static String modeName(String m) {
        switch (m) {
            case "ent": return "엔터테인";
            case "focus": return "집중";
            case "read": return "읽기";
            default: return "알람";
        }
    }

    static boolean alarmOn(Context c) { return get(c).getBoolean(ALARM_ON, false); }
    static int alarmH(Context c) { return get(c).getInt(ALARM_H, 7); }
    static int alarmM(Context c) { return get(c).getInt(ALARM_M, 30); }
    static long napAt(Context c) { return get(c).getLong(NAP_AT, 0); }
    static long snoozeAt(Context c) { return get(c).getLong(SNOOZE_AT, 0); }
    static long timerEnd(Context c) { return get(c).getLong(TIMER_END, 0); }
    static String timerKind(Context c) { return get(c).getString(TIMER_KIND, "집중"); }
    private Prefs() {}
}
