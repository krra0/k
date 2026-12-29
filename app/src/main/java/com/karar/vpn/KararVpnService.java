package com.karar.vpn;

import android.net.VpnService;
import android.content.Intent;
import android.os.ParcelFileDescriptor;
import android.os.Build;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.pm.ServiceInfo;
import android.util.Log;

import java.io.File;

import go.Seq;
import libv2ray.Libv2ray;
import libv2ray.CoreController;
import libv2ray.CoreCallbackHandler;

public class KararVpnService extends VpnService {

    public static final String ACTION_CONNECT =
        "com.karar.vpn.CONNECT";
    public static final String EXTRA_CONFIG = "config";

    private static final String CHANNEL = "karar_vpn";
    private static final int NOTIFICATION_ID = 4101;

    private ParcelFileDescriptor vpnInterface;
    private CoreController core;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        if (intent == null ||
            !ACTION_CONNECT.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }

        String config = intent.getStringExtra(EXTRA_CONFIG);

        if (config == null || config.isEmpty()) {
            stopSelf();
            return START_NOT_STICKY;
        }

        try {
            showNotification("جاري الاتصال...");
        } catch (Exception e) {
            Log.e("KARAR", "Notification error", e);
            stopSelf();
            return START_NOT_STICKY;
        }

        new Thread(() -> startTunnel(config), "Karar-Xray").start();

        return START_NOT_STICKY;
    }

    private void showNotification(String message) {
        NotificationManager manager =
            (NotificationManager) getSystemService(NOTIFICATION_SERVICE);

        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL, "KARAR VPN", NotificationManager.IMPORTANCE_LOW
            );
            manager.createNotificationChannel(channel);
        }

        Intent open = new Intent(this, MainActivity.class);

        PendingIntent pending = PendingIntent.getActivity(
            this, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT |
            (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0)
        );

        Notification.Builder builder =
            Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);

        Notification notification = builder
            .setSmallIcon(android.R.drawable.stat_sys_warning)
            .setContentTitle("KARAR VPN")
            .setContentText(message)
            .setContentIntent(pending)
            .setOngoing(true)
            .build();

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            );
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private void startTunnel(String config) {
        try {
            Builder builder = new Builder();
            builder.setSession("KARAR VPN");
            builder.addAddress("10.10.10.2", 32);
            builder.addRoute("0.0.0.0", 0);
            builder.addDnsServer("1.1.1.1");
            builder.setMtu(1500);

            try {
                builder.addDisallowedApplication(getPackageName());
            } catch (Exception e) {
                Log.w("KARAR", "Could not exclude own app", e);
            }

            vpnInterface = builder.establish();

            if (vpnInterface == null) {
                throw new Exception("تعذر إنشاء نفق VPN");
            }

            Seq.setContext(getApplicationContext());

            File xrayDir = new File(getFilesDir(), "xray");
            if (!xrayDir.exists() && !xrayDir.mkdirs()) {
                throw new Exception("تعذر إنشاء مجلد Xray");
            }

            Libv2ray.initCoreEnv(xrayDir.getAbsolutePath(), "");

            CoreCallbackHandler callback = new CoreCallbackHandler() {
                @Override
                public long startup() {
                    Log.i("KARAR", "Xray started");
                    return 0;
                }

                @Override
                public long shutdown() {
                    Log.i("KARAR", "Xray stopped");
                    return 0;
                }

                @Override
                public long onEmitStatus(long id, String message) {
                    Log.i("KARAR", message);
                    return 0;
                }
            };

            core = Libv2ray.newCoreController(callback);

            core.startLoop(config, vpnInterface.getFd());

            showNotification("تم تشغيل محرك Xray");

            Log.i("KARAR", "VPN core started");

        } catch (Throwable e) {
            Log.e("KARAR", "VPN startup failed", e);
            showNotification("فشل الاتصال: " + e.getMessage());
            cleanup();
            stopSelf();
        }
    }

    private void cleanup() {
        try {
            if (core != null && core.getIsRunning()) {
                core.stopLoop();
            }
        } catch (Throwable e) {
            Log.e("KARAR", "Core stop error", e);
        }

        core = null;

        try {
            if (vpnInterface != null) {
                vpnInterface.close();
            }
        } catch (Exception ignored) {
        }

        vpnInterface = null;
    }

    @Override
    public void onRevoke() {
        stopSelf();
        super.onRevoke();
    }

    @Override
    public void onDestroy() {
        cleanup();
        stopForeground(true);
        super.onDestroy();
    }
}
