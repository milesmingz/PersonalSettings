package io.github.milesmingz.personalsettings.warninghook;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import java.util.function.Predicate;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class WarningHook implements IXposedHookLoadPackage {
    static final String SECURITY_CENTER = "com.miui.securitycenter";
    static final long SUPPORTED_VERSION = 40001380L;
    private static final String INTERCEPT_ACTIVITY =
            "com.miui.permcenter.privacymanager.SpecialPermissionInterceptActivity";
    private static final String BASE_FRAGMENT =
            "com.miui.permcenter.privacymanager.InterceptBaseFragment";
    private static final String PERMISSION_FRAGMENT =
            "com.miui.permcenter.privacymanager.InterceptPermissionFragment";
    private static final String SETTINGS_APP = "com.android.settings";
    private static final String ACTIVE_BOOT_KEY = "personal_settings_skip_warning_boot";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam loadPackage) {
        install(loadPackage, resolver -> {
            int boot = Settings.Global.getInt(resolver, "boot_count", -1);
            return boot >= 0 && Settings.Global.getInt(resolver, ACTIVE_BOOT_KEY, -1) == boot;
        });
    }

    static void install(XC_LoadPackage.LoadPackageParam loadPackage, Predicate<ContentResolver> enabled) {
        if (!SECURITY_CENTER.equals(loadPackage.packageName)) {
            return;
        }

        try {
            XposedHelpers.findAndHookMethod(BASE_FRAGMENT, loadPackage.classLoader, "onInflateView",
                    LayoutInflater.class, ViewGroup.class, Bundle.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam hook) {
                            Object fragment = hook.thisObject;
                            if (hook.hasThrowable() || !(hook.getResult() instanceof View)
                                    || !PERMISSION_FRAGMENT.equals(fragment.getClass().getName())) {
                                return;
                            }

                            Object owner = XposedHelpers.callMethod(fragment, "getActivity");
                            if (owner instanceof Activity && shouldSkip((Activity) owner, enabled)) {
                                ((View) hook.getResult()).post(
                                        () -> confirmWarning(fragment, (Activity) owner, enabled));
                            }
                        }
                    });
        } catch (XposedHelpers.ClassNotFoundError | NoSuchMethodError error) {
            XposedBridge.log("PersonalSettings: warning screen is unavailable: " + error);
        }
    }

    private static void confirmWarning(Object fragment, Activity activity, Predicate<ContentResolver> enabled) {
        try {
            if (activity.isFinishing() || activity.isDestroyed()
                    || XposedHelpers.callMethod(fragment, "getActivity") != activity
                    || !shouldSkip(activity, enabled)) {
                return;
            }

            // The original confirm callback updates adb_enabled before returning the result.
            XposedHelpers.callMethod(fragment, "e0", true);
        } catch (NoSuchMethodError | XposedHelpers.InvocationTargetError | RuntimeException error) {
            XposedBridge.log("PersonalSettings: could not confirm the Xiaomi warning: " + error);
        }
    }

    private static boolean shouldSkip(Activity activity, Predicate<ContentResolver> enabled) {
        if (!INTERCEPT_ACTIVITY.equals(activity.getClass().getName())
                || !SETTINGS_APP.equals(activity.getCallingPackage())) {
            return false;
        }

        Intent intent = activity.getIntent();
        String permission = intent == null ? null : intent.getStringExtra("permName");
        if (!"miui_open_debug".equals(permission) && !"miui_barrier_free".equals(permission)) {
            return false;
        }

        try {
            return enabled.test(activity.getContentResolver())
                    && activity.getPackageManager().getPackageInfo(SECURITY_CENTER, 0)
                            .getLongVersionCode() == SUPPORTED_VERSION;
        } catch (PackageManager.NameNotFoundException | RuntimeException error) {
            return false;
        }
    }
}
