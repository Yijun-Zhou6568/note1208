# B 富文本实现与数据接口

2026-12-10，member-b-richtext，基线 28650ba。本地未提交、未推送。

## 实现
普通模式正文上方常驻四按钮：加粗、斜体、下划线、删除线。按钮不抢输入焦点。无选区提示；整个选区已有格式则取消，否则补齐选区。取消保留两侧与其他格式，兼容粗斜组合 Span。Editable 随插删移动区间，保存时重新提取。

## 保存接口（交 A 核对）
正文 content 保持纯文本。TextNote.RICH_TEXT = DataColumns.DATA5 保存 JSON：

    {"version":1,"ranges":[[0,4,0],[1,3,2]]}

每项为 [start,end,format]，UTF-16 半开区间；0/1/2/3 为粗/斜/下划线/删除线。无格式存空串。data5 原有类型为 TEXT NOT NULL DEFAULT ''，当前未发现占用，不改表结构与版本。此为 B 本地字段分配，尚未与 A 达成小组约定，合并前必须由 A 核对；有冲突则统一调整常量和投影。

WorkingNote.loadNoteData 读取元数据，setRichText 记录样式变化，纯样式变化也保存。NoteEditActivity.getWorkingText 同步正文和格式，restoreRichText 还原后叠加搜索高亮。只存四格式，不存链接、高亮、输入法标记。损坏 JSON、未知版本退回正文；越界区间忽略。

## 联调与限制
C 可继续搜索正文/摘要，无需剥离标记。用户输入 <b>、&、引号仍是字面文字。分享、提醒、Widget、导出读取纯文本，本期不展示区段格式。旧 Google 同步未扩展传递格式，跨设备样式不在已验证范围。

清单模式不支持区段格式。带格式普通便签切清单先确认；取消保留，确认清除格式并隐藏工具栏；切回普通模式不恢复旧格式。不得写成两模式无损保留。

## 工程入口
- tool/RichTextUtils：toggle、isApplied、serialize、restore。
- ui/NoteEditActivity：按钮、还原、保存、模式确认、搜索高亮字面匹配。
- model/WorkingNote、data/Notes：元数据读写，保存返回值检查，字段常量。
- res/layout/note_edit.xml 和两份 rich_text.xml：布局、中英文文案。
- app/src/test/java/net/micode/notes/tool/RichTextUtilsTest.java：10 项自动测试。

原草稿的整 Span 删除会误伤选区外格式，标记混入 content 影响字面标签与搜索，交叉标签序列化不能保证正确。以上均已替换。设备选区、保存重开、实际数据库持久化仍需实测，自动测试不代替设备证据。
