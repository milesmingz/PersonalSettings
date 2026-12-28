package io.github.milesmingz.personalsettings.warninghook;

import android.app.Activity;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Toast;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.io.IOException;
import java.util.EnumMap;
import java.util.concurrent.TimeUnit;

public final class SettingsActivity extends Activity {
    private static final Object SAVE_LOCK = new Object();
    private Switch notificationSwitch;
    private final EnumMap<Feature, Switch> warningSwitches = new EnumMap<>(Feature.class);
    private Switch periodicAuthSwitch;
    private Switch usbTimeoutSwitch;
    private Switch timeoutOptionsSwitch;
    private Switch mirrorScreenSwitch;
    private Switch clockGestureSwitch;
    private RadioGroup durationOptions;
    private Switch hideIconSwitch;
    private Button reloadButton;
    private TextView warningDescription;
    private TextView warningCount;
    private Toast feedback;
    private boolean dark;
    private int ink;
    private int muted;
    private int accent;
    private boolean refreshing;
    private boolean saving;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        ink = dark ? 0xffeef4fa : 0xff162635;
        muted = dark ? 0xffaab9c8 : 0xff566879;
        accent = dark ? 0xff69dfca : 0xff00786d;

        ScrollView page = new ScrollView(this);
        page.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(24), dp(16), dp(32));
        page.addView(content);
        setContentView(page);
        addSystemBarInsets(page);
        addHeader(content);

        section(content, "常用功能");
        LinearLayout general = card(content);
        notificationSwitch = addFeatureSwitch(general, Feature.SHOW_NOTIFICATIONS,
                "停用屏幕共享防护", "录屏、投屏或屏幕取词时，通知正文和应用中的敏感内容可能显示在共享画面中。关闭开发者选项后由此开关控制，开启期间以系统同名设置为准。");
        divider(general);
        clockGestureSwitch = addFeatureSwitch(general, Feature.CLOCK_DOUBLE_TAP,
                "双击状态栏时间切换秒数", "双击时间显示秒数，再次双击隐藏。首次使用需在 LSPosed 勾选「系统界面」并重启。");

        section(content, "锁屏与息屏");
        LinearLayout lock = card(content);
        mirrorScreenSwitch = addFeatureSwitch(lock, Feature.MIRROR_SCREEN_OFF,
                "妙享桌面息屏共享（实验）", "共享时短按电源键直接进入小米原生投屏息屏模式，手机保持解锁。再按一次唤醒。要锁屏请先结束共享或关闭此开关。需勾选「系统框架」并重启。");
        divider(lock);
        timeoutOptionsSwitch = addFeatureSwitch(lock, Feature.LOCK_TIMEOUT_OPTIONS,
                "扩展自动息屏时间", "在系统「设置 → 锁屏」中增加 30 分钟和永不。更改后重新进入锁屏设置页生效。");
        divider(lock);
        periodicAuthSwitch = addFeatureSwitch(lock, Feature.SKIP_PERIODIC_AUTH,
                "取消每 72 小时的密码验证", "仅限主用户。首次使用需勾选「系统框架」并重启。重启后仍需密码，关闭后用密码解锁一次可恢复计时。");

        LinearLayout usb = card(content);
        usbTimeoutSwitch = addFeatureSwitch(usb, Feature.USB_TIMEOUT, "USB 调试时调整自动锁屏时间",
                "USB 数据连接启用调试后同步到系统锁屏设置，断开或关闭开关时恢复。需勾选「系统界面」。");
        addDurationOptions(usb);

        LinearLayout warnings = section(content, "危险提示");
        warningCount = text(warnings, "", 13, accent);
        warningDescription = text(content, "", 13, muted);
        warningDescription.setPadding(dp(5), dp(4), dp(5), dp(2));
        warningGroup(content, "开发者选项", Feature.USB_DEBUG, Feature.USB_SECURITY);
        warningGroup(content, "应用权限", Feature.ACCESSIBILITY, Feature.NOTIFICATIONS,
                Feature.UNKNOWN_SOURCES, Feature.USAGE, Feature.DEVICE_ADMIN);
        warningGroup(content, "系统设置", Feature.OPTIMIZATION, Feature.OAID);

        section(content, "模块管理");
        LinearLayout management = card(content);
        hideIconSwitch = addSwitch(management, "隐藏桌面图标", "隐藏后可从 LSPosed 的模块页面打开。");
        hideIconSwitch.setOnCheckedChangeListener((button, hidden) -> {
            if (!refreshing && !saving) {
                setLauncherHidden(hidden);
            }
        });
        divider(management);
        TextView reloadHint = text(management, "结束设置和安全服务主进程，下次打开时加载模块。", 13, muted);
        reloadHint.setPadding(dp(17), dp(14), dp(17), dp(12));
        reloadButton = new Button(this);
        reloadButton.setText("重载作用域");
        reloadButton.setTextSize(15);
        reloadButton.setTextColor(accent);
        reloadButton.setStateListAnimator(null);
        reloadButton.setBackground(new RippleDrawable(ColorStateList.valueOf(0x2200a591),
                rounded(dark ? 0xff173d3b : 0xffdcf5ef, 14), null));
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
        layout.setMargins(dp(14), 0, dp(14), dp(14));
        management.addView(reloadButton, layout);
        reloadButton.setOnClickListener(button -> {
            if (!saving) {
                showStatus("正在重载…");
                runRootAction(ScopeProcesses.RELOAD_COMMAND,
                        "重载完成。设置和安全服务下次启动时会重新加载模块。",
                        "重载失败。请确认已授予本应用超级用户权限。");
            }
        });
    }

    private void addHeader(LinearLayout content) {
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(4), 0, dp(4), 0);
        content.addView(header);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(getApplicationInfo().loadIcon(getPackageManager()));
        header.addView(icon, dp(48), dp(48));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(dp(12), 0, 0, 0);
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        text(titles, "手机个性化设置", 23, ink).setTypeface(Typeface.DEFAULT_BOLD);
        try {
            String version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            text(titles, "PersonalSettings  ·  v" + version, 13, muted);
        } catch (PackageManager.NameNotFoundException ignored) {
            // The title alone is sufficient when package metadata is unavailable.
        }
    }

    private LinearLayout section(LinearLayout parent, String title) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(5), dp(23), dp(5), 0);
        parent.addView(row, -1, -2);
        TextView heading = text(row, title, 18, ink);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setAccessibilityHeading(true);
        heading.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private LinearLayout card(LinearLayout parent) {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(rounded(dark ? 0xff1c2530 : 0xffffffff, 20));
        panel.setClipToOutline(true);
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
        layout.topMargin = dp(10);
        parent.addView(panel, layout);
        return panel;
    }

    private void divider(LinearLayout panel) {
        View line = new View(this);
        line.setBackgroundColor(dark ? 0xff303c48 : 0xffe9eef2);
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1) / 2));
        layout.setMargins(dp(17), 0, dp(17), 0);
        panel.addView(line, layout);
    }

    private void warningGroup(LinearLayout content, String name, Feature... features) {
        LinearLayout panel = card(content);
        TextView heading = text(panel, name, 13, accent);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        heading.setAccessibilityHeading(true);
        heading.setPadding(dp(17), dp(14), dp(17), 0);
        for (Feature feature : features) {
            if (feature != features[0]) {
                divider(panel);
            }
            warningSwitches.put(feature, addFeatureSwitch(panel, feature, feature.label, null));
        }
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

    private void addDurationOptions(LinearLayout panel) {
        durationOptions = new RadioGroup(this);
        durationOptions.setOrientation(LinearLayout.HORIZONTAL);
        durationOptions.setBackground(rounded(dark ? 0xff111b25 : 0xffeff3f6, 15));
        durationOptions.setPadding(dp(3), dp(3), dp(3), dp(3));
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(-1, -2);
        layout.setMargins(dp(14), 0, dp(14), dp(14));
        panel.addView(durationOptions, layout);
        for (UsbDuration duration : UsbDuration.values()) {
            RadioButton choice = new RadioButton(this);
            choice.setId(View.generateViewId());
            choice.setTag(duration);
            choice.setButtonDrawable(null);
            choice.setText(duration.label);
            choice.setTextSize(14);
            choice.setGravity(Gravity.CENTER);
            choice.setMinHeight(dp(48));
            choice.setPadding(dp(2), dp(4), dp(2), dp(4));
            StateListDrawable background = new StateListDrawable();
            background.addState(new int[]{android.R.attr.state_checked}, rounded(0xff00786d, 12));
            background.addState(new int[0], rounded(0x00000000, 12));
            choice.setBackground(background);
            choice.setTextColor(new ColorStateList(new int[][]{
                    {android.R.attr.state_checked}, {}}, new int[]{0xffffffff, muted}));
            durationOptions.addView(choice, new RadioGroup.LayoutParams(0, -2, 1));
        }
        durationOptions.setOnCheckedChangeListener((group, id) -> {
            if (!refreshing && !saving && id != View.NO_ID) {
                UsbDuration selected = (UsbDuration) group.findViewById(id).getTag();
                runRootAction(selected.saveCommand(), null, "保存时间失败，请检查超级用户权限。");
            }
        });
    }

    private Switch addSwitch(LinearLayout panel, String label, String description) {
        Switch toggle = new Switch(this);
        toggle.setTextSize(16);
        toggle.setTextColor(ink);
        toggle.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        toggle.setMinHeight(dp(54));
        toggle.setSwitchPadding(dp(12));
        toggle.setPadding(dp(17), dp(13), dp(17), dp(13));
        toggle.setBackground(new RippleDrawable(ColorStateList.valueOf(0x1800a591), null,
                rounded(0xffffffff, 0)));
        toggle.setShowText(false);
        toggle.setSplitTrack(false);
        toggle.setThumbTintList(null);
        toggle.setTrackTintList(null);
        GradientDrawable bounds = rounded(0x00000000, 0);
        bounds.setSize(dp(26), dp(26));
        LayerDrawable thumb = new LayerDrawable(new Drawable[]{bounds, rounded(0xffffffff, 10)});
        thumb.setLayerSize(1, dp(20), dp(20));
        thumb.setLayerGravity(1, Gravity.CENTER);
        toggle.setThumbDrawable(thumb);
        StateListDrawable tracks = new StateListDrawable();
        tracks.addState(new int[]{android.R.attr.state_checked}, rounded(dark ? 0xff149c8b : 0xff00897b, 16));
        tracks.addState(new int[0], rounded(dark ? 0xff506071 : 0xffc3cdd6, 16));
        toggle.setTrackDrawable(tracks);
        toggle.setSwitchMinWidth(dp(46));
        toggle.setEnabled(false);
        if (description == null) {
            toggle.setText(label);
        } else {
            SpannableString lines = new SpannableString(label + "\n" + description);
            int start = label.length() + 1;
            lines.setSpan(new RelativeSizeSpan(0.82f), start, lines.length(), 0);
            lines.setSpan(new ForegroundColorSpan(muted), start, lines.length(), 0);
            toggle.setText(lines);
            toggle.setLineSpacing(dp(2), 1);
        }
        panel.addView(toggle, -1, -2);
        return toggle;
    }

    private Switch addFeatureSwitch(LinearLayout panel, Feature feature, String label, String description) {
        Switch toggle = addSwitch(panel, label, description);
        toggle.setOnCheckedChangeListener((button, checked) -> {
            if (!refreshing && !saving) {
                runRootAction(feature.saveCommand(checked), null,
                        "保存失败。请确认已在 KernelSU 中授予本应用超级用户权限。");
            }
        });
        return toggle;
    }

    private TextView text(LinearLayout content, String text, int size, int color) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        content.addView(view, -2, -2);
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
            timeoutOptionsSwitch.setChecked(Feature.LOCK_TIMEOUT_OPTIONS.isEnabled(getContentResolver()));
            mirrorScreenSwitch.setChecked(Feature.MIRROR_SCREEN_OFF.isEnabled(getContentResolver()));
            clockGestureSwitch.setChecked(Feature.CLOCK_DOUBLE_TAP.isEnabled(getContentResolver()));
            timeoutOptionsSwitch.setEnabled(true);
            mirrorScreenSwitch.setEnabled(true);
            clockGestureSwitch.setEnabled(true);
            warningSwitches.forEach((feature, toggle) -> {
                toggle.setChecked(feature.isEnabled(getContentResolver()));
                toggle.setEnabled(warningSupported);
                toggle.setAlpha(warningSupported ? 1f : 0.5f);
            });
            periodicAuthSwitch.setChecked(Feature.SKIP_PERIODIC_AUTH.isEnabled(getContentResolver()));
            usbTimeoutSwitch.setChecked(Feature.USB_TIMEOUT.isEnabled(getContentResolver()));
            usbTimeoutSwitch.setEnabled(true);
            View selected = durationOptions.findViewWithTag(UsbDuration.read(getContentResolver()));
            durationOptions.check(selected.getId());
            durationOptions.setVisibility(usbTimeoutSwitch.isChecked() ? View.VISIBLE : View.GONE);
            periodicAuthSwitch.setEnabled(true);
            notificationSwitch.setEnabled(true);
            int count = 0;
            for (Switch toggle : warningSwitches.values()) {
                if (toggle.isChecked()) {
                    count++;
                }
            }
            String summary = warningSupported ? "已开启 " + count + " / " + warningSwitches.size() : "暂不可用";
            if (!summary.contentEquals(warningCount.getText())) {
                warningCount.setText(summary);
            }
            String description = warningSupported
                    ? "开启后跳过对应的风险确认。身份验证和新电脑的 ADB 授权仍需手动完成。"
                    : "当前安全服务版本尚未适配。";
            if (!description.contentEquals(warningDescription.getText())) {
                warningDescription.setText(description);
            }
        } catch (RuntimeException error) {
            notificationSwitch.setEnabled(false);
            timeoutOptionsSwitch.setEnabled(false);
            mirrorScreenSwitch.setEnabled(false);
            clockGestureSwitch.setEnabled(false);
            warningSwitches.values().forEach(toggle -> toggle.setEnabled(false));
            periodicAuthSwitch.setEnabled(false);
            usbTimeoutSwitch.setEnabled(false);
            durationOptions.setVisibility(View.GONE);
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
        timeoutOptionsSwitch.setClickable(clickable);
        mirrorScreenSwitch.setClickable(clickable);
        clockGestureSwitch.setClickable(clickable);
        warningSwitches.values().forEach(toggle -> toggle.setClickable(clickable));
        periodicAuthSwitch.setClickable(clickable);
        usbTimeoutSwitch.setClickable(clickable);
        for (int i = 0; i < durationOptions.getChildCount(); i++) {
            durationOptions.getChildAt(i).setClickable(clickable);
        }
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
        if (feedback != null) {
            feedback.cancel();
        }
        if (text != null) {
            feedback = Toast.makeText(this, text, Toast.LENGTH_SHORT);
            feedback.show();
        }
    }
}
