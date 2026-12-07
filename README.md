# PersonalSettings · 手机个性化设置

PersonalSettings 是面向已 Root 的小米澎湃 OS 设备的 LSPosed 模块。它提供两个独立开关，用于控制屏幕取词期间的通知显示，以及小米 USB 调试和无障碍的危险确认弹窗。设置保存在设备上，取词规则由关闭开发者选项的动作触发，保存和重载命令只在操作时执行。

[下载 v0.5.0 APK](https://github.com/milesmingz/PersonalSettings/releases/download/v0.5.0/PersonalSettings-LSPosed-v0.5.0.apk) · [版本记录](https://github.com/milesmingz/PersonalSettings/releases)

## 兼容性

| 项目 | v0.5.0 真机验证环境 |
| --- | --- |
| 设备 | 小米 17 Pro（`pandora`，型号 `25098PN5AC`） |
| 系统 | HyperOS `OS4.0.8.0.XBLCNXM`，Android 17（API 37） |
| Root | KernelSU `3.3.1-24-g528bafc5` |
| 注入环境 | Zygisk Next `1.5.3 (880-22a1bf5-release)`，LSPosed `2.2.2 (7954)` |
| 小米安全服务 | `com.miui.securitycenter`，版本 `13.8.0-261020.0.1`（`versionCode 40001380`） |

APK 的最低安装版本为 Android 9（API 28）。功能兼容性以上表的实测环境为准，其他机型、地区 ROM、Android 版本及 Root 方案均待验证。

- **取词通知**依赖系统设置中的 `SensitiveContentProtectionPreferenceController.onDeveloperOptionsSwitchDisabled`。系统更新后需要重新验证关闭开发者选项时的行为。
- **跳过危险弹窗**仅在安全服务版本号为 `40001380` 时可用。升级安全服务后，如页面提示版本尚未适配，该开关会停用。

真机验证覆盖了欧路词典取词期间的通知显示、跳过小米弹窗后重新开启 USB 调试、手动重载，以及隐藏图标后从 LSPosed 重新打开。

## 安装与升级

1. 从 Releases 下载并安装 `PersonalSettings-LSPosed-v0.5.0.apk`。已有同签名的 LSPosed 版可以直接覆盖安装。
2. 在 **LSPosed → 模块 → 手机个性化设置** 启用模块，勾选 **设置**（`com.android.settings`）和 **安全服务**（`com.miui.securitycenter`）。
3. 如果曾安装 KernelSU ZIP 版，在 KernelSU 管理器中停用或卸载旧的「手机个性化设置」模块。完成作用域配置后重启手机。
4. 在 KernelSU 管理器的 **超级用户** 页授予「手机个性化设置」权限。应用在保存系统设置和执行手动重载时使用此权限。

## 使用说明

从桌面打开「手机个性化设置」。也可以在 LSPosed 的模块页面点击右下角启动按钮。首次安装时，两个功能开关默认关闭，桌面图标默认显示。

| 选项 | 行为 |
| --- | --- |
| 屏幕取词时显示通知正文 | 开启后，关闭开发者选项时模块会恢复通知显示。开发者选项打开期间，由 Android 的「停用屏幕共享保护」控制。此设置对整台手机生效，其他录屏或屏幕共享应用也可能捕获通知正文。 |
| 跳过 USB 调试和无障碍的危险弹窗 | 处理小米针对普通 USB 调试和无障碍的 10 秒确认，调用安全服务原有的确认逻辑。连接新电脑时，仍需在手机上确认 Android 的 ADB 授权。 |
| 隐藏桌面图标 | 隐藏启动器入口。要恢复图标，从 LSPosed 打开模块设置页，再关闭此开关。 |
| 重载作用域 | 结束「设置」和「安全服务」的主进程。它们下次启动时重新加载模块。 |

测试取词通知时，先开启模块内的取词开关，再关闭开发者选项并重新开启欧路词典的屏幕取词。测试跳过弹窗时，先开启对应开关，再关闭并重新开启普通 USB 调试。

如果要卸载模块并恢复 Android 的屏幕共享保护，请在开发者选项关闭时先关掉取词通知开关，再从 LSPosed 停用模块并卸载 APK。

## 源码构建

构建需要 Python 3、JDK 17、Android SDK Platform 35、Build Tools 35.0.0，以及 Xposed API 82 的编译用 JAR（`de.robv.android.xposed:api:82`）。

```sh
python build_warning_hook.py --standalone --android-sdk "path/to/android-sdk" --java-home "path/to/jdk-17" --xposed-api "path/to/api-82.jar"
```

输出文件为 `PersonalSettings-LSPosed-v0.5.0.apk`。首次本地构建会在 `.build/warning-hook.p12` 生成签名密钥。覆盖安装要求 APK 的签名一致，请妥善保存自己的构建密钥。

`lsposed/` 包含独立版界面和设置 Hook。`warning-hook/` 包含与旧版共用的安全服务 Hook。`module/` 和 `build.py` 保留用于构建历史 KernelSU ZIP 版。
