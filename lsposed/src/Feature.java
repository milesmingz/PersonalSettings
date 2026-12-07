package io.github.milesmingz.personalsettings.warninghook;

import android.content.ContentResolver;
import android.provider.Settings;

enum Feature {
    SHOW_NOTIFICATIONS("personal_settings_show_screen_share_notifications"),
    SKIP_WARNING("personal_settings_skip_xiaomi_warning");

    static final String SCREEN_SHARE_PROTECTION = "disable_screen_share_protections_for_apps_and_notifications";
    private static final String SETTINGS = "/system/bin/settings";
    private final String key;

    Feature(String key) {
        this.key = key;
    }

    boolean isEnabled(ContentResolver resolver) {
        return Settings.Global.getInt(resolver, key, 0) == 1;
    }

    String saveCommand(boolean enabled) {
        String save = SETTINGS + " put global " + key + " " + (enabled ? "1" : "0");
        if (this == SKIP_WARNING) {
            return save;
        }

        // Keep the original developer-options switch in control while its menu is enabled.
        return "previous=$(" + SETTINGS + " get global " + key + ") || exit 1\n"
                + save + " || exit 1\n"
                + "developer=$(" + SETTINGS + " get global development_settings_enabled) || developer=error\n"
                + "case \"$developer\" in\n"
                + "  1) exit 0 ;;\n"
                + "  0|null) " + SETTINGS + " put global " + SCREEN_SHARE_PROTECTION
                + " " + (enabled ? "1" : "0") + " && exit 0 ;;\n"
                + "esac\n"
                + "case \"$previous\" in\n"
                + "  0|1) " + SETTINGS + " put global " + key + " \"$previous\" ;;\n"
                + "  null) " + SETTINGS + " delete global " + key + " >/dev/null ;;\n"
                + "esac\n"
                + "exit 1";
    }
}
