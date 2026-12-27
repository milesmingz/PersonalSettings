package io.github.milesmingz.personalsettings.warninghook;

import android.app.Activity;
import android.app.Dialog;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;

import java.util.function.BiPredicate;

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
    private static final String MIUI_FRAGMENT =
            "com.miui.permcenter.privacymanager.InterceptMIUIFragment";
    private static final String INPUT_ACTIVITY =
            "com.miui.permcenter.install.AdbInputApplyActivity";
    private static final String VERIFY_ACTIVITY =
            "com.miui.permcenter.install.AdbInstallVerifyActivity";
    private static final String SETTINGS_APP = "com.android.settings";
    private static final String ACTIVE_BOOT_KEY = "personal_settings_skip_warning_boot";

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam loadPackage) {
        install(loadPackage, (resolver, permission) -> {
            if (!"miui_open_debug".equals(permission) && !"miui_barrier_free".equals(permission)) {
                return false;
            }
            int boot = Settings.Global.getInt(resolver, "boot_count", -1);
            return boot >= 0 && Settings.Global.getInt(resolver, ACTIVE_BOOT_KEY, -1) == boot;
        });
    }

    static void install(XC_LoadPackage.LoadPackageParam loadPackage, BiPredicate<ContentResolver, String> enabled) {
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
                                    || !(PERMISSION_FRAGMENT.equals(fragment.getClass().getName())
                                    || MIUI_FRAGMENT.equals(fragment.getClass().getName()))) {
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

        try {
            XposedHelpers.findAndHookMethod(INPUT_ACTIVITY, loadPackage.classLoader, "onCreate",
                    Bundle.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam hook) {
                            Activity activity = (Activity) hook.thisObject;
                            if (hook.hasThrowable() || hook.args[0] != null || !shouldSkip(activity, enabled)) {
                                return;
                            }
                            advanceInputWarning(activity);
                        }
                    });
        } catch (XposedHelpers.ClassNotFoundError | NoSuchMethodError error) {
            XposedBridge.log("PersonalSettings: USB security warning unavailable: " + error);
        }

        try {
            // C0 starts verification as well as creating the progress dialog. Always let it run.
            XposedHelpers.findAndHookMethod(VERIFY_ACTIVITY, loadPackage.classLoader, "C0",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam hook) {
                            Activity activity = (Activity) hook.thisObject;
                            if (!hook.hasThrowable() && shouldSkip(activity, enabled)) {
                                delayInputProgress(activity);
                            }
                        }
                    });
        } catch (XposedHelpers.ClassNotFoundError | NoSuchMethodError error) {
            XposedBridge.log("PersonalSettings: USB progress UI unavailable: " + error);
        }
    }

    private static void delayInputProgress(Activity activity) {
        Dialog progress = (Dialog) XposedHelpers.getObjectField(activity, "e");
        if (progress == null || !progress.isShowing() || progress.getWindow() == null) {
            return;
        }
        // Keep isShowing() true so the verifier can dismiss its dialog during teardown.
        Window window = progress.getWindow();
        WindowManager.LayoutParams params = window.getAttributes();
        float alpha = params.alpha;
        float dim = params.dimAmount;
        if (window.getDecorView().postDelayed(() -> {
            if (!activity.isFinishing() && !activity.isDestroyed() && progress.isShowing()) {
                WindowManager.LayoutParams current = window.getAttributes();
                current.alpha = alpha;
                current.dimAmount = dim;
                window.setAttributes(current);
            }
        }, 400)) {
            params.alpha = 0;
            params.dimAmount = 0;
            window.setAttributes(params);
        }
    }

    private static void advanceInputWarning(Activity activity) {
        try {
            // Some builds already launch verification without inflating the three-step view.
            Object next = XposedHelpers.getObjectField(activity, "e");
            if (!(next instanceof View)) {
                return;
            }
            View button = (View) next;
            // isShown() requires window attachment, which happens after onCreate.
            if (button.getVisibility() != View.VISIBLE || button.getParent() == null
                    || activity.findViewById(button.getId()) != button) {
                return;
            }
            View.OnClickListener pages = (View.OnClickListener) activity;
            for (int step = 1; step <= 3; step++) {
                if (activity.isFinishing() || activity.isDestroyed()
                        || XposedHelpers.getIntField(activity, "f") != step) {
                    return;
                }
                // The last page launches Xiaomi's original verification activity.
                pages.onClick(button);
            }
            // On this Security Center build the result callback only finishes this
            // activity. Finish now so it cannot draw behind the translucent verifier.
            activity.finish();
        } catch (NoSuchFieldError | RuntimeException | XposedHelpers.InvocationTargetError error) {
            XposedBridge.log("PersonalSettings: USB security page unchanged: " + error);
        }
    }

    private static void confirmWarning(Object fragment, Activity activity, BiPredicate<ContentResolver, String> enabled) {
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

    private static boolean shouldSkip(Activity activity, BiPredicate<ContentResolver, String> enabled) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return false;
        }
        try {
            String caller = activity.getCallingPackage();
            if (caller == null) {
                caller = (String) XposedHelpers.callMethod(activity, "getLaunchedFromPackage");
            }
            String permission;
            if (VERIFY_ACTIVITY.equals(activity.getClass().getName())) {
                Intent intent = activity.getIntent();
                if (!SECURITY_CENTER.equals(caller) || intent == null
                        || !intent.getBooleanExtra("is_input", false)
                        || (activity.getCallingActivity() != null
                        && !INPUT_ACTIVITY.equals(activity.getCallingActivity().getClassName()))) {
                    return false;
                }
                return enabled.test(activity.getContentResolver(), "adb_input")
                        && activity.getPackageManager().getPackageInfo(SECURITY_CENTER, 0)
                                .getLongVersionCode() == SUPPORTED_VERSION;
            } else if (INPUT_ACTIVITY.equals(activity.getClass().getName())) {
                permission = "adb_input";
            } else if (INTERCEPT_ACTIVITY.equals(activity.getClass().getName())) {
                Intent intent = activity.getIntent();
                permission = intent == null ? null : intent.getStringExtra("permName");
                if (permission == null || "adb_input".equals(permission)) {
                    return false;
                }
            } else {
                return false;
            }
            boolean internal = SECURITY_CENTER.equals(caller)
                    && ("oaid_close".equals(permission) || "perm_device_manager".equals(permission));
            return (SETTINGS_APP.equals(caller) || internal)
                    && enabled.test(activity.getContentResolver(), permission)
                    && activity.getPackageManager().getPackageInfo(SECURITY_CENTER, 0)
                            .getLongVersionCode() == SUPPORTED_VERSION;
        } catch (PackageManager.NameNotFoundException | RuntimeException | NoSuchMethodError
                | XposedHelpers.InvocationTargetError error) {
            return false;
        }
    }
}
