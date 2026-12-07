# 手机个性化设置

这个 KernelSU 模块用于保存个人设置。第一条规则会在开发者选项关闭时，把 `disable_screen_share_protections_for_apps_and_notifications` 恢复为 `1`，使欧路屏幕取词期间可以显示通知正文。开发者选项打开时，规则让你通过系统设置自行决定是否开启共享保护。

这个值对整台手机生效。其他应用录屏或共享屏幕时也可能采集到通知正文。

## 安装与验证

1. 从 [GitHub Releases](https://github.com/milesmingz/PersonalSettings/releases) 下载 `PersonalSettings-v0.1.1.zip`，在 KernelSU 管理器的「模块」页安装，然后重启。已安装旧版时可以直接覆盖升级。
2. 关闭开发者选项总开关。这个操作通常也会关闭 USB 调试，可直接在手机终端查询，无需连接电脑。
3. 运行下面的命令确认返回 `1`，然后重新开启欧路的屏幕取词，用一条新消息查看效果。

```sh
su -c 'settings get global disable_screen_share_protections_for_apps_and_notifications'
```

脚本在开机完成后执行一次，之后持续监听系统设置文件的写入事件。正常情况下，稍等几秒即可查询。每 10 分钟还会执行一次兜底检查，期间保留同一个文件监听进程。如果监听进程异常退出，模块会等待 10 分钟再尝试恢复。模块通过 Android `settings` 命令读写值。

## 恢复共享保护

先在 KernelSU 管理器中禁用或卸载模块并重启，再在手机终端执行下面的命令。Android 会保留已经写入的全局设置值，因此停用模块后需要显式恢复共享保护。

```sh
su -c 'settings put global disable_screen_share_protections_for_apps_and_notifications 0'
```

## 添加个人设置

将新的全局设置规则写成 `module/rules.sh` 中的独立函数，并在 `apply_global_rules` 中调用。写入前先读取当前值，有差异才写，这样规则可以安全地重复执行。只需开机执行一次的设置可以直接放在 `module/boot-completed.sh` 中，安排在启动监听之前。

发布新版本时更新 `module/module.prop` 中的 `version` 和 `versionCode`，然后在此目录运行 `python build.py`。生成的 ZIP 可以直接在 KernelSU 管理器中安装。
