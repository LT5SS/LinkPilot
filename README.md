# LinkPilot（链控）

Android 12–16（API 31+）全机 **App Links** 总控与双模式静默路由工具，支持 **Root / Shizuku** 双后端与内置 **LSPosed 模块**。

## 核心功能

### 1. 链接总控（App Links 管理）
- 基于 Root（`su`）或 Shizuku 双后端一键扫描、修改全机应用的 App Links（`pm get-app-links`）
- 支持应用级总开关与域名级独立开关，持久化扫描缓存避免反复等待
- **冲突检测与一键接管**：自动置顶并高亮多应用声明的冲突域名，直接展示冲突应用名称与当前归属方，支持一键切换归属
- 支持本地 JSON 备份与恢复

### 2. 静默路由（双引擎）
- **模式 A：静默默认浏览器 + 分享菜单** — 将 LinkPilot 设为默认浏览器即可立即分流，无需重启，同时提供系统分享菜单直达入口
- **模式 B：内置 LSPosed 模块** — Hook `system_server` 中的 `ActivityStarter.execute()`，保留你原来的默认浏览器（如 Chrome）不变，并支持按**来源应用**精细分流（例如：仅在 Chrome 内点 GitHub 链接时留在浏览器方便翻译，在 QQ 等其他应用内点链接时直达目标 App）
- **规则管线**：支持域名通配、正则 URL 重写（`$1` / `{url}`）、短链自动还原、追踪参数清理、Root `am start` 强启非导出 Activity

### 3. 探针与测试
- 扫描目标应用声明的 HTTP/HTTPS Host、自定义 `scheme://`、`ACTION_SEND` 及导出/非导出 Activity
- 内置 URL 管线测试沙盒，可提前验证规则命中与重写结果

### 4. 诊断日志与错误报告
- 内置滚动日志与未捕获异常崩溃记录
- 一键导出包含设备信息、配置摘要、LSPosed 模块日志与 `logcat` 的诊断报告

## 环境要求与快速上手

- **系统版本**：Android 12 及以上（`minSdk = 31`，`targetSdk = 35`，已适配 Android 16 / ColorOS 16）
- **链接总控**：需要 **Root（如 Magisk / KernelSU / SukiSU）** 或 **Shizuku** 授权
- **静默路由 - 模式 A**：在应用内配置规则后，将系统默认浏览器切换为 LinkPilot 即可生效
- **静默路由 - 模式 B（LSPosed）**：
  1. 在 LSPosed 管理器中启用 LinkPilot 模块
  2. 勾选作用域：**系统框架（`android`）**
  3. 重启手机一次以加载系统框架 Hook
  4. 规则更新会通过 `XSharedPreferences` 及 Root 同步配置镜像实时生效

## 构建方式

确保已配置 `JAVA_HOME`（JDK 17）与 `ANDROID_HOME`（Android SDK 35）：

```bash
./gradlew testDebugUnitTest assembleRelease
```

在 Windows PowerShell 下也可直接运行：

```powershell
# 可选：指定自定义 Gradle 可执行文件，默认使用 .\gradlew.bat
# $env:GRADLE_CMD = "path\to\gradle.bat"
.\build_apk.ps1
```

编译产物位于 `dist/LinkPilot-v1.0.apk`。

## 版本说明

- 当前版本：`1.0`（`versionCode = 100`）
