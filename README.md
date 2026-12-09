# Reminder

一个自用的 Android 通知管理 App：把手机上的系统通知收进来，自动分类与判断重要度，从文字里抽出截止时间升级成待办，并在到期前提醒。

> 只做「看」和「记」，不会替用户点通知、不会自动回复。

## 下载安装

- 直接下载已编译的安装包：[Reminder-0.3.1.apk](https://github.com/yang2007-rain/Reminder/releases/download/v0.3.1/Reminder-0.3.1.apk)（已用固定密钥签名）
- 全部版本：[Releases](https://github.com/yang2007-rain/Reminder/releases)
- 自己编译：`git clone https://github.com/yang2007-rain/Reminder.git`

安装时系统会提示「未知来源应用」，允许后即可安装。首次打开需要在系统设置里授予「通知使用权」，否则收集不到任何通知。

## 0.3.1 更新

- **归档**：收件箱里把处理完的通知归档，从主列表移走但数据仍在（30 天保留策略不变），胶囊行「归档」可随时翻回来；编辑面板里再点一次即可移出。
- **右上角「管理」**：与「来源 / 设置」并排。点进去进入多选模式——行首出现勾选框、整行点击即选中，右侧换成「全选 / 完成」，底部动作条是「归档 / 删除 N」。
- **批量删除可撤销**：删除先做软删除（`deletedAt`），底部出现「已删除 N 条通知 · 撤销」，5 秒内点撤销即恢复，超时才真正从库里删掉。
- **折叠组整体处理**：多选或删除某一行时自动展开它所在的折叠组，不会留下同会话的残片。
- **管理模式下手动冻结**：分类胶囊与搜索框变灰不可点，避免选到一半切筛选、选择集和列表对不上。
- **数据库 v5**：通知表新增 `archivedAt` / `deletedAt`，显式迁移保留原记录；导出的 JSON 多一个 `archived` 字段。
- 修了一个空视图卡死的坑：归档清空后原来没有胶囊行可以退回收件箱，现在空列表也保留胶囊行。

## 0.3.0 更新

- **分类改为加权打分**：每个词桶有权重（验证码 6、待办/账单/物流 3、营销 2），命中多个词叠加计分，取最高分；补了「作业 / 提交 / 报告 / 答辩 / 期中 / 期末 / 预习 / 复习」等学生场景词，作业类通知不再落到「其他」。
- **会学习的分类**：手动改过某条通知的分类后，App 记下这条规则（同一 App 同一关键词自动生效），下次同类通知直接分对；设置里可一键清空学到的规则。
- **来源 App 管理**：按 App 选择「全部 / 折叠 / 关闭」。聊天类默认折叠，同会话（包名 + 标题）只保留一条并累加 `×N`，正文变了也合并；不想收的 App 直接关掉。
- **通知上的动作**：到期提醒带「完成 / 10 分钟后 / 1 小时后」三个按钮，不用打开 App 就能处理。
- **搜索**：收件箱顶部可搜标题与正文，即时过滤。
- **每日 09:00 汇总**：一条通知列出当天要到期的事，没内容就不发。
- **验证码打码**：验证码类通知入库前把数字保留前两位、其余替换为「＊」，库里不存完整验证码。
- **分类差异化保留**：营销 3 天、验证码 1 天、其余 30 天。
- **桌面小组件**：2×2 小组件显示今天最近的三件事，点一下打开 App。
- **提醒提前量可配置**：全局与「待办/日程」「账单/交易」两类可分别设 5/10/15/30/60 分钟。
- **通知渠道拆分**：到期提醒与每日汇总各自独立通道，可分别关铃声。
- **导出 JSON**：把通知台账与待办存成一份 JSON 文件（`Reminder-yyyyMMdd-HHmm.json`）。
- **工程结构**：905 行的 `MainActivity` 拆成 `ui/Chrome`、`InboxScreen`、`TasksScreen`、`SettingsSheet`、`SourcesSheet`，编排逻辑留在 `MainActivity`。
- **CI**：GitHub Actions 在每次 push 时跑单测与 debug 打包并上传产物。

## 界面

设置面板：全局与分类提前量、每日 09:00 汇总、预览提醒样式、通知渠道、导出 JSON。

![设置面板](docs/settings.png)

## 功能

- **通知采集**：基于 `NotificationListenerService`，实时把通知归一化入库（包名、标题、正文、重要度、时间、可清除的 key）。
- **分类与打分**：本地加权词表（验证码 / 待办日程 / 账单交易 / 物流快递 / 社交 / 营销 / 其他），每类带三档重要度；学到的规则优先于词表。
- **截止时间抽取**：解析「限时 30 分钟」「今天 15 点截止」「明天下午 3 点前」「9月30日前」「下周三」等表达，转成待办并计算倒计时；只有「待办/日程」「账单/交易」两类会生成待办。
- **准点提醒**：`AlarmManager` 精确闹钟 + `WorkManager` 兜底，按分类的提前量提醒；22:00–08:00 静默时段顺延到次日 08:00；开机由 `BootReceiver` 重排。
- **重复消息折叠**：同包名 + 同标题的通知合并成一条，显示 `×N`，并提供「清理重复」一键删除。
- **手动管理**：任意通知 / 待办可编辑标题正文、改分类、改重要度、改截止时间、删除；删除时同步撤销系统通知栏里的那条；完成可撤销。
- **归档与批量操作**：单条归档、多选批量归档 / 删除、删除后 5 秒撤销。
- **保留策略**：按分类差异化保留（见上），进程启动与监听器连接时清理。
- **极简界面**：Compose 手写主题（纸面白 `#FBFBFA` + 墨色 `#1A1A1C`，唯一彩色是警示红 `#B8432C`），无光效、无动态取色。

## 技术栈

| 项 | 版本 / 说明 |
| --- | --- |
| Kotlin | 2.2.10 |
| AGP / Gradle | 9.5.0 / 9.6.0 |
| Compose BOM | 2026.02.01 |
| Room | 2.8.5（KSP 2.2.10-2.0.2，DB v4） |
| Coroutines | 1.10.2 |
| minSdk / targetSdk | 26 / 37 |

## 目录结构

```
app/src/main/java/com/yang/reminder/
├── MainActivity.kt            编排层：收集数据流、面板开关、导出
├── ReminderApp.kt             进程启动时的清理与每日汇总排期
├── classify/NotificationScorer.kt   加权分类、验证码打码、重要度
├── data/                      Room 实体/DAO、规则、来源配置、去重、保留策略、导出
├── reminder/                  闹钟调度、动作接收、开机重排
├── service/NotificationCaptureService.kt  通知监听、折叠、待办抽取
├── time/                      截止时间解析与倒计时文案
├── ui/                        界面（Chrome / InboxScreen / TasksScreen / 设置与来源面板）
└── widget/                    桌面小组件
```

## 构建

```powershell
# 需要 JDK 17（Android Studio 自带 jbr 即可）
$env:JAVA_HOME = "D:\安卓\jbr"
.\gradlew.bat :app:assembleDebug        # 调试包
.\gradlew.bat :app:assembleRelease      # 签名包（需 keystore.properties，见下）
.\gradlew.bat :app:testDebugUnitTest    # 49 个单测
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
- 学到的分类规则只按「App + 关键词」记录，没有做「同一条正文改分类后影响历史记录」的回溯。
- 问候类社交消息（例如「在吗」）仍按社交底分归类，不会自动判断是否该提醒。
