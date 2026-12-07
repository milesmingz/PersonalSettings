#!/system/bin/sh

module_dir=${0%/*}
busybox=/data/adb/ksu/bin/busybox

. "$module_dir/rules.sh" && . "$module_dir/warning-rules.sh" &&
    restore_warning_rule

"$busybox" setsid "$busybox" sh -o standalone "$module_dir/watch-settings.sh" \
    </dev/null >/dev/null 2>&1 &
