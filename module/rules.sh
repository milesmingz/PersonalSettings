#!/system/bin/sh

preferences_dir=/data/adb/personal_settings
screen_share_disabled_flag=$preferences_dir/screen_share_restore_disabled
screen_share_setting=disable_screen_share_protections_for_apps_and_notifications

module_enabled() {
    [ -f "$module_dir/module.prop" ] &&
        [ ! -e "$module_dir/disable" ] && [ ! -e "$module_dir/remove" ]
}

with_preferences_lock() (
    umask 077
    mkdir -p "$preferences_dir" || exit 1
    exec 9>"$preferences_dir/lock" || exit 1
    "$busybox" flock -x 9 || exit 1
    "$@"
)

screen_share_value() {
    local developer_options
    developer_options=$(/system/bin/settings get global development_settings_enabled) || return 1
    case "$developer_options" in
        0|null) /system/bin/settings get global "$screen_share_setting" ;;
        1) printf 'managed-by-developer-options\n' ;;
        *) return 1 ;;
    esac
}

set_screen_share_value() {
    local current_value
    current_value=$(screen_share_value) || return 1
    case "$current_value:$1" in
        managed-by-developer-options:*|0:0|null:0|1:1) return 0 ;;
        0:1|null:1|1:0)
            /system/bin/settings put global "$screen_share_setting" "$1"
            ;;
        *) return 1 ;;
    esac
}

restore_screen_share_setting() {
    module_enabled && [ ! -e "$screen_share_disabled_flag" ] || return 0
    set_screen_share_value 1
}

apply_global_rules() {
    [ ! -e "$screen_share_disabled_flag" ] || return 0

    local current_value
    current_value=$(screen_share_value) || return 1
    case "$current_value" in
        0|null) with_preferences_lock restore_screen_share_setting ;;
    esac
}
