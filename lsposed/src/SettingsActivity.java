package io.github.milesmingz.personalsettings.warninghook;

import android.app.Activity;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

public final class SettingsActivity extends Activity {
    private static final Object SAVE_LOCK = new Object();
    private Switch notificationSwitch;
    private Switch warningSwitch;
    private Switch hideIconSwitch;
    private Button reloadButton;
    private TextView warningDescription;
    private TextView status;
    private boolean refreshing;
    private boolean saving;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(24), dp(20), dp(16));
        page.addView(content);
        setContentView(page);
        addSystemBarInsets(page);

        TextView title = addText(content, "手机个性化设置", 24, 0);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);

        notificationSwitch = addFeatureSwitch(content, "屏幕取词时显示通知正文", Feature.SHOW_NOTIFICATIONS);
        addText(content, "关闭开发者选项时自动恢复设定。开启后，其他录屏或共享屏幕也可能捕获通知正文。", 14, 0);

        warningSwitch = addFeatureSwitch(content, "跳过 USB 调试和无障碍的危险弹窗", Feature.SKIP_WARNING);
        warningDescription = addText(content, "", 14, 0);

        hideIconSwitch = addSwitch(content, "隐藏桌面图标");
        hideIconSwitch.setOnCheckedChangeListener((button, hidden) -> {
            if (!refreshing && !saving) {
                setLauncherHidden(hidden);
            }
        });
        addText(content, "隐藏后，从 LSPosed 的模块设置重新打开。", 14, 0);

        reloadButton = new Button(this);
        reloadButton.setText("重载作用域");
        LinearLayout.LayoutParams reloadLayout = new LinearLayout.LayoutParams(-1, -2);
        reloadLayout.topMargin = dp(20);
        content.addView(reloadButton, reloadLayout);
        addText(content, "结束「设置」和「安全服务」的主进程，下次打开时重新加载模块。", 14, 0);
        reloadButton.setOnClickListener(button -> {
            if (!saving) {
                showStatus("正在重载…");
                runRootAction(ScopeProcesses.RELOAD_COMMAND,
                        "重载完成。设置和安全服务下次启动时会重新加载模块。",
                        "重载失败。请确认已授予本应用超级用户权限。");
            }
        });

        status = addText(content, "", 14, 20);
        status.setMinLines(2);
        status.setVisibility(View.INVISIBLE);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshSwitches();
    }

    private void addSystemBarInsets(ScrollView view) {
        if (Build.VERSION.SDK_INT < 30) {
            return;
        }
        getWindow().setDecorFitsSystemWindows(false);
        view.setOnApplyWindowInsetsListener((target, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            target.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller != null) {
            int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            controller.setSystemBarsAppearance(night == Configuration.UI_MODE_NIGHT_YES ? 0 : mask, mask);
        }
    }

    private Switch addSwitch(LinearLayout content, String label) {
        Switch toggle = new Switch(this);
        toggle.setText(label);
        toggle.setTextSize(16);
        toggle.setMinHeight(dp(52));
        toggle.setSwitchPadding(dp(16));
        toggle.setEnabled(false);
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
        layout.topMargin = dp(16);
        content.addView(toggle, layout);
        return toggle;
    }

    private Switch addFeatureSwitch(LinearLayout content, String label, Feature feature) {
        Switch toggle = addSwitch(content, label);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            if (!refreshing && !saving) {
                runRootAction(feature.saveCommand(checked), null,
                        "保存失败。请确认已在 KernelSU 中授予本应用超级用户权限。");
            }
        });
        return toggle;
    }

    private TextView addText(LinearLayout content, String text, int size, int topMargin) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
        layout.topMargin = dp(topMargin);
        content.addView(view, layout);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void refreshSwitches() {
        refreshing = true;
        try {
            refreshLauncherSwitch();
            boolean warningSupported = warningSupported();
            notificationSwitch.setChecked(Feature.SHOW_NOTIFICATIONS.isEnabled(getContentResolver()));
            warningSwitch.setChecked(Feature.SKIP_WARNING.isEnabled(getContentResolver()));
            notificationSwitch.setEnabled(true);
            warningSwitch.setEnabled(warningSupported);
            String description = warningSupported
                    ? "跳过小米的 10 秒确认。电脑的 ADB 授权仍需手动确认。"
                    : "当前安全服务版本尚未适配。";
            if (!description.contentEquals(warningDescription.getText())) {
                warningDescription.setText(description);
            }
        } catch (RuntimeException error) {
            notificationSwitch.setEnabled(false);
            warningSwitch.setEnabled(false);
            showStatus("无法读取模块设置，请重新打开应用。");
        } finally {
            refreshing = false;
        }
    }

    private void refreshLauncherSwitch() {
        try {
            int iconState = getPackageManager().getComponentEnabledSetting(launcherAlias());
            hideIconSwitch.setChecked(iconState != PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                    && iconState != PackageManager.COMPONENT_ENABLED_STATE_ENABLED);
            hideIconSwitch.setEnabled(true);
        } catch (RuntimeException error) {
            hideIconSwitch.setEnabled(false);
            showStatus("无法读取桌面图标设置。");
        }
    }

    private boolean warningSupported() {
        try {
            return getPackageManager().getPackageInfo(WarningHook.SECURITY_CENTER, 0).getLongVersionCode()
                    == WarningHook.SUPPORTED_VERSION;
        } catch (PackageManager.NameNotFoundException error) {
            return false;
        }
    }

    private ComponentName launcherAlias() {
        return new ComponentName(this, getPackageName() + ".Launcher");
    }

    private void setLauncherHidden(boolean hidden) {
        int state = hidden ? PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                : PackageManager.COMPONENT_ENABLED_STATE_DEFAULT;
        try {
            getPackageManager().setComponentEnabledSetting(launcherAlias(), state, PackageManager.DONT_KILL_APP);
            showStatus(hidden ? "图标已隐藏。可从 LSPosed 的模块设置重新打开。" : null);
        } catch (RuntimeException error) {
            showStatus("无法更改桌面图标，请重试。");
            refreshSwitches();
        }
    }

    private void setActionsClickable(boolean clickable) {
        notificationSwitch.setClickable(clickable);
        warningSwitch.setClickable(clickable);
        hideIconSwitch.setClickable(clickable);
        reloadButton.setClickable(clickable);
    }

    private void runRootAction(String command, String onSuccess, String onFailure) {
        saving = true;
        // Block repeated taps without switching the controls to their dimmed visual state.
        setActionsClickable(false);

        new Thread(() -> {
            boolean saved;
            synchronized (SAVE_LOCK) {
                saved = runCommand(command);
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                saving = false;
                setActionsClickable(true);
                showStatus(saved ? onSuccess : onFailure);
                refreshSwitches();
            });
        }, "PersonalSettings-action").start();
    }

    private static boolean runCommand(String command) {
        Process process = null;
        try {
            process = new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
            if (!process.waitFor(8, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return false;
            }
            return process.exitValue() == 0;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return false;
        } catch (IOException error) {
            return false;
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
    }

    private void showStatus(String text) {
        status.setText(text);
        status.setVisibility(text == null ? View.INVISIBLE : View.VISIBLE);
    }
}
