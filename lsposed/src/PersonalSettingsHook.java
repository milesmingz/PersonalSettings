package io.github.milesmingz.personalsettings.warninghook;

import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.os.SystemClock;
import android.provider.Settings;

import java.util.List;
import java.util.concurrent.TimeUnit;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class PersonalSettingsHook implements IXposedHookLoadPackage {
    private static final String SETTINGS_PACKAGE = "com.android.settings";
    private static final String SCREEN_SHARE_CONTROLLER =
            "com.android.settings.development.SensitiveContentProtectionPreferenceController";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam loadPackage) {
        if ("com.android.systemui".equals(loadPackage.packageName)) {
            UsbTimeoutHook.install();
            StatusClock.install(loadPackage.classLoader);
            return;
        }
        if ("android".equals(loadPackage.packageName)) {
            hookPeriodicAuth(loadPackage.classLoader);
            MirrorScreenOff.install(loadPackage.classLoader);
            return;
        }
        if (SETTINGS_PACKAGE.equals(loadPackage.packageName)) {
            LockScreenTimeoutOptions.install(loadPackage.classLoader);
            hookScreenShareReset(loadPackage.classLoader);
        }
        WarningHook.install(loadPackage, Feature::skipWarning);
    }

    private static void hookPeriodicAuth(ClassLoader loader) {
        String listener = "com.android.server.locksettings.LockSettingsStrongAuth$StrongAuthTimeoutAlarmListener";
        try {
            XposedHelpers.findAndHookMethod(listener, loader, "onAlarm", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam hook) {
                    try {
                        if (shouldSkipTimeout(hook.thisObject)) {
                            hook.setResult(null);
                        }
                    } catch (Throwable error) {
                        // A framework change must leave normal authentication in effect.
                        XposedBridge.log("PersonalSettings: keeping default lock timeout: " + error);
                    }
                }
            });
            XposedBridge.log("PersonalSettings: periodic lock timeout hook installed");
        } catch (Throwable error) {
            XposedBridge.log("PersonalSettings: periodic lock timeout hook unavailable: " + error);
        }
    }

    private static boolean shouldSkipTimeout(Object alarm) {
        if (XposedHelpers.getIntField(alarm, "mUserId") != 0) {
            return false;
        }
        long timeout = TimeUnit.HOURS.toMillis(72);
        long lastAuth = XposedHelpers.getLongField(alarm, "mLatestStrongAuthTime");
        if (lastAuth <= 0 || SystemClock.elapsedRealtime() - lastAuth < timeout) {
            return false;
        }
        Object service = XposedHelpers.getObjectField(alarm, "this$0");
        Context context = (Context) XposedHelpers.getObjectField(service, "mContext");
        if (!Feature.SKIP_PERIODIC_AUTH.isEnabled(context.getContentResolver())) {
            return false;
        }
        DevicePolicyManager policy = context.getSystemService(DevicePolicyManager.class);
        if (policy == null) {
            return false;
        }
        List<ComponentName> admins = policy.getActiveAdmins();
        if (admins != null) {
            for (ComponentName admin : admins) {
                String name = admin.getPackageName();
                if (policy.isDeviceOwnerApp(name) || policy.isProfileOwnerApp(name)) {
                    return false;
                }
            }
        }
        long required = (Long) XposedHelpers.callMethod(policy, "getRequiredStrongAuthTimeout",
                new Class<?>[]{ComponentName.class, int.class}, null, 0);
        return required == timeout;
    }

    private static void hookScreenShareReset(ClassLoader loader) {
        try {
            XposedHelpers.findAndHookMethod(SCREEN_SHARE_CONTROLLER, loader,
                    "onDeveloperOptionsSwitchDisabled", new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam hook) {
                            if (hook.hasThrowable()) {
                                return;
                            }
                            try {
                                Context context = (Context) XposedHelpers.getObjectField(hook.thisObject, "mContext");
                                ContentResolver resolver = context.getContentResolver();
                                if (Feature.SHOW_NOTIFICATIONS.isEnabled(resolver)) {
                                    Settings.Global.putInt(resolver, Feature.SCREEN_SHARE_PROTECTION, 1);
                                }
                            } catch (NoSuchFieldError | RuntimeException error) {
                                XposedBridge.log("PersonalSettings: could not restore screen-share setting: " + error);
                            }
                        }
                    });
        } catch (XposedHelpers.ClassNotFoundError | NoSuchMethodError error) {
            XposedBridge.log("PersonalSettings: developer options hook is unavailable: " + error);
        }
    }
}
