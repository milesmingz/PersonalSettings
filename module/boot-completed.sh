#!/system/bin/sh

module_dir=${0%/*}
busybox=/data/adb/ksu/bin/busybox
"$busybox" setsid "$busybox" sh -o standalone "$module_dir/watch-settings.sh" \
    </dev/null >/dev/null 2>&1 &
