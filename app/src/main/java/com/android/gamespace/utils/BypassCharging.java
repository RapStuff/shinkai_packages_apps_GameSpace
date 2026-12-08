/* SPDX-License-Identifier: Apache-2.0 */
package com.android.gamespace.utils;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemProperties;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.Log;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public final class BypassCharging {
    private static final String TAG = "GameSpaceBypass";
    private static final String PREFERENCE = "bypass_charge_enabled";
    private static BypassCharging instance;

    private final Context context;
    private final String path = SystemProperties.get("ro.shinkai.bypass_charge.node", "");
    private final String enabled = SystemProperties.get("ro.shinkai.bypass_charge.enable", "");
    private final String disabled = SystemProperties.get("ro.shinkai.bypass_charge.disable", "");
    private final BypassChargeNode node;
    private boolean sessionActive;
    private boolean plugged;
    private boolean observingSettings;
    private boolean receivingBattery;

    private final ContentObserver settingsObserver = new ContentObserver(
            new Handler(Looper.getMainLooper())) {
        @Override
        public void onChange(boolean selfChange) {
            update();
        }
    };

    private final BroadcastReceiver batteryReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            update();
        }
    };

    public static synchronized BypassCharging get(Context context) {
        if (instance == null) instance = new BypassCharging(context.getApplicationContext());
        return instance;
    }

    private BypassCharging(Context context) {
        this.context = context;
        SharedPreferences preferences = context.createDeviceProtectedStorageContext()
                .getSharedPreferences("bypass_charging", Context.MODE_PRIVATE);
        String configuration = path + "\n" + enabled + "\n" + disabled;
        node = new BypassChargeNode(new BypassChargeNode.Node() {
            @Override
            public String read() throws IOException {
                return new String(Files.readAllBytes(new File(path).toPath()),
                        StandardCharsets.UTF_8).trim();
            }

            @Override
            public void write(String value) throws IOException {
                // Never create a missing sysfs control as a regular file.
                try (java.io.OutputStream output = Files.newOutputStream(
                        new File(path).toPath(), java.nio.file.StandardOpenOption.WRITE,
                        java.nio.file.StandardOpenOption.TRUNCATE_EXISTING)) {
                    output.write(value.getBytes(StandardCharsets.UTF_8));
                }
            }
        }, new BypassChargeNode.Journal() {
            @Override
            public boolean isPending() {
                return configuration.equals(preferences.getString("pending", null));
            }

            @Override
            public boolean save() {
                return preferences.edit().putString("pending", configuration).commit();
            }

            @Override
            public boolean clear() {
                return preferences.edit().remove("pending").commit();
            }
        }, enabled, disabled);
    }

    public boolean isConfigured() {
        return !path.isEmpty();
    }

    public boolean isSupported() {
        if (!path.startsWith("/sys/") || path.contains("/../") || path.contains("/./")
                || !validValue(enabled) || !validValue(disabled) || enabled.equals(disabled)) {
            return false;
        }
        File file = new File(path);
        try {
            return file.getCanonicalPath().startsWith("/sys/") && file.isFile()
                    && file.canRead() && file.canWrite();
        } catch (IOException | SecurityException e) {
            return false;
        }
    }

    private static boolean validValue(String value) {
        return value.matches("[A-Za-z0-9_-]{1,64}");
    }

    public void recover() {
        if (!isSupported()) return;
        try {
            node.restore();
        } catch (IOException | SecurityException e) {
            Log.e(TAG, "Could not restore charging", e);
        }
    }

    public void setSessionActive(boolean active) {
        if (!isConfigured()) return;
        if (active && !isSupported()) {
            Log.w(TAG, "Configured bypass node is unavailable");
            return;
        }
        if (active == sessionActive) {
            if (!active) recover();
            return;
        }
        if (active) {
            try {
                context.getContentResolver().registerContentObserver(
                        Settings.System.getUriFor(PREFERENCE), false,
                        settingsObserver, UserHandle.USER_ALL);
                observingSettings = true;
                context.getContentResolver().registerContentObserver(
                        Settings.System.getUriFor("smart_charge_by_user"), false,
                        settingsObserver, UserHandle.USER_ALL);
                Intent battery = context.registerReceiver(batteryReceiver,
                        new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                receivingBattery = true;
                plugged = battery != null
                        && battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
                sessionActive = true;
            } catch (SecurityException e) {
                Log.e(TAG, "Could not monitor bypass charging", e);
                stopObserving();
                recover();
                return;
            }
        } else {
            sessionActive = false;
            stopObserving();
        }
        update();
    }

    private void stopObserving() {
        if (receivingBattery) {
            context.unregisterReceiver(batteryReceiver);
            receivingBattery = false;
        }
        if (observingSettings) {
            context.getContentResolver().unregisterContentObserver(settingsObserver);
            observingSettings = false;
        }
    }

    private void update() {
        if (!isSupported()) return;
        boolean preferenceEnabled = Settings.System.getIntForUser(context.getContentResolver(),
                PREFERENCE, 0, UserHandle.USER_CURRENT) == 1;
        boolean manualChargingControl = Settings.System.getIntForUser(context.getContentResolver(),
                "smart_charge_by_user", 0, UserHandle.USER_CURRENT) == 1;
        try {
            node.update(sessionActive, plugged, preferenceEnabled, manualChargingControl);
        } catch (IOException | SecurityException e) {
            Log.e(TAG, "Could not update bypass charging", e);
        }
    }
}
