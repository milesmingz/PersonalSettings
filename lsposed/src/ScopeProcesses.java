package io.github.milesmingz.personalsettings.warninghook;

final class ScopeProcesses {
    static final String RELOAD_COMMAND = "failed=0\n"
            + "for target in com.android.settings com.miui.securitycenter; do\n"
            + "  for pid in $(/system/bin/pidof \"$target\"); do\n"
            + "    if [ -r \"/proc/$pid/cmdline\" ]; then\n"
            + "      name=$(/system/bin/tr '\\000' '\\n' <\"/proc/$pid/cmdline\" | /system/bin/head -n 1)\n"
            + "      if [ \"$name\" = \"$target\" ]; then\n"
            + "        kill -TERM \"$pid\" 2>/dev/null || [ ! -d \"/proc/$pid\" ] || failed=1\n"
            + "      fi\n"
            + "    fi\n"
            + "  done\n"
            + "done\n"
            + "exit \"$failed\"";

    private ScopeProcesses() {
    }
}
