# PersonalSettings · 手机个性化设置

适用于小米澎湃 OS 的 LSPosed 模块。可调整屏幕共享防护、状态栏时钟、自动息屏时间和系统风险提示。

[下载 v0.10.2 APK](https://github.com/milesmingz/PersonalSettings/releases/download/v0.10.2/PersonalSettings-LSPosed-v0.10.2.apk) · [更新记录](https://github.com/milesmingz/PersonalSettings/releases) · [反馈问题](https://github.com/milesmingz/PersonalSettings/issues)

## 兼容性

| 项目 | 开发与测试环境 |
| --- | --- |
| 设备 | 小米 17 Pro（pandora，25098PN5AC） |
| 系统 | HyperOS 4 国行版 `OS4.0.8.0.XBLCNXM`，Android 17（API 37） |
| Root 与注入环境 | KernelSU、Zygisk Next、LSPosed 2.2.3（7982） |
| 系统界面 | `com.android.systemui` 17.03.260226.r |
| 安全服务 | `com.miui.securitycenter` 13.8.0-261020.0.1（40001380） |

APK 最低安装版本为 Android 9（API 28）。模块依赖小米系统组件的内部实现，其他机型、地区 ROM 和系统版本尚待验证。风险提示功能仅适配安全服务版本号 `40001380`，版本不匹配时对应开关会停用。

## 安装与升级

1. 确认设备已取得 Root 权限，且 LSPosed 正常运行。使用旧版 KernelSU ZIP 的用户请先停用旧模块。
2. 从上方链接下载并安装 APK。已安装相同签名的 LSPosed 版时可直接覆盖升级。
3. 在 **LSPosed → 模块 → 手机个性化设置** 中启用模块，按下表勾选所需作用域。从 v0.5.0 升级时请检查新增的「系统界面」和「系统框架」。
4. 在 Root 管理器中授予「手机个性化设置」超级用户权限，用于保存设置和手动重载。
5. 首次安装、升级或调整作用域后重启手机，再打开模块设置页。

| 作用域 | 包名或标识 | 对应功能 |
| --- | --- | --- |
| 设置 | `com.android.settings` | 屏幕共享防护、扩展自动息屏选项 |
| 安全服务 | `com.miui.securitycenter` | 9 项独立的风险确认开关 |
| 系统界面 | `com.android.systemui` | 双击时钟、USB 调试期间调整自动息屏时间 |
| 系统框架 | `android` | 主用户的 72 小时锁屏密码验证 |

## 使用说明

### 常用功能

- **停用屏幕共享防护**。关闭开发者选项后由模块控制，开发者选项开启时以系统同名设置为准。录屏、投屏或屏幕取词时，通知正文和敏感应用内容可能出现在共享画面中。
- **双击状态栏时间切换秒数**。双击时间显示秒数，再次双击隐藏。熄屏时暂停刷新。v0.10.2 调整了与返回顶部手势的冲突处理，最终效果仍待更多真机验证。

### 锁屏与息屏

| 选项 | 行为 |
| --- | --- |
| 扩展自动息屏时间 | 默认开启。在系统「设置 → 锁屏 → 自动锁屏」（英文界面为 Sleep）中增加 30 分钟和永不。更改后重新进入该页面。 |
| USB 调试时调整自动锁屏时间 | USB 数据连接启用 ADB 后，将系统息屏时间临时调整为 10 分钟、30 分钟或永不。默认选择 30 分钟，拔线或关闭开关后恢复连接前的值。普通充电和无线调试不会单独触发。 |
| 取消每 72 小时的密码验证 | 仅针对主用户的周期验证。重启后仍需输入密码。关闭此项后用密码解锁一次可恢复计时。 |

### 危险提示

每项可独立启用。开启后会跳过对应的小米风险确认，请只启用自己需要的项目。新电脑的 ADB 授权及后续身份验证仍需手动完成。

| 分组 | 可选项目 |
| --- | --- |
| 开发者选项 | USB 调试、USB 调试（安全设置）三步确认 |
| 应用权限 | 无障碍服务、通知使用权、安装未知应用、使用情况访问权限、设备管理器 |
| 系统设置 | 关闭系统优化、关闭虚拟身份 ID（OAID） |

从旧版升级时，普通 USB 调试和无障碍服务分别继承原合并开关的状态，其余新增提示默认关闭。「安装未知应用」对应安装来源授权，安装器对具体 APK 的风险检测另行处理。

### 模块管理与故障排查

- 隐藏桌面图标后，可从 LSPosed 的模块详情页打开设置并恢复图标。
- 「重载作用域」仅结束设置和安全服务的主进程，下次打开时重新加载。涉及系统框架或系统界面的升级请重启手机。短时间内反复重启系统界面可能触发 LSPosed 安全模式。
- 如需卸载，先关闭 USB 调试时长开关并确认系统息屏时间已恢复。如需恢复屏幕共享防护，请在开发者选项关闭时关闭对应开关，再停用模块、卸载 APK 并重启。
- 反馈问题时请附上机型、系统完整版本、LSPosed 与模块版本、已选作用域、复现步骤和已脱敏的相关日志。

## 源码构建

构建需要 Python 3、JDK 17、Android SDK Platform 35、Build Tools 35.0.0，以及 Xposed API 82 的编译用 JAR（`de.robv.android.xposed:api:82`）。

```sh
python build_warning_hook.py --standalone --android-sdk "path/to/android-sdk" --java-home "path/to/jdk-17" --xposed-api "path/to/api-82.jar"
```

输出文件为 `PersonalSettings-LSPosed-v0.10.2.apk`。首次本地构建会在 `.build/warning-hook.p12` 生成签名密钥。覆盖安装要求 APK 的签名一致，请妥善保存自己的构建密钥。

`lsposed/` 包含独立版界面和设置 Hook。`warning-hook/` 包含与旧版共用的安全服务 Hook。`module/` 和 `build.py` 保留用于构建历史 KernelSU ZIP 版。
