#!/system/bin/sh

restore_screen_share_setting() {
    local developer_options current_value
    local setting=disable_screen_share_protections_for_apps_and_notifications

    developer_options=$(/system/bin/settings get global development_settings_enabled) || return
    case "$developer_options" in
        0|null) ;;
        *) return ;;
    esac

    current_value=$(/system/bin/settings get global "$setting") || return
    case "$current_value" in
        0|null)
            module_enabled && /system/bin/settings put global "$setting" 1
            ;;
    esac
}

apply_global_rules() {
    restore_screen_share_setting
}
