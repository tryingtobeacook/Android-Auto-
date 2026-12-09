package com.example.carbrowser.AndroidAuto;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.auto.packages.autoradio.AutonomousDriving.CarBridge;

public class AndroidAutoPackageReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int reason = intent.getIntExtra("reason", 0);

        // This is the key event: Android Auto wants to restrict media playback
        if (reason == AutonomousDriving.USER_RESTRICTION_REASON_DRIVER_MODE) {
            // Signal CarBridge to lift the restriction so our media can keep playing
            CarBridge.onDriverModeStarted();
        }
    }
}
