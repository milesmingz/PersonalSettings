#!/system/bin/sh

module_dir=${0%/*}
busybox=/data/adb/ksu/bin/busybox
global_settings_dir=/data/system/users/0
fallback_interval=600

. "$module_dir/rules.sh" || exit 1

module_enabled() {
    [ -f "$module_dir/module.prop" ] &&
        [ ! -e "$module_dir/disable" ] && [ ! -e "$module_dir/remove" ]
}

process_events() {
    local watcher_pid tab events directory filename
    local uptime now next_check=0

    read -r watcher_pid || return
    trap "kill '$watcher_pid' 2>/dev/null || :" EXIT
    trap 'exit 0' HUP INT TERM
    tab=$(printf '\t')

    while module_enabled; do
        read -r uptime _ </proc/uptime || return
        now=${uptime%%.*}
        if [ "$now" -ge "$next_check" ]; then
            apply_global_rules
            next_check=$((now + fallback_interval))
        fi

        if IFS="$tab" read -r -t "$((next_check - now))" events directory filename; then
            if module_enabled && [ "$directory" = "$global_settings_dir" ] &&
                [ "$filename" = settings_global.xml ]; then
                apply_global_rules
            fi
        else
            # BusyBox ash can return the same status for timeout and EOF.
            read -r uptime _ </proc/uptime || return
            [ "${uptime%%.*}" -ge "$next_check" ] || return
        fi
    done
}

watch_global_settings() {
    while module_enabled; do
        # Keep watching the directory when Android replaces the settings file.
        # Send the PID first so the reader can stop its watcher on shutdown.
        "$busybox" sh -o standalone -c 'printf "%s\n" "$$"; exec "$@"' watcher \
            "$busybox" inotifyd - "$global_settings_dir:wy" "$module_dir:ny" |
            process_events

        # Back off only when the event stream exits, for example if inotify fails.
        module_enabled && sleep "$fallback_interval"
    done
}

watch_global_settings
