# Reminder

一个自用的 Android 通知管理 App：把手机上的系统通知收进来，自动分类与判断重要度，从文字里抽出截止时间升级成待办，并在到期前提醒。

> 只做「看」和「记」，不会替用户点通知、不会自动回复。

## 下载安装

- 直接下载已编译的安装包：[Reminder-0.2.0.apk](https://github.com/yang2007-rain/Reminder/releases/download/v0.2.0/Reminder-0.2.0.apk)（7.8 MB，已用固定密钥签名）
- 全部版本：[Releases](https://github.com/yang2007-rain/Reminder/releases)
- 自己编译：`git clone https://github.com/yang2007-rain/Reminder.git`

安装时系统会提示「未知来源应用」，允许后即可安装。首次打开需要在系统设置里授予「通知使用权」，否则收集不到任何通知。

## 功能

- **通知采集**：基于 `NotificationListenerService`，实时把通知归一化入库（包名、标题、正文、重要度、时间、可清除的 key）。
- **分类与打分**：本地规则先行（验证码 / 待办日程 / 账单交易 / 物流快递 / 社交 / 营销 / 其他），每类带三档重要度；邮件、营销类自动降到低优先级。
- **截止时间抽取**：规则解析「限时 30 分钟」「明天下午 3 点前」「9月30日前」「下周三」等表达，转成待办并计算倒计时。
- **准点提醒**：`AlarmManager` 精确闹钟 + `WorkManager` 兜底，提前 30 分钟提醒；22:00–08:00 静默时段顺延到次日 08:00；开机由 `BootReceiver` 重排。
- **重复消息折叠**：同包名 + 同标题 + 同正文的通知合成一条，显示 `×N`，并提供「清理重复」一键删除。
- **手动管理**：任意通知 / 待办可编辑标题正文、改分类、改重要度、改截止时间、删除；删除时同步撤销系统通知栏里的那条。
- **保留策略**：通知与已完成待办本地最多保留 30 天，进程启动时清理。
- **极简界面**：Compose 手写主题（纸面白 `#FBFBFA` + 墨色 `#1A1A1C`，唯一彩色是警示红 `#B8432C`），无光效、无动态取色。

## 技术栈

| 项 | 版本 / 说明 |
| --- | --- |
| Kotlin | 2.2.10 |
| AGP / Gradle | 9.5.0 / 9.6.0 |
| Compose BOM | 2026.02.01 |
| Room | 2.8.5（KSP 2.2.10-2.0.2） |
| Coroutines | 1.10.2 |
| minSdk / targetSdk | 26 / 37 |

## 目录结构

```
app/src/main/java/com/yang/reminder/
├── MainActivity.kt            收件箱 / 待办 / 编辑面板
├── ReminderApp.kt             进程启动时的 30 天清理
├── classify/NotificationScorer.kt   分类 + 重要度打分
├── data/                      Room 实体、DAO、去重分组、编辑与保留策略
├── reminder/                  闹钟调度、到点接收、开机重排
├── service/NotificationCaptureService.kt  通知监听与反向撤销
├── time/                      截止时间解析与倒计时文案
└── ui/                        主题、图标加载、编辑面板组件
```

## 构建

```powershell
# 需要 JDK 17（Android Studio 自带 jbr 即可）
$env:JAVA_HOME = "D:\安卓\jbr"
.\gradlew.bat :app:assembleDebug        # 调试包
.\gradlew.bat :app:assembleRelease      # 签名包（需 keystore.properties，见下）
.\gradlew.bat :app:testDebugUnitTest    # 22 个单测
```

release 签名读取根目录 `keystore.properties`（`storeFile` / `storePassword` / `keyAlias` / `keyPassword`），该文件与 `keystore/` 已在 `.gitignore` 中，不会入库。

> release 目前关闭了 R8（`optimization { enable = false }`）：在 AGP 9 上开启后会出现 `IllegalAccessError: Class kotlin.collections.g ... is inaccessible` 启动崩溃，待后续排查。

## 首次使用需要手动开的权限

1. **通知使用权**：设置 → 通知与控制中心 → 通知使用权 → 勾选 Reminder。
   小米 / HyperOS 上命令行授权后若监听器不生效，需先取消再勾选一次才会真正 bind。
2. **精确闹钟**：`adb shell appops set com.yang.reminder SCHEDULE_EXACT_ALARM allow`（或应用信息页里开「闹钟和提醒」）。
3. **通知权限**：Android 13+ 需在应用信息页手动允许（真机上 `pm grant` 会被系统拒绝）。

## 关于图标

`res/drawable/ic_launcher_foreground.xml` 是纯矢量字标（几何 R + 砖红提醒点），背景为 `@color/ic_launcher_background`，并带 `<monochrome>` 以支持 Android 13 主题图标。各密度 PNG 由 `tools/make-icons.ps1` 生成。

实测 HyperOS 的自适应图标只显示画布中央约 61 单位见方的区域（比原生 72 单位遮罩多裁约 15%），因此字标整体收在中心半径 25 单位的圆内，避免桌面上被切掉边角。

## 已知限制

- LLM 兜底分类（OpenAI 兼容接口 + 本地脱敏）尚未接入，目前纯本地规则。
- 分类关键词表还比较薄，例如「作业 / 提交 / 报告 / 答辩」这类词未覆盖，会落到「其他」。
- 没有规则设置页与行为学习。
