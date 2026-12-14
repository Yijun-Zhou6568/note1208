# B lint 检查记录

日期：2026-12-10。仓库 note1208，分支 member-b-richtext，基线 28650ba。检查对象为当日工作区（含当时未提交的改动，这些改动已于 12-14 提交至该分支），非 develop 干净基线的单独结果。

## 1. 运行方式

```
set JAVA_HOME=D:\APP\Android Studio\jbr
gradlew.bat :app:lintDebug --console=plain
```

环境同测试：Gradle 9.2.1、AGP 9.0.0、compileSdk 36、JDK 21.0.9（Android Studio 自带 JBR）。

## 2. 结果

任务**失败**：lint 发现 error 即中止构建，输出 `BUILD FAILED in 48s`。这不等于编译失败——`assembleDebug` 与 `:app:testDebugUnitTest` 此前已分别通过。

合计 **5 errors / 156 warnings**。

### 5 个 error（全部为原有代码问题，非本次新增功能引入）

| 位置 | 类型 | 说明 |
|---|---|---|
| res/values/strings.xml:39 `file_path` | MissingTranslation | `values-zh` 未提供该字符串的翻译 |
| res/values/strings.xml:40 `file_name_txt_format` | MissingTranslation | 同上 |
| res/values/strings.xml:42 `format_folder_files_count` | MissingTranslation | 同上 |
| res/values/strings.xml:104 `preferences_last_sync_time_format` | MissingTranslation | 同上 |
| app/build.gradle:9 | ExpiredTargetSdkVersion | targetSdk 28 低于 Google Play 要求的 33 |

### 警告分布（按条数排序，前 10）

| 类型 | 条数 | 典型含义 |
|---|---|---|
| RtlHardcoded | 32 | 布局用 left/right 而非 start/end，RTL 语言下错位 |
| ContentDescription | 26 | ImageView 等缺少无障碍描述 |
| NonConstantResourceId | 17 | 在 switch 里用资源 ID，AGP 8 起 ID 非 final |
| TypographyEllipsis | 15 | 建议改用 `…` 而非 `...` |
| UnusedResources | 9 | 未被引用的资源 |
| InflateParams | 6 | `inflate(..., null)` 传空 root |
| StaticFieldLeak | 5 | 静态字段持有 Context/Activity |
| IntentFilterExportedReceiver | 5 | 广播接收器未声明 exported |
| ApplySharedPref | 5 | 用 commit() 而非 apply() |
| UnspecifiedImmutableFlag | 4 | PendingIntent 未声明可变性标志 |

其余为 UseCompoundDrawables、MissingTranslation（警告级 4 条）、PluralsCandidate、ClickableViewAccessibility 等零星项。

## 3. 与 B 本次工作的关系

- 新增 `src/net/micode/notes/tool/RichTextUtils.java`：lint 报告**零命中**。
- 新增 `app/src/test/.../RichTextUtilsTest.java`：零命中。
- 新增 `res/values/rich_text.xml`、`res/values-zh-rCN/rich_text.xml`：未被报 MissingTranslation（中英两套齐全）。
- 改动文件 `NoteEditActivity.java` 命中项均可追溯到原版写法：`ApplySharedPref`（484 行，原版偏好写入）、`InflateParams`（800 行，原版弹窗布局）、`NonConstantResourceId`（552~599 行的菜单 switch，原版结构）。本次新增的富文本按钮回调沿用同一 switch 结构，所以数量含新增分支，但问题类型是原版遗留。
- 改动文件 `GTaskASyncTask.java` 69、72 行 `UnspecifiedImmutableFlag`：本轮把通知改为 `Notification.Builder` 后，两处 `PendingIntent.getActivity(..., 0)` 仍沿用原 flags=0 写法，lint 提示未声明 `FLAG_IMMUTABLE`。属既有写法未改，不是新引入的缺陷，但确实落在本轮改动的代码里，已记录在此。

## 4. 结论与未做

- 结论：**新代码本身没有引入 lint error**；5 个 error 是原版就存在的本地化与 targetSdk 问题。
- 未做：没有修任何 lint 问题，没有生成 `lint-baseline.xml`，没有跑 `lintRelease`，没有统计覆盖率。
- 报告位置：
  - `app/build/reports/lint-results-debug.html`
  - `app/build/reports/lint-results-debug.txt`
  - `app/build/reports/lint-results-debug.xml`
  - 中间文本报告：`app/build/intermediates/lint_intermediate_text_report/debug/lintReportDebug/lint-results-debug.txt`
- `build/` 已被 .gitignore 覆盖，换机器需重跑才能复现。
- 若要在报告里写“lint 通过”，必须先处理上述 5 个 error 或建 baseline；当前只能写“lint 已执行，5 errors / 156 warnings，新增代码零命中”。
