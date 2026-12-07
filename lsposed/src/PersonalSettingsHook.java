package io.github.milesmingz.personalsettings.warninghook;

import android.content.ContentResolver;
import android.content.Context;
import android.provider.Settings;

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
        if (SETTINGS_PACKAGE.equals(loadPackage.packageName)) {
            hookScreenShareReset(loadPackage.classLoader);
        }
        WarningHook.install(loadPackage, Feature.SKIP_WARNING::isEnabled);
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
