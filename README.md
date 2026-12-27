# LinkPilot（链控）

一个安卓端管理网址默认打开方式的工具，顺带做链接分流。

写这个的起因挺简单：平时在 Chrome 看 GitHub，想直接用浏览器自带翻译，结果一点老被拉进 GitHub 客户端；反过来在 QQ 里点小黑盒帖子链接，又老给我扔去浏览器。系统自带的“默认打开”设置藏得深，装了多个客户端时还会互相抢域名，干脆写个小工具把这两件事放在一起管。

## 功能

- **批量管理默认链接**：扫描手机里所有声明了网页链接的应用，集中开关整个应用或单个域名。多个应用抢同一个域名时会标出来并置顶，点一下就能切换归属。支持本地 JSON 备份和恢复。
- **按规则分流**：自定义某个网址留在浏览器还是跳到指定 App，支持正则改写、短链还原、清理追踪参数，以及 Root 强拉未导出的 Activity。
  - **默认浏览器模式**：把 LinkPilot 设为默认浏览器就能用，不需要重启，也支持通过分享菜单转发。
  - **LSPosed 模式**：内置 Xposed 模块，不用改原来的默认浏览器（比如继续用 Chrome），而且能按“来源应用”分开处理（例如只在 Chrome 里让 GitHub 留在浏览器）。
- **探针与测试**：查看某个应用声明了哪些域名、自定义 `scheme://` 和内部页面，也可以直接贴链接测试规则命中和改写结果。
- **日志与报告**：内置滚动日志和崩溃记录，遇到问题可以一键导出诊断报告（含设备信息、配置摘要和 LSPosed 日志）。

## 使用前提

- Android 12+（`minSdk 31`，在 Android 16 / ColorOS 16 上实测过）
- 批量扫描和修改系统默认链接需要 **Root**（Magisk / KernelSU / SukiSU）或 **Shizuku**
- 使用 LSPosed 模式：在 LSPosed 管理器中启用本模块，勾选 **系统框架（`android`）** 后重启一次手机；之后改规则会自动同步，不用再重启

## 编译

环境需要 JDK 17 和 Android SDK 35：

```bash
./gradlew testDebugUnitTest assembleRelease
```

Windows PowerShell 下也可以直接运行 `.\build_apk.ps1`（如需指定本地 Gradle，先设置 `$env:GRADLE_CMD`），产物输出在 `dist/LinkPilot-v1.0.apk`。
