# B 注释与改动统计口径

统计范围：`28650ba..90915d0`（分支 member-b-richtext），仅 `src/`、`res/`、`app/`，不含 `doc/` 与本机配置（`gradle.properties`、`settings.gradle`、`gradle/gradle-daemon-jvm.properties`）。
`90915d0` 之后的提交只改 `doc/`，下表代码数字不随后续提交变化；若合并 develop 或 rebase，需按 `28650ba..HEAD` 重算。
阅读阶段的分析基线：`81a6602`，与本次统计用途不同。

## 1. 数字来源

- 行数：`git diff --numstat 28650ba HEAD -- src res app`。
- 注释行：`git diff -U0` 中所有以 `+` 开头、去掉前导空白后以 `//`、`/*`、`*` 起始的行，逐行计数。
- 注释块：连续的新增注释行计为一块，中间夹空行即断开。
- 注释位置：按 diff 的 `@@ +新行号` 定位，检查注释块结束后的第一条非空行是否为方法或类声明。

## 2. 改动量

共 16 个文件：**新增 515 行、删除 34 行**。

- 已跟踪文件 12 个：新增 246 行、删除 34 行，其中 Java 10 个文件为新增 218 行、删除 33 行，另含 1 个布局文件（+20/-1）与 `app/build.gradle`（+8/-0）。
- 新增文件 4 个：`RichTextUtils.java` 149 行、`RichTextUtilsTest.java` 102 行、`res/values/rich_text.xml` 与 `res/values-zh-rCN/rich_text.xml` 各 9 行，合计 269 行。

删除的 34 行不是删功能：`NoteEditActivity`（+97/−13）、`NoteEditText`（+38/−6）主要是中文注释替换原英文 Javadoc 与注释化改写；`GTaskASyncTask`（+11/−8）是 `setLatestEventInfo` 旧通知写法换成 `Notification.Builder` 链式写法。

分文件明细（`git diff --numstat 28650ba HEAD -- src res app`）：

| 文件 | 新增 | 删除 |
|---|---|---|
| ui/NoteEditActivity.java | 97 | 13 |
| model/WorkingNote.java | 43 | 1 |
| ui/NoteEditText.java | 38 | 6 |
| res/layout/note_edit.xml | 20 | 1 |
| model/Note.java | 11 | 3 |
| gtask/remote/GTaskASyncTask.java | 11 | 8 |
| app/build.gradle | 8 | 0 |
| ui/DateTimePickerDialog.java | 6 | 2 |
| ui/AlarmAlertActivity.java | 4 | 0 |
| ui/DateTimePicker.java | 4 | 0 |
| data/Notes.java | 3 | 0 |
| ui/AlarmReceiver.java | 1 | 0 |
| 小计（12 个已跟踪文件） | 246 | 34 |

新增文件按物理行计（含注释，不含生成文件）：`tool/RichTextUtils.java` 149 行、`RichTextUtilsTest.java` 102 行、`res/values/rich_text.xml` 9 行、`res/values-zh-rCN/rich_text.xml` 9 行，合计 269 行。全部 16 个文件合计 +515/−34。

## 3. 注释统计

- 新增注释 **135 行、60 块**。其中新增文件 `RichTextUtils.java` 占 13 行、7 块；已跟踪文件为 **122 行、53 块**。
- 测试文件 102 行，注释 0 行，靠方法名自解释。

分文件新增注释行与块数：

| 文件 | 注释行 | 注释块 |
|---|---|---|
| ui/NoteEditText.java | 37 | 12 |
| ui/NoteEditActivity.java | 34 | 18 |
| model/WorkingNote.java | 25 | 12 |
| tool/RichTextUtils.java | 13 | 7 |
| model/Note.java | 11 | 5 |
| ui/AlarmAlertActivity.java | 4 | 1 |
| ui/DateTimePicker.java | 4 | 1 |
| ui/DateTimePickerDialog.java | 4 | 1 |
| data/Notes.java | 1 | 1 |
| gtask/remote/GTaskASyncTask.java | 1 | 1 |
| ui/AlarmReceiver.java | 1 | 1 |

## 4. 口径限制

- “注释行数”不等于“解释到的代码行数”。本表只报注释物理行与注释块数，不折算代码行。
- 数字以提交 `28650ba..90915d0` 为界，不含文档（`doc/`）与本机配置；最终由 A 按合并后实际提交复核。
- 自动生成物不计入：`build/`、APK、测试报告 HTML/XML、lint 报告、`.gradle` 缓存均排除。
- `B-测试结果.xml` 为运行证据，不计入新增测试源码行。
