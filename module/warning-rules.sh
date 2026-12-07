#!/system/bin/sh

warning_flag=$preferences_dir/skip_warning_enabled
warning_boot_key=personal_settings_skip_warning_boot

set_warning_boot() {
    if [ "$1" = 0 ]; then
        /system/bin/settings delete global "$warning_boot_key" >/dev/null
        return
    fi

    local boot
    boot=$(/system/bin/settings get global boot_count) || return 1
    case "$boot" in
        ''|*[!0-9]*) return 1 ;;
    esac
    /system/bin/settings put global "$warning_boot_key" "$boot"
}

restore_warning_rule() {
    if module_enabled && [ -f "$warning_flag" ]; then
        with_preferences_lock restore_enabled_warning_rule
    fi
}

restore_enabled_warning_rule() {
    if module_enabled && [ -f "$warning_flag" ]; then
        set_warning_boot 1
    fi
}
