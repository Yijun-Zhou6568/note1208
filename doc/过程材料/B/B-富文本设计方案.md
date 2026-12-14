# B 富文本实现与数据接口

2026-12-10 初稿，基线 28650ba；2026-12-14 补入与 A 的数据层核对结论与设备实测结果。提交在 member-b-richtext（cb08190 代码、d1c271e 材料、b8ed901 缺陷修复与设备验证记录），develop 未合并。

## 实现
普通模式正文上方常驻四按钮：加粗、斜体、下划线、删除线。按钮不抢输入焦点。无选区提示；整个选区已有格式则取消，否则补齐选区。取消保留两侧与其他格式，兼容粗斜组合 Span。Editable 随插删移动区间，保存时重新提取。

## 保存接口（交 A 核对）
正文 content 保持纯文本。TextNote.RICH_TEXT = DataColumns.DATA5 保存 JSON：

    {"version":1,"ranges":[[0,4,0],[1,3,2]]}

每项为 [start,end,format]，UTF-16 半开区间；0/1/2/3 为粗/斜/下划线/删除线。无格式存空串。data5 原有类型为 TEXT NOT NULL DEFAULT ''，不改表结构与版本。

## 与 A 的数据层核对（依据 A 的 `数据存储阅读笔记.md`，2026-12-14 补）

A 在 `origin/member-a-tags` 的笔记里，有三条直接决定本方案能否成立：

1. **data5 无人占用**：A 的标签方案是 `note` 表加 `tag_id`（0 表示无标签）+ 新建 `tag` 表 + 数据库版本升到 5，全部落在 `note`/`tag` 表，不碰 `data` 表的额外列。因此 B 用 data5 存格式区间与 A 的标签改动互不冲突。
2. **`note.snippet` 由数据库触发器直接复制 `data.content`，且不截断**：所以只要正文是纯文本，列表摘要与搜索都不会被格式元数据污染。这正是本方案「正文永远纯文本、样式只存区间」的主要理由。
3. **A 明确要求编辑页的标签入口与 B 的富文本工具栏错开位置**：B 的工具栏固定在正文上方常驻一行（`rich_text_toolbar`），A 的标签入口放到标题栏/菜单一侧，两者不重叠。

仍待 A 一句话确认的：data5 是否为小组最终约定（A 的笔记未反对，但也未写确认文字）。若合并时 A 决定把格式收回 data 的其他列，只需改 `Notes.TextNote.RICH_TEXT` 常量与 `WorkingNote` 的投影，不动序列化格式。

WorkingNote.loadNoteData 读取元数据，setRichText 记录样式变化，纯样式变化也保存。NoteEditActivity.getWorkingText 同步正文和格式，restoreRichText 还原后叠加搜索高亮。只存四格式，不存链接、高亮、输入法标记。损坏 JSON、未知版本退回正文；越界区间忽略。

## 联调与限制
C 可继续搜索正文/摘要，无需剥离标记。用户输入 <b>、&、引号仍是字面文字。分享、提醒、Widget、导出读取纯文本，本期不展示区段格式。旧 Google 同步未扩展传递格式，跨设备样式不在已验证范围。

清单模式不支持区段格式。带格式普通便签切清单先确认；取消保留，确认清除格式并隐藏工具栏；切回普通模式不恢复旧格式。不得写成两模式无损保留。

## 工程入口
- tool/RichTextUtils：toggle、isApplied、serialize、restore。
- ui/NoteEditActivity：按钮、还原、保存、模式确认、搜索高亮字面匹配。
- model/WorkingNote、data/Notes：元数据读写，字段常量；保存时不再据 `syncNote` 返回值判定失败（原版在首次插入 data 行时返回 null，误判会导致新便签首次保存被判失败）。
- res/layout/note_edit.xml 和两份 rich_text.xml：布局、中英文文案。
- app/src/test/java/net/micode/notes/tool/RichTextUtilsTest.java：10 项自动测试。

原草稿的整 Span 删除会误伤选区外格式，标记混入 content 影响字面标签与搜索，交叉标签序列化不能保证正确。以上均已替换。设备选区、保存重开、实际数据库持久化仍需实测，自动测试不代替设备证据。
