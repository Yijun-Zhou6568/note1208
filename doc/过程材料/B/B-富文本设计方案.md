# B 富文本实现与数据接口

## 1. 目标与范围

原版编辑页只有整篇字号、背景色和清单勾选删除线，没有针对某段文字的样式。本次在编辑页增加粗体、斜体、下划线、删除线四种选区格式，要求：对选中的局部文字生效；可叠加、可单独取消；保存后重开仍能还原；正文保持纯文本，不影响搜索、摘要与分享。

不在本次范围：链接、搜索高亮写入持久化、输入法组合文本的临时样式；清单模式下的区段格式；云端同步传递样式。

## 2. 数据设计

### 2.1 存储位置

复用 `data` 表已有的 `data5` 列，不新增表、不新增列、不升数据库版本。

- 常量：`Notes.TextNote.RICH_TEXT = DataColumns.DATA5`（`data/Notes.java` 第 252 行）。
- 原列定义：`data5 TEXT NOT NULL DEFAULT ''`，默认空串，旧便签取出即空。
- 投影：`WorkingNote` 的查询列已包含 `TextNote.RICH_TEXT`，读取结果按下标 `DATA_RICH_TEXT_COLUMN = 7` 取得。

正文仍写入 `content` 列，保持纯文本；`data5` 只放样式元数据。

### 2.2 元数据格式

```json
{"version":1,"ranges":[[20,24,0],[20,24,1],[20,24,3]]}
```

| 字段 | 含义 |
|---|---|
| `version` | 格式版本，当前固定为 1；不认识的版本按无样式处理 |
| `ranges` | 区间数组，每项为 `[start, end, format]` |
| `start` / `end` | UTF-16 半开区间 `[start, end)`，与 `Spanned` 的 `getSpanStart/End` 一致 |
| `format` | 0 粗体、1 斜体、2 下划线、3 删除线 |

无格式时不写 JSON，直接存空串，与旧便签的默认值一致。同一区间有多种格式时写成多条记录，不合并成位掩码，便于单独取消。

## 3. 交互设计

- 位置：普通模式正文上方常驻一行工具栏（`res/layout/note_edit.xml` 的 `rich_text_toolbar`），四个按钮为 `format_bold`、`format_italic`、`format_underline`、`format_strike`。
- 焦点：按钮 `focusable=false`，点击不抢输入焦点，编辑器选区保持。
- 无选区：`toggle` 返回 false，界面提示「请先选中文字」（`format_select_text`），正文不变。
- 切换语义：整段选区都已有该格式则取消，否则补齐；只有部分覆盖时按“补齐”处理，避免误清没有格式的部分。
- 与浮层的关系：背景色面板、字号面板为浮层，展开时会压住工具栏，操作前需先关闭。

## 4. 关键算法（`tool/RichTextUtils.java`，149 行）

### 4.1 已应用判定 `isApplied`

从选区起点开始，每轮在所有同类 Span 中找能接上的最远终点，逐步推进到选区终点；推不到即判定未完全覆盖。返回 false 时点击执行“补齐”，返回 true 时执行“清除”。

### 4.2 切换与拆分 `toggle`

1. 先按 4.1 判定本次是加还是减。
2. 遍历与选区相交的 Span，只处理同格式的；移除原 Span 后按 `[spanStart, min(选区起, spanEnd))` 与 `[max(选区止, spanStart), spanEnd]` 两段把格式补回，保证选区外不变。
3. 粗体与斜体共用 `StyleSpan(BOLD_ITALIC)` 时，移除前判断是否还带另一种样式，先以另一种样式重建，再补两侧，避免取消粗体把斜体一起丢掉。
4. 需要加格式时对选区整体 `setSpan`，标记为 `SPAN_EXCLUSIVE_EXCLUSIVE`。

### 4.3 序列化 `serialize`

按 format 0 到 3 逐个扫描：用 `nextSpanTransition` 把正文切成等样式段，对每段调用 `isApplied`，连续为真的段合并成一条区间。整篇无样式返回空串。重复保存不会产生相邻重复记录。

### 4.4 反序列化 `restore`

先以正文构造 `SpannableStringBuilder`，再解析元数据：

- 只接受 `version == 1`；
- 区间项长度不为 3 的跳过；
- `start < 0`、`end <= start`、`end > 正文长度`、`format` 不在 0~3 的跳过；
- 解析异常直接返回纯文本。

任何情况下都不修改正文字符，元数据损坏最多丢样式。

## 5. 保存与读取流程

- 读取：`NoteEditActivity.restoreRichText()` 用 `WorkingNote.getContent()` 与 `getRichText()` 调 `restore`，再把搜索命中的 `BackgroundColorSpan` 叠加到同一份文本上，最后 `setText`。
- 保存：`saveNote()` 先调 `getWorkingText()`；普通模式下写入正文的同时执行 `setRichText(serialize(...))`，清单模式只拼 `√/□` 前缀，不写样式。
- 落库：`WorkingNote.setRichText` 走 `Note.setTextData`，会置 `LOCAL_MODIFIED` 与 `MODIFIED_DATE`，因此只改格式、不改文字也会保存。
- 模式切换：带格式的便签切清单模式前弹确认（`format_clear_for_list`）；确认后清空样式并隐藏工具栏，取消则保留格式、模式不变。切回普通模式不恢复旧格式。

## 6. 与既有功能的关系

| 功能 | 影响与处理 |
|---|---|
| 列表摘要 | `note.snippet` 由触发器复制 `content`，正文是纯文本，摘要不会出现 JSON 或标记 |
| 搜索 | 匹配对象仍是正文，无需剥离标记；搜索高亮只在界面叠加，不写入 `data5` |
| 分享、导出、提醒、桌面组件 | 读取 `content`，按纯文本输出，不展示区段格式 |
| 旧便签 | `data5` 为空串，`restore` 直接返回原正文 |
| 云端同步 | 未扩展传递样式，跨设备打开只保留文字 |
| 清单模式 | 不支持区段格式，按第 5 节确认流程处理 |

## 7. 代码结构

| 文件 | 改动内容 |
|---|---|
| `tool/RichTextUtils.java`（新增 149 行） | `isApplied`、`toggle`、`serialize`、`restore`，纯静态方法，不持有界面引用 |
| `ui/NoteEditActivity.java` | 按钮绑定与提示、`restoreRichText`、`getWorkingText` 中序列化、清单模式确认、保存 |
| `ui/NoteEditText.java` | 与工具栏共存所需的焦点与触摸处理 |
| `model/WorkingNote.java` | 读取 `data5`、`setRichText`/`getRichText`、投影下标 |
| `model/Note.java`、`data/Notes.java` | `RICH_TEXT` 常量、文本数据 diff 与落库 |
| `res/layout/note_edit.xml` | `rich_text_toolbar` 与四个按钮 |
| `res/values/rich_text.xml`、`values-zh-rCN/rich_text.xml` | 按钮文案与两条提示（各 9 行） |
| `app/src/test/java/.../RichTextUtilsTest.java`（新增 102 行） | 10 个单元测试，覆盖增删、拆分、混合选区、往返、越界与旧数据 |

## 8. 与 A 的数据层核对

依据 A 的 `数据存储阅读笔记.md`：

1. `data5` 无人占用。A 的标签方案是 `note` 表加 `tag_id`（0 表示无标签）并新建 `tag` 表，数据库版本由 4 升到 5，全部落在 `note`/`tag` 表，不碰 `data` 表的额外列，与本方案不冲突。
2. `note.snippet` 由触发器直接复制 `data.content` 且不截断，这正是“正文纯文本、样式只存区间”的主要理由。
3. A 要求标签入口与富文本工具栏错开：工具栏固定在正文上方，标签入口放标题栏或菜单一侧。

仍待 A 确认的只有一项：`data5` 是否为小组最终约定。若改到 `data` 的其他列，只需调整 `Notes.TextNote.RICH_TEXT` 常量与 `WorkingNote` 的投影，序列化格式不变。

## 9. 限制与未覆盖

- 清单模式下不支持区段格式，切换会清空普通模式下的样式，不做两模式无损转换。
- 只处理四种格式，不持久化链接、搜索高亮、输入法组合文本的临时样式。
- 编辑过程中样式随文字移动依赖 `Editable` 的 Span 行为，已由单元测试覆盖插入与删除两种情形，设备端未逐字复核。
- 云端同步、桌面组件、分享不传递样式。

## 10. 验证

- 单元测试：10 项，覆盖四格式增删、局部取消保留两侧、混合选区补齐再取消、粗斜组合、非法选区、中文与 emoji 往返、插删后区间移动、高亮不持久化、损坏元数据、非法区间忽略，结果见 `B-测试结果.md`。
- 设备验证：Pixel_2（Android 12）上完成局部加粗、粗斜叠加、单格式取消、三格式共存、列表摘要纯文本、强杀重开还原、`data5` 落库核对，记录见 `B-设备验证记录.md`，截图在 `assets/`。
