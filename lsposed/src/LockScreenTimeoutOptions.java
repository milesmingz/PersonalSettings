package io.github.milesmingz.personalsettings.warninghook;

import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.icu.text.MeasureFormat;
import android.icu.util.Measure;
import android.icu.util.MeasureUnit;
import android.os.Process;
import android.os.UserHandle;
import android.provider.Settings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

final class LockScreenTimeoutOptions {
    private static final String ORIGINAL = "personalsettings.originalTimeoutOptions";
    private static final int HALF_HOUR = 30 * 60 * 1000;
    // HyperOS represents its built-in Never entry with the largest signed int.
    private static final int NEVER = Integer.MAX_VALUE;

    static void install(ClassLoader loader) {
        try {
            XposedHelpers.findAndHookMethod("com.android.settings.KeyguardTimeoutDropDownPreference",
                    loader, "disableUnusableTimeouts", new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam hook) {
                            // Settings can reuse the same preference when returning to this page.
                            CharSequence[][] original = (CharSequence[][]) XposedHelpers
                                    .removeAdditionalInstanceField(hook.thisObject, ORIGINAL);
                            if (original != null) {
                                setOptions(hook.thisObject, original[0], original[1]);
                            }
                        }

                        @Override
                        protected void afterHookedMethod(MethodHookParam hook) {
                            if (hook.hasThrowable()) {
                                return;
                            }
                            try {
                                extend(hook.thisObject);
                            } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError error) {
                                XposedBridge.log("PersonalSettings: lock screen options unavailable: " + error);
                            }
                        }
                    });
        } catch (XposedHelpers.ClassNotFoundError | NoSuchMethodError error) {
            XposedBridge.log("PersonalSettings: lock screen preference unavailable: " + error);
        }
    }

    private static void extend(Object preference) {
        if ((boolean) XposedHelpers.callMethod(preference, "isDisabledByAdmin")
                || !(boolean) XposedHelpers.callMethod(preference, "isEnabled")) {
            return;
        }
        Context context = (Context) XposedHelpers.callMethod(preference, "getContext");
        boolean expanded = Feature.LOCK_TIMEOUT_OPTIONS.isEnabled(context.getContentResolver());
        int temporary = Process.myUserHandle().equals(UserHandle.getUserHandleForUid(0))
                ? UsbDuration.effectiveTimeout(context.getContentResolver()) : 0;
        if (!expanded && temporary == 0) {
            return;
        }
        DevicePolicyManager policy = context.getSystemService(DevicePolicyManager.class);
        if (policy == null) {
            return;
        }
        long limit = policy.getMaximumTimeToLock(null);
        CharSequence[] entries = (CharSequence[]) XposedHelpers.callMethod(preference, "getEntries");
        CharSequence[] values = (CharSequence[]) XposedHelpers.callMethod(preference, "getEntryValues");
        if (values == null || entries == null || values.length == 0 || values.length != entries.length) {
            return;
        }
        ArrayList<CharSequence> labels = new ArrayList<>(Arrays.asList(entries));
        ArrayList<CharSequence> times = new ArrayList<>(Arrays.asList(values));
        Locale locale = context.getResources().getConfiguration().getLocales().get(0);
        if ((expanded || temporary == HALF_HOUR) && (limit == 0 || limit >= HALF_HOUR)) {
            String halfHour = MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.WIDE)
                    .formatMeasures(new Measure(30, MeasureUnit.MINUTE));
            insert(labels, times, HALF_HOUR, halfHour);
        }
        if ((expanded || temporary == NEVER) && (limit == 0 || limit >= NEVER)) {
            insert(labels, times, NEVER, neverLabel(context, locale));
        }
        String selected = temporary == 0
                ? Settings.System.getString(context.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT)
                : Integer.toString(temporary);
        boolean changed = times.size() != values.length;
        try {
            if (changed) {
                setOptions(preference, labels.toArray(new CharSequence[0]), times.toArray(new CharSequence[0]));
                XposedHelpers.setAdditionalInstanceField(preference, ORIGINAL,
                        new CharSequence[][]{entries, values});
            }
            if ((changed || temporary != 0) && times.contains(selected)) {
                XposedHelpers.callMethod(preference, "setValue", selected);
            }
        } catch (RuntimeException | LinkageError | XposedHelpers.InvocationTargetError error) {
            setOptions(preference, entries, values);
            throw error;
        }
    }

    private static void setOptions(Object preference, CharSequence[] labels, CharSequence[] times) {
        XposedHelpers.callMethod(preference, "setEntries", (Object) labels);
        XposedHelpers.callMethod(preference, "setEntryValues", (Object) times);
    }

    private static void insert(ArrayList<CharSequence> labels, ArrayList<CharSequence> times,
                               int millis, String label) {
        int index = 0;
        while (index < times.size()) {
            long existing = Long.parseLong(times.get(index).toString());
            if (existing == millis) {
                return;
            }
            if (existing > millis) {
                break;
            }
            index++;
        }
        times.add(index, Integer.toString(millis));
        labels.add(index, label);
    }

    private static String neverLabel(Context context, Locale locale) {
        android.content.res.Resources res = context.getResources();
        int entries = res.getIdentifier("screen_timeout_entries", "array", context.getPackageName());
        int values = res.getIdentifier("screen_timeout_values", "array", context.getPackageName());
        if (entries != 0 && values != 0) {
            String[] names = res.getStringArray(entries);
            int index = Arrays.asList(res.getStringArray(values)).indexOf(Integer.toString(NEVER));
            if (index >= 0 && index < names.length) {
                return names[index];
            }
        }
        return "zh".equals(locale.getLanguage()) ? "永不" : "Never";
    }
}
