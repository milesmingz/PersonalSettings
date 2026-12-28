package io.github.milesmingz.personalsettings.warninghook;

import android.content.ContentResolver;
import android.provider.Settings;

enum Feature {
    SHOW_NOTIFICATIONS("personal_settings_show_screen_share_notifications"),
    USB_TIMEOUT("personal_settings_usb_timeout"),
    LOCK_TIMEOUT_OPTIONS("personal_settings_lock_timeout_options"),
    MIRROR_SCREEN_OFF("personal_settings_mirror_screen_off"),
    CLOCK_DOUBLE_TAP("personal_settings_clock_double_tap"),
    USB_DEBUG("miui_open_debug", "USB 调试"),
    USB_SECURITY("adb_input", "USB 调试（安全设置）三步确认"),
    ACCESSIBILITY("miui_barrier_free", "无障碍服务"),
    NOTIFICATIONS("perm_notification", "通知使用权"),
    UNKNOWN_SOURCES("perm_install_unknown", "安装未知应用"),
    USAGE("perm_app_statistics", "使用情况访问权限"),
    DEVICE_ADMIN("perm_device_manager", "设备管理器"),
    OPTIMIZATION("miui_close_optimization", "关闭系统优化"),
    OAID("oaid_close", "关闭虚拟身份 ID（OAID）"),
    SKIP_PERIODIC_AUTH("personal_settings_skip_72h_auth");

    static final String SCREEN_SHARE_PROTECTION = "disable_screen_share_protections_for_apps_and_notifications";
    private static final String SETTINGS = "/system/bin/settings";
    final String key;
    final String permission;
    final String label;

    Feature(String key) {
        this.key = key;
        permission = null;
        label = null;
    }

    Feature(String permission, String label) {
        this.key = "personal_settings_skip_" + permission;
        this.permission = permission;
        this.label = label;
    }

    static boolean skipWarning(ContentResolver resolver, String permission) {
        for (Feature feature : values()) {
            if (feature.permission != null && feature.permission.equals(permission)) {
                return feature.isEnabled(resolver);
            }
        }
        return false;
    }

    boolean isEnabled(ContentResolver resolver) {
        int value = Settings.Global.getInt(resolver, key, this == LOCK_TIMEOUT_OPTIONS ? 1 : -1);
        if (value == -1 && (this == USB_DEBUG || this == ACCESSIBILITY)) {
            value = Settings.Global.getInt(resolver, "personal_settings_skip_xiaomi_warning", 0);
        }
        return value == 1;
    }

    String saveCommand(boolean enabled) {
        String save = SETTINGS + " put global " + key + " " + (enabled ? "1" : "0");
        if (this != SHOW_NOTIFICATIONS) {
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
