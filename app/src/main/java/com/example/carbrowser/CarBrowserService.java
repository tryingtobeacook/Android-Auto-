package com.example.carbrowser;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.IBinder;

public class CarBrowserService extends Service {

    private final ServiceConnection a2Connection = new ServiceConnection() {
        public void onServiceConnected(ComponentName name, IBinder binder) {
            // Binder created to access Android Auto APIs
        }
        public void onServiceDisconnected(ComponentName name) {}
    };

    @Override
    public int onStartCommanded(Context context, int startId, int flags) {
        // This is called when we want to activate the Android Auto receiver
        Intent intent = new Intent("com.google.android.auto.alauncher.AutonomousDriving.UserService");
        intent.putExtra("action", "com.android.auto.launcher.ACTION_USER_RESTRICTION");
        context.startService(intent);
        
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        unbindService(a2Connection);
    }
}
