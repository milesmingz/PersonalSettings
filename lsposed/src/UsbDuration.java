package io.github.milesmingz.personalsettings.warninghook;

import android.content.ContentResolver;
import android.provider.Settings;

import java.util.concurrent.TimeUnit;

enum UsbDuration {
    TEN(10, "10 分钟"),
    THIRTY(30, "30 分钟"),
    ALWAYS(0, "永不锁屏");

    static final String KEY = "personal_settings_usb_timeout_minutes";
    static final String BACKUP = "personal_settings_usb_original_timeout";
    final int minutes;
    final String label;

    UsbDuration(int minutes, String label) {
        this.minutes = minutes;
        this.label = label;
    }

    static UsbDuration read(ContentResolver resolver) {
        int value = Settings.Global.getInt(resolver, KEY, THIRTY.minutes);
        for (UsbDuration duration : values()) {
            if (duration.minutes == value) {
                return duration;
            }
        }
        return THIRTY;
    }

    String saveCommand() {
        return "/system/bin/settings put global " + KEY + " " + minutes;
    }

    int timeoutMillis() {
        return this == ALWAYS ? Integer.MAX_VALUE : (int) TimeUnit.MINUTES.toMillis(minutes);
    }

    static int effectiveTimeout(ContentResolver resolver) {
        if (Settings.Global.getString(resolver, BACKUP) == null) {
            return 0;
        }
        return Settings.System.getInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT, 0);
    }
}
