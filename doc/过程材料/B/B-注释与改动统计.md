# B 注释与改动统计口径

统计基线：28650ba（分支 member-b-richtext 当前 HEAD）。原始质量分析基线：81a6602，二者用途不同。
统计时间：2026-12-10 15:16。全部为本地未提交改动。

## 1. 数字怎么来的

- 行数：`git diff --numstat`（已跟踪文件），新增文件用 `Get-Content | Measure-Object -Line`。
- 注释行：`git diff -U0` 中所有以 `+` 开头、去掉前导空白后以 `//`、`/*`、`*` 起始的行，逐行计数。
- 注释块：连续的新增注释行算一块（中间夹空行即断开）。
- 注释位置：用 diff 的 `@@ +新行号` 定位，检查注释块结束后的第一条非空行是否为方法/类声明，统计“紧贴方法或类声明”的块数。

## 2. 改动量

已跟踪文件 14 个：**新增 256 行、删除 37 行**，其中 Java 10 个文件**新增 216 行、删除 33 行**（其余为 3 个构建配置和 1 个布局文件）。

删除的 37 行不是删功能：`NoteEditText` 原英文 Javadoc 换成中文、`NoteEditActivity` 若干行注释化改写、`GTaskASyncTask` 的 `setLatestEventInfo` 三行被 Builder 链式写法替换、`gradle.properties` 的 aapt2 路径改写。

分文件明细见 `B-工作区差异统计.txt`。

新增（未跟踪）文件：
| 文件 | 物理行 |
|---|---|
| src/net/micode/notes/tool/RichTextUtils.java | 149 |
| app/src/test/java/net/micode/notes/tool/RichTextUtilsTest.java | 102 |
| res/values/rich_text.xml | 9 |
| res/values-zh-rCN/rich_text.xml | 9 |

## 3. 注释统计

- 新增注释**物理行 120 行**（全部在已跟踪的 Java 文件里）。
- 新增注释块 **52 块**，其中 **46 块紧贴方法或类声明**，另外 6 块是字段说明、行内说明或版权/命名空间说明。
- 新增的 `RichTextUtils.java` 另含注释 13 行、4 个带注释的方法（该文件不计入上面 120 行，因为它是新文件而非 diff 改动）。
- 测试文件 102 行，注释 0 行，靠方法名自解释。

分文件新增注释行：NoteEditActivity 34、NoteEditText 37、WorkingNote 23、Note 11、DateTimePicker 4、DateTimePickerDialog 4、AlarmAlertActivity 4、Notes 1、GTaskASyncTask 1、AlarmReceiver 1。

## 4. 口径限制（写报告时必须带上）

- “注释行数”不等于“解释到的代码行数”。本表只报注释物理行与注释块数，解释范围按“方法/类声明”计 46 处，不折算成代码行。
- 上面的数字包含本轮之前就存在的本地改动（构建配置、部分注释），不代表 B 独立新增的全部贡献，最终由 A 按实际提交拆分统计。
- 自动生成物不计入：`build/`、APK、测试报告 HTML/XML、lint 报告、`.gradle` 缓存均排除。
- `B-测试结果.xml` 是运行证据，不计入新增测试源码行。