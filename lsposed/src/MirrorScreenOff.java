package io.github.milesmingz.personalsettings.warninghook;

import android.app.KeyguardManager;
import android.content.ContentResolver;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Display;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Ask HyperOS to enter the same idle state used by an active desktop share. */
final class MirrorScreenOff {
    private static final String HANG_UP = "screen_project_hang_up_on";
    private static final int SHORT_PRESS_GO_TO_SLEEP = 1;

    static void install(ClassLoader loader) {
        if (Build.VERSION.SDK_INT != 37 || !"pandora".equals(Build.DEVICE)) {
            return;
        }
        try {
            XposedHelpers.findAndHookMethod("com.android.server.policy.PhoneWindowManager", loader,
                    "powerPress", long.class, int.class, int.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam hook) {
                            if ((int) hook.args[1] != 1) {
                                return;
                            }
                            try {
                                if (requestHangUp(hook.thisObject, (long) hook.args[0])) {
                                    hook.setResult(null);
                                    XposedBridge.log("PersonalSettings: native mirror hangup requested");
                                }
                            } catch (Throwable error) {
                                XposedBridge.log("PersonalSettings: native mirror request failed: " + error);
                            }
                        }
                    });
            XposedBridge.log("PersonalSettings: native mirror power-key hook installed");
        } catch (Throwable error) {
            XposedBridge.log("PersonalSettings: native mirror hook unavailable: " + error);
        }
    }

    private static boolean requestHangUp(Object policy, long eventTime) {
        Context context = (Context) XposedHelpers.getObjectField(policy, "mContext");
        ContentResolver resolver = context.getContentResolver();
        if (!Feature.MIRROR_SCREEN_OFF.isEnabled(resolver)
                || XposedHelpers.getIntField(policy, "mShortPressOnPowerBehavior") != SHORT_PRESS_GO_TO_SLEEP
                || Settings.Secure.getInt(resolver, "synergy_mode", 0) != 1
                || !context.getSystemService(PowerManager.class).isInteractive()) {
            return false;
        }

        // HyperOS wakes on key down. By the time powerPress runs, isInteractive() is
        // already true, but the wake time still identifies that same button press.
        Object internal = XposedHelpers.getObjectField(policy, "mPowerManagerInternal");
        Object wake = XposedHelpers.callMethod(internal, "getLastWakeup");
        Object detector = XposedHelpers.getObjectField(policy, "mSingleKeyGestureDetector");
        if ((wake != null && XposedHelpers.getLongField(wake, "wakeTime") >= eventTime)
                || Boolean.TRUE.equals(XposedHelpers.callMethod(detector, "beganFromNonInteractive"))) {
            return false;
        }

        KeyguardManager keyguard = context.getSystemService(KeyguardManager.class);
        if (keyguard.isKeyguardLocked() || keyguard.isDeviceLocked()
                || Settings.Secure.getInt(resolver, HANG_UP, 0) != 0) {
            return false;
        }
        for (Display display : context.getSystemService(DisplayManager.class).getDisplays()) {
            if (display.getDisplayId() != Display.DEFAULT_DISPLAY
                    && "screen-mirror-ScreenRecorder".equals(display.getName())
                    && display.isValid() && display.getState() == Display.STATE_ON
                    && "com.xiaomi.mirror".equals(XposedHelpers.callMethod(display, "getOwnerPackageName"))
                    && Integer.valueOf(1000).equals(XposedHelpers.callMethod(display, "getOwnerUid"))) {
                // The system consumes and clears this one-shot request itself.
                return Settings.Secure.putInt(resolver, HANG_UP, 1);
            }
        }
        return false;
    }
}
