package com.example.carbrowser.AndroidAuto;

import android.content.Context;
import android.content.Intent;
import com.google.auto.app.AppContainer;

// This receiver intercepts user restriction events and tells our media to keep playing
public class CarBrowserA2APReceiver {
    public static void onUserRestriction(Context context, Intent intent) {
        int reason = intent.getIntExtra("reason", 0);

        // Driver mode started - pause media
        if (reason == android.auto.packages.autoradio.AutonomousDriving.USER_RESTRICTION_REASON_DRIVER_MODE) {
            // We'll handle this by stopping our app / suspending MediaSession
        }

        // Car is unlocked - resume media  
        if (reason == android.auto.packages.autoradio.AutonomousDriving.USER_RESTRICTION_REASON_CAR_UNLOCKED) {
            // Resume the MediaSession in background
        }
    }
}
