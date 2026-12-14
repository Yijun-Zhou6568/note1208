# B 与 A 的数据层对齐事项（汇报）

2026-12-14，分支 member-b-richtext。本文档已于当日发送给 A，截至当日未收到书面回复。

## 1. data5 由富文本占用，不改表结构、不升库版本

- 富文本样式存入 `data.data5`（`TextNote.RICH_TEXT = DataColumns.DATA5`，原列类型 `TEXT NOT NULL DEFAULT ''`）。
- 存储内容为纯文本区间 JSON：`{"version":1,"ranges":[[20,24,1],[20,24,2],[20,24,3]]}`，`[start,end,format]` 为 UTF-16 半开区间，format 0/1/2/3 依次为粗体、斜体、下划线、删除线；无格式时存空串。
- 与 A 的标签方案不冲突：按 A 笔记第 6 节的初步方案（标注尚未实现），改动集中在 `note.tag_id`、新建 `tag` 表、数据库版本由 4 升到 5，均在 `note`/`tag` 表，未占用 `data5`。
- 待 A 确认：data5 是否作为小组最终约定。若改列，只需调整 `Notes.TextNote.RICH_TEXT` 常量与 `WorkingNote` 的投影，序列化格式不变。

## 2. snippet 与搜索结果不含格式标记

- A 的阅读笔记记录：`note.snippet` 由触发器直接复制 `data.content`，不截断。富文本据此采用「正文 content 始终为纯文本，样式只存区间」的做法。
- 设备实测（Android 12）：正文 `content='\n\n\n\n\n\n\n\n\nHello Rich Text'`，`data5` 存区间，`note.snippet` 同样为纯文本「Hello Rich Text」，列表摘要未出现 JSON 或标记。
- 结论：C 的搜索无需剥离标记，正文与摘要按字面匹配即可；用户输入 `<b>`、`&`、引号仍按字面文字处理。

## 3. 编辑页入口位置需错开

- 富文本工具栏位于正文上方常驻一行，四个按钮（`res/layout/note_edit.xml` 的 `rich_text_toolbar`，48dp 高，按钮 `focusable=false`，不抢输入焦点）。
- 按 A 此前提出的要求，标签入口应置于标题栏或菜单一侧，不再占用正文上方同一行，避免两者重叠。
- 演示注意：选中文字后系统原生 Cut/Copy 浮动菜单出现在屏幕中部，点工具栏首次点击可能被弹窗消费，需再点一次。此为系统行为，非功能缺陷。

## 附：B 侧当前状态

- 已提交至 `member-b-richtext`：`cb08190`（代码）、`d1c271e`（过程材料）、`b8ed901` 及其后 5 个提交（缺陷修复、设备验证记录、文档回填），develop 未合并。
- 公共代码 `WorkingNote.saveNote()`：本功能的实现曾把 `syncNote` 返回值当失败条件，而 `syncNote` 内部首次插入 data 行的分支（`pushIntoContentResolver`）固定返回 `null`（数据实际已写入），导致新便签首次保存被判失败、欢迎便签每次冷启动重复插入；现改为仅记录日志。该文件为公共文件，改动需 A 确认是否在 develop 正式接管。
- 未完成项：清单模式切换确认、插删文字后区间跟随的实机复核、搜索页命中带格式正文、标签与手势联调（依赖 develop 合并）。
