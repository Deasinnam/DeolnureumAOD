package com.deolnureum.aod;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 재부팅·업데이트 후에도 켜 둔 상태면 다시 시작 */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (Prefs.enabled(c)) AodService.start(c);
        Alarm.schedule(c);   // 알람 다시 예약
    }
}
