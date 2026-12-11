package com.deolnureum.aod;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Calendar;
import java.util.Locale;

/** 덜누름 AOD 자체 알람: 매일 알람 + 낮잠 + 다시 울림 중 가장 빠른 것을 예약 */
final class Alarm {
    static long nextDaily(Context c) {
        if (!Prefs.alarmOn(c)) return 0;
        Calendar k = Calendar.getInstance();
        k.set(Calendar.HOUR_OF_DAY, Prefs.alarmH(c));
        k.set(Calendar.MINUTE, Prefs.alarmM(c));
        k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0);
        if (k.getTimeInMillis() <= System.currentTimeMillis() + 1000) k.add(Calendar.DAY_OF_MONTH, 1);
        return k.getTimeInMillis();
    }

    static long nextTrigger(Context c) {
        long now = System.currentTimeMillis(), best = 0;
        for (long t : new long[]{nextDaily(c), Prefs.napAt(c), Prefs.snoozeAt(c)})
            if (t > now && (best == 0 || t < best)) best = t;
        return best;
    }

    static void schedule(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am == null) return;
        PendingIntent op = PendingIntent.getBroadcast(c, 10, new Intent(c, AlarmReceiver.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        long t = nextTrigger(c);
        if (t <= 0) { am.cancel(op); return; }
        PendingIntent show = PendingIntent.getActivity(c, 11, new Intent(c, SettingsActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms())
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, op);
            else am.setAlarmClock(new AlarmManager.AlarmClockInfo(t, show), op);
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, op);
        }
    }

    static String hm(long t) {
        Calendar k = Calendar.getInstance(); k.setTimeInMillis(t);
        return String.format(Locale.KOREA, "%02d:%02d", k.get(Calendar.HOUR_OF_DAY), k.get(Calendar.MINUTE));
    }

    static String dailyText(Context c) {
        return String.format(Locale.KOREA, "%02d:%02d", Prefs.alarmH(c), Prefs.alarmM(c));
    }

    /** AOD 아래쪽에 보이는 한 줄 */
    static String summary(Context c) {
        StringBuilder b = new StringBuilder();
        b.append('[').append(Prefs.modeName(Prefs.mode(c))).append("] ");
        b.append(Prefs.alarmOn(c) ? "알람 " + dailyText(c) : "알람 꺼짐");
        long now = System.currentTimeMillis();
        if (Prefs.napAt(c) > now) b.append(" · 낮잠 ").append(hm(Prefs.napAt(c)));
        if (Prefs.snoozeAt(c) > now) b.append(" · 다시 ").append(hm(Prefs.snoozeAt(c)));
        long te = Prefs.timerEnd(c);
        if (te > now) {
            long s = (te - now) / 1000;
            b.append(String.format(Locale.KOREA, " · %s %d:%02d", Prefs.timerKind(c), s / 60, s % 60));
        }
        return b.toString();
    }
    private Alarm() {}
}
