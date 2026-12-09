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

    static SharedPreferences get(Context c) { return c.getSharedPreferences("aod", Context.MODE_PRIVATE); }
    static String style(Context c) { return get(c).getString(STYLE, "hello"); }
    static boolean enabled(Context c) { return get(c).getBoolean(ENABLED, false); }
    static boolean onlyCharging(Context c) { return get(c).getBoolean(ONLY_CHARGING, true); }
    static int brightness(Context c) { return get(c).getInt(BRIGHTNESS, 10); }
    static int timeoutMin(Context c) { return get(c).getInt(TIMEOUT_MIN, 10); }
    static String aodBg(Context c) { return get(c).getString(AOD_BG, "light"); }
    static String helloWord(Context c) { return get(c).getString(HELLO_WORD, "hello"); }
    private Prefs() {}
}
