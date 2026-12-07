#!/system/bin/sh

module_dir=${0%/*}
busybox=/data/adb/ksu/bin/busybox
warning_package=io.github.milesmingz.personalsettings.warninghook

. "$module_dir/rules.sh" || exit 1
. "$module_dir/warning-rules.sh" || exit 1

warning_supported() {
    local security_center
    security_center=$(/system/bin/pm list packages --show-versioncode com.miui.securitycenter) || return 1
    printf '%s\n' "$security_center" | grep -qx 'package:com.miui.securitycenter versionCode:40001380'
}

warning_installed() {
    /system/bin/pm path "$warning_package" | grep -q '^package:'
}

warning_status() {
    if ! warning_supported; then
        printf 'unsupported\n'
    elif ! warning_installed; then
        printf 'missing\n'
    elif [ -f "$warning_flag" ]; then
        printf '1\n'
    else
        printf '0\n'
    fi
}

install_warning_hook() {
    module_enabled && warning_supported || return 1

    local apk="$module_dir/warning-hook.apk"
    local size
    size=$(wc -c <"$apk") || return 1
    /system/bin/pm install -r -S "$size" <"$apk" >/dev/null || return 1
    warning_installed || return 1
    warning_status
}

set_warning_rule() {
    module_enabled && warning_supported && warning_installed || return 1
    case "$1" in
        0)
            set_warning_boot 0 || return 1
            rm -f "$warning_flag"
            ;;
        1)
            : >"$warning_flag" || return 1
            if ! set_warning_boot 1; then
                rm -f "$warning_flag"
                return 1
            fi
            ;;
    esac
}

case "$1:$2" in
    get:) warning_status ;;
    install:) install_warning_hook ;;
    set:0|set:1)
        with_preferences_lock set_warning_rule "$2" && warning_status
        ;;
    *) exit 2 ;;
esac
