# B 大模型使用记录

> 分支：member-b-richtext，origin 已推送至 `90915d0`，后续整理提交留在本地。
>
> 范围：只记录**涉及代码**的提问与结论，按富文本功能的实现顺序排列；结论均以当前代码为准（`RichTextUtils.java`、`NoteEditActivity.java`、`Notes.java`、`WorkingNote.java` 等），运行效果以模拟器与单测结果为据。

## 1. 工具与环境

- 使用工具：豆包（对话提问 + 本地命令协助）。
- 使用方式：先按功能拆成可验证的小问题，拿到方案后对照源码复核，再落到代码；未采纳的方案单独记入第 3 节。
- 复核手段：源码逐行对照、`RichTextUtilsTest` 单元测试（10 个用例）、模拟器 Pixel_2（Android 12）设备验证。

## 2. 代码问题与结论

| 序号 | 提问（代码层面） | 给出的结论 | 结论落地处与复核 |
| --- | --- | --- | --- |
| 1 | 富文本样式存在哪里：新建样式表、给 `note` 加列，还是复用已有列 | 复用 `data5`：原表 `data5 TEXT NOT NULL DEFAULT ''` 可直接承载字符串，不必改表结构、不必升数据库版本；正文仍为纯文本 | `Notes.TextNote.RICH_TEXT = DataColumns.DATA5`；复核：未改动任何建表语句与版本号，设备上旧便签可正常打开 |
| 2 | 样式用什么形式序列化：直接存 Spannable、存 HTML，还是存区间 | 存区间：正文与样式分离，正文永远是可搜索的纯文本；格式用整数 0/1/2/3 表示粗体、斜体、下划线、删除线，区间按 UTF-16 半开区间 `[start, end)` | 存储格式为 `{"version":1,"ranges":[[start,end,format]]}`；复核：`serialize`/`restore` 往返后 `toString()` 与原文一致 |
| 3 | 选区只覆盖一段样式的中间部分时，切换会破坏左右两侧的其他格式，怎么处理 | 不能整体删掉再整体加；要先拆分跨选区的 Span：移除原 Span 后，把 `[spanStart, min(选区起, spanEnd))` 与 `[max(选区止, spanStart), spanEnd]` 两段按原格式补回 | `RichTextUtils.toggle` 第 83–94 行；复核：粗体只覆盖文本前三个字符时取消中间一段，两侧仍为粗体 |
| 4 | 粗体和斜体共用一个 `StyleSpan(BOLD_ITALIC)` 时，取消粗体会连斜体一起丢 | 拆分时先判断该 Span 是否还带有另一种样式，若有则先以另一种样式重建，再补两侧 | `toggle` 中 `other` 分支（`format == BOLD ? ITALIC : BOLD`）；复核：截图 06「只取消粗体保留斜体」 |
| 5 | 选区里一部分有格式、一部分没有，点一次按钮应该补齐还是清空 | 只有**整段都被覆盖**才判定为已应用并执行清除，否则执行补齐；判定不能只看“有没有交集” | `isApplied` 用覆盖推进法：从选区起点开始，每轮取能接上的同类 Span 最远端，推不到终点即返回 false；复核：混合选区点一次变为全加粗 |
| 6 | 每次输入都序列化写库会不会太重 | 不必；`serialize` 只在保存路径调用一次，输入过程只操作内存中的 Span | `NoteEditActivity` 保存处 `mWorkingNote.setRichText(RichTextUtils.serialize(...))`；复核：编辑过程无写库日志刷屏 |
| 7 | 相邻同类区间会写出多条重复记录，重存后数据不断膨胀 | 按格式逐个扫描，用 `nextSpanTransition` 分段 + `isApplied` 判定，连续为真的段合并成一条；整篇无样式时返回空串，兼容未升级的旧便签 | `serialize` 第 100–123 行；复核：同一内容连续保存三次，`data5` 内容完全一致 |
| 8 | 元数据损坏、版本不认识、区间越界时会不会把正文弄丢 | 一律降级为原正文：只认 `version == 1`，区间长度不为 3 的跳过，起点为负、终点不大于起点或超出正文长度的跳过，解析异常直接返回纯文本 | `restore` 第 126–148 行；复核：单测覆盖空串、坏 JSON、越界区间三种输入，正文均完整 |
| 9 | 点工具栏按钮后编辑器失焦，选区消失，格式加不上去 | 按钮设为不可获取焦点，点击时编辑器选区不被打断；无选区或参数非法时 `toggle` 返回 false 并提示「请先选中文字」 | `note_edit.xml` 中四个按钮 `focusable=false`；`NoteEditActivity` 第 401–415 行，失败分支 `showToast(R.string.format_select_text)`；复核：设备上连续点四个按钮，选区保持 |
| 10 | 恢复渲染时搜索高亮和富文本样式会互相覆盖 | 先用 `restore` 得到带样式的文本，再把搜索命中的 `BackgroundColorSpan` 逐个叠加到同一份文本上，二者作用区间互不影响 | `NoteEditActivity.restoreRichText()` 第 787–796 行；复核：带格式便签在搜索页打开，命中底色与格式同时可见 |
| 11 | 清单模式下每行一个条目，区间格式没有意义，怎么处理冲突 | 进入清单模式前先判断是否存在格式，存在则弹确认框提示格式将被清除，确认后才切换 | `menu_list_mode` 分支（第 575–588 行）与 `R.string.format_clear_for_list`；复核：带格式便签切清单模式会先弹提示 |
| 12 | `compileSdk` 升到 36 后 `Notification.setLatestEventInfo` 编译不过 | 该方法已被移除，改用 `Notification.Builder` 链式设置内容标题、内容文本、小图标与 `PendingIntent` | `GTaskASyncTask.showNotification()`（+11/−8）；复核：`assembleDebug` 通过；该文件属公共代码，是否由 A 在 develop 接管待确认 |
| 13 | `RichTextUtils` 依赖 Android 的 Span 与 JSON 类，本地 JVM 单测怎么跑 | 用 Robolectric：`@RunWith(RobolectricTestRunner.class)` + `@Config(sdk = 28, manifest = Config.NONE)`，只测纯函数，不启动 Activity | `RichTextUtilsTest.java` 10 个 `@Test`；复核：`:app:testDebugUnitTest` 通过，`tests=10 failures=0 errors=0`，耗时 6.891s |
| 14 | `saveNote()` 是否应把 `syncNote()` 的返回值当作保存失败条件 | 原版不检查返回值；`pushIntoContentResolver` 首次插入 data 行时固定返回 `null`（数据已写入），若据此判失败，新便签首次保存会被误判、欢迎便签每次冷启动重复插入 | 改为只记 `Log.w`，不据返回值判失败；复核：修复后连续两次冷启动，数据库中欢迎便签仅 1 条 |

## 3. 未采纳的方案

| 方案 | 不采纳的原因 |
| --- | --- |
| 新建 `note_style` 表或给 `note` 加列 | 需改表结构并升数据库版本，与 A 在做的 `tag` 表升版冲突，联调成本高于收益 |
| 把样式序列化为 HTML 存正文 | 正文不再是纯文本，搜索、摘要、清单前缀解析三处都要改，回归面过大 |
| 选区内有交集即视为“已应用”，点击整体清除 | 混合选区点一次会把没有格式的部分也“清”一遍，用户预期是补齐 |
| 每次 `TextWatcher` 回调都写 `data5` | 输入过程中反复序列化与写库，且 `data5` 为空串时无意义，收益为零 |
| 用 `SpannableString` 直接覆盖 `setText` | 会丢失光标位置与撤销栈，改用 `SpannableStringBuilder` 承载并逐区间 `setSpan` |

## 4. 汇总时需核对

- 本记录与主报告「大模型辅助开发」章节的口径一致（工具名称、条目数量、采纳与未采纳的分类）。
- 第 12 条涉及公共文件，若 A 在 develop 另做实现，此处需改写归属。
