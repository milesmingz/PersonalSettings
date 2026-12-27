package io.github.milesmingz.personalsettings.warninghook;

import android.app.Application;
import android.app.Instrumentation;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.os.UserHandle;
import android.provider.Settings;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

final class UsbTimeoutHook extends BroadcastReceiver {
    private static final String USB_STATE = "android.hardware.usb.action.USB_STATE";
    private static final String TIMEOUT = Settings.System.SCREEN_OFF_TIMEOUT;
    private final ContentResolver resolver;
    private boolean connected;

    static void install() {
        try {
            XposedHelpers.findAndHookMethod(Instrumentation.class, "callApplicationOnCreate",
                    Application.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam hook) {
                            if (hook.hasThrowable() || !"com.android.systemui".equals(Application.getProcessName())
                                    || !Process.myUserHandle().equals(UserHandle.getUserHandleForUid(0))) {
                                return;
                            }
                            new UsbTimeoutHook((Application) hook.args[0]);
                        }
                    });
        } catch (Throwable error) {
            XposedBridge.log("PersonalSettings: USB receiver unavailable: " + error);
        }
    }

    private UsbTimeoutHook(Context context) {
        resolver = context.getContentResolver();
        Handler handler = new Handler(Looper.getMainLooper());
        ContentObserver observer = new ContentObserver(handler) {
            @Override
            public void onChange(boolean selfChange) {
                refresh();
            }
        };
        resolver.registerContentObserver(Settings.Global.getUriFor(Feature.USB_TIMEOUT.key), false, observer);
        resolver.registerContentObserver(Settings.Global.getUriFor(UsbDuration.KEY), false, observer);
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ADB_ENABLED), false, observer);
        Intent initial = context.registerReceiver(this, new IntentFilter(USB_STATE), null, handler,
                Context.RECEIVER_NOT_EXPORTED);
        onReceive(context, initial);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        connected = intent != null && intent.getBooleanExtra("configured", false)
                && intent.getBooleanExtra("connected", false) && intent.getBooleanExtra("adb", false);
        refresh();
    }

    private void refresh() {
        try {
            boolean apply = connected && Feature.USB_TIMEOUT.isEnabled(resolver)
                    && Settings.Global.getInt(resolver, Settings.Global.ADB_ENABLED, 0) == 1;
            String saved = Settings.Global.getString(resolver, UsbDuration.BACKUP);
            if (!apply && saved == null) {
                return;
            }
            int current = Settings.System.getInt(resolver, TIMEOUT);
            if (apply) {
                int target = UsbDuration.read(resolver).timeoutMillis();
                if (saved == null && !Settings.Global.putString(resolver, UsbDuration.BACKUP, Integer.toString(current))) {
                    return;
                }
                if (current != target && !Settings.System.putInt(resolver, TIMEOUT, target)) {
                    XposedBridge.log("PersonalSettings: USB timeout write failed");
                    return;
                }
                XposedBridge.log("PersonalSettings: USB timeout active " + target);
            } else {
                // Persist the backup across SystemUI restarts and clear it only after a successful restore.
                int original = Integer.parseInt(saved);
                if (original == current || Settings.System.putInt(resolver, TIMEOUT, original)) {
                    Settings.Global.putString(resolver, UsbDuration.BACKUP, null);
                    XposedBridge.log("PersonalSettings: USB timeout restored " + original);
                }
            }
        } catch (Exception error) {
            XposedBridge.log("PersonalSettings: USB timeout update failed: " + error);
        }
    }
}
