# 给 A 的三条对齐事项（B）

2026-12-14，member-b-richtext。以下三条已在设备上实测过，可直接拿去核对合并。

## 1. data5 归 B 用，不改表结构、不升版本

- B 的富文本把样式存进 `data.data5`（`TextNote.RICH_TEXT = DataColumns.DATA5`，原列类型 `TEXT NOT NULL DEFAULT ''`）。
- 存的是纯文本区间 JSON：`{"version":1,"ranges":[[20,24,1],[20,24,2],[20,24,3]]}`，`[start,end,format]` 为 UTF-16 半开区间，format 0/1/2/3 = 粗/斜/下划线/删除线；没有格式就存空串。
- 与你的标签方案不冲突：你的改动在 `note.tag_id` + 新建 `tag` 表 + 版本升到 5，都在 `note`/`tag` 表，没有占用 `data5`。
- 需要你确认一句：data5 是否作为小组最终约定。如果要挪到别的列，我只改 `Notes.TextNote.RICH_TEXT` 常量和 `WorkingNote` 的投影，序列化格式不用动。

## 2. snippet 不会被格式污染，C 的搜索也不用剥离标记

- 你的笔记里写了 `note.snippet` 由触发器直接复制 `data.content`，不截断。所以 B 的做法是：**正文 content 始终是纯文本，样式只存区间**。
- 设备实测（Android 12）：正文 `content='\n\n\n\n\n\n\n\n\nHello Rich Text'`，`data5` 存区间，`note.snippet` 同样是纯文本「Hello Rich Text」，列表摘要没有出现 JSON 或标记。
- 因此 C 搜索正文/摘要不需要额外处理，用户输入 `<b>`、`&`、引号仍然是字面文字。

## 3. 编辑页入口位置错开

- B 的工具栏是正文上方常驻一行四个按钮（`res/layout/note_edit.xml` 里的 `rich_text_toolbar`，48dp 高，按钮 `focusable=false` 不抢输入焦点）。
- 按你的要求，标签入口请放在标题栏/菜单一侧，不要再占正文上方那一行，避免叠在一起。
- 提醒一个演示时的坑：选中文字后系统原生的 Cut/Copy 浮动菜单会盖住屏幕中部，点工具栏第一次可能被弹窗吞掉，需要点第二次。这是系统行为，不是功能 bug。

## 附：B 这边的状态

- 已提交在自己分支：`cb08190`（代码）、`d1c271e`（过程材料）、`b8ed901`（缺陷修复 + 设备验证记录），develop 未合并。
- 顺手修了公共代码里一个真问题：`WorkingNote.saveNote()` 把 `syncNote` 的返回值当失败条件，而首次插入 data 行时它本来就返回 null，导致新便签首次保存被判失败、欢迎便签每次冷启动重复插入。已改为只记日志。这是公共文件，合并时需要你确认是否由你在 develop 正式接管。
- 未做：清单模式切换确认、插删文字后区间跟随的实机复核、搜索页命中带格式正文、标签与手势联调（依赖 develop 合并）。
