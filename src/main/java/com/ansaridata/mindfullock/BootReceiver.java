package com.ansaridata.mindfullock;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Settings;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        SharedPreferences prefs = context.getSharedPreferences("mindful_prefs", Context.MODE_PRIVATE);
        boolean enabled = prefs.getBoolean("enabled", true);
        if (enabled && Settings.canDrawOverlays(context)) {
            Intent svc = new Intent(context, TimerService.class);
            context.startForegroundService(svc);
        }
    }
}
