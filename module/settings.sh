#!/system/bin/sh

module_dir=${0%/*}
busybox=/data/adb/ksu/bin/busybox

. "$module_dir/rules.sh" || exit 1

get_screen_share_rule() {
    if [ -e "$screen_share_disabled_flag" ]; then
        printf '0\n'
    else
        printf '1\n'
    fi
}

set_screen_share_rule() {
    module_enabled || return 1
    set_screen_share_value "$1" || return 1
    case "$1" in
        0) : >"$screen_share_disabled_flag" ;;
        1) rm -f "$screen_share_disabled_flag" ;;
    esac
}

case "$1:$2" in
    get:) get_screen_share_rule ;;
    set:0|set:1)
        with_preferences_lock set_screen_share_rule "$2" && get_screen_share_rule
        ;;
    *) exit 2 ;;
esac
