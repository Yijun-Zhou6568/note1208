# B 阅读笔记：便签编辑页、编辑控件与提醒/日期界面

> 分工：B 负责富文本编辑。本笔记围绕编辑页面、编辑控件、提醒和日期界面相关代码梳理。
> 分支：member-b-richtext；状态：已随过程材料提交。

## 1. 阅读范围：包与类

### ui 包（界面与交互，本次重点）
| 文件 | 职责 |
|---|---|
| `ui/NoteEditActivity.java` | 编辑页主体 Activity，承载输入区、背景色选择、字号选择、清单模式、提醒、分享、桌面快捷方式、删除等全部交互 |
| `ui/NoteEditText.java` | 继承 `EditText` 的自定义输入框，处理触摸定位光标、回车换行、空内容退格删除、链接长按菜单，并通过接口回调 Activity |
| `ui/DateTimePickerDialog.java` | 日期时间选择对话框，包裹 `DateTimePicker`，确定后回调选中的时间戳 |
| `ui/DateTimePicker.java` | 自定义滚轮控件（星期/时/分/上下午四个 NumberPicker），供对话框使用 |
| `ui/AlarmReceiver.java` | 广播接收器，闹钟到点后把广播转成 `AlarmAlertActivity` |
| `ui/AlarmAlertActivity.java` | 提醒响铃弹窗：锁屏/亮屏弹提示、播放闹钟铃声，可跳转回编辑页 |
| `ui/AlarmInitReceiver.java` | 开机重启后重新注册闹钟（提醒链路，本次未细读） |

### model 包（内存数据模型）
| 文件 | 职责 |
|---|---|
| `model/WorkingNote.java` | 正在编辑的便签在内存中的模型：加载/保存便签、维护正文、模式、背景色、提醒时间、桌面组件等，并通过监听接口把变化通知 Activity |
| `model/Note.java` | 单条便签的数据封装，内部类 `NoteData` 区分文本数据和通话数据；只记录改动字段（diff），保存时批量同步到 Provider |

### data 包（配合理解，A 主责）
- `data/Notes.java`：表结构、字段常量、内容 Uri。正文存 `data` 表的 `content` 列；`data1` 存清单模式（`TextNote.MODE`）；`data2~data5` 备用。

### 布局与菜单
- 布局：`res/layout/note_edit.xml`（编辑页）、`note_edit_list_item.xml`（清单模式单行）、`datetime_picker.xml`（日期滚轮）。
- 菜单：`res/menu/note_edit.xml`、`call_note_edit.xml`。

## 2. 每个关键类是干什么的

### NoteEditActivity
- 实现了三个接口：`OnClickListener`（背景/字号按钮）、`NoteSettingChangedListener`（便签设置变化回调）、`OnTextViewChangeListener`（输入框增删行回调）。
- 持有一个 `WorkingNote mWorkingNote`，界面上的所有读写最终都通过它完成。
- 两种编辑模式：
  - 普通模式：直接使用编辑器 `mNoteEditor`（`NoteEditText`，id `note_edit_view`）。
  - 清单模式：隐藏 `mNoteEditor`，用 `mEditTextList`（LinearLayout）动态加载一条条 `note_edit_list_item`，每条带一个复选框和一个 `NoteEditText`。

### NoteEditText
- `mIndex` 记录自己在清单列表中的行号。
- 内部接口 `OnTextViewChangeListener` 三个回调：
  - `onEditTextDelete(index, text)`：本行清空且按退格时，把文本合并到上一行并删除本行。
  - `onEditTextEnter(index, text)`：按回车时，在当前行后插入新行。
  - `onTextChange(index, hasText)`：内容有无变化时，控制复选框显隐。
- `onCreateContextMenu`：选中内容里有电话/网址/邮件链接时，长按弹出对应跳转菜单。

### WorkingNote
- 两个构造入口：`createEmptyNote(...)` 新建空便签；`load(context, id)` 从数据库加载已有便签。
- `loadNote()` 读 notes 表元数据（父文件夹、背景色、组件 id/类型、提醒时间、修改时间）；`loadNoteData()` 读 data 表正文和模式。
- `saveNote()`：先判断 `isWorthSaving()`（已删除、空新便签、无改动都不存）；未入库的先分配新 id；再 `mNote.syncNote(...)` 写库；有桌面组件则回调刷新组件。
- 一组 setter（背景色、模式、提醒时间、正文、组件等）改内存值，并通过 `NoteSettingChangedListener` 通知界面。

### Note / NoteData
- `mNoteDiffValues` 记录 notes 表被改动的元数据字段；`NoteData` 内部区分文本数据 `mTextDataValues` 和通话数据 `mCallDataValues`。
- `syncNote()`：先 update notes 表 diff 字段，再把文本/通话数据 insert 或 update 到 data 表（有 id 更新，无 id 插入），批量走 `applyBatch`。

### 提醒与日期链路
- `DateTimePickerDialog` 内部持有 `Calendar mDate`，滚轮变化时实时更新标题；点确定回调 `OnDateTimeSetListener.OnDateTimeSet(dialog, date)`。
- `AlarmManager` 到点发广播给 `AlarmReceiver`，Receiver 启动 `AlarmAlertActivity`；后者按便签 id 取摘要、弹对话框、循环播放铃声，点“进入”跳回 `NoteEditActivity` 查看该便签。

## 3. 一条便签从打开到保存，经过哪些方法

### 3.1 打开便签（查看已有 / 新建）
1. 列表点击或新建发出 `Intent`，动作分别是 `ACTION_VIEW`（查看）或 `ACTION_INSERT_OR_EDIT`（新建），启动 `NoteEditActivity`。
2. `onCreate` → `initActivityState(intent)`：
   - `ACTION_VIEW`：取 `EXTRA_UID`（从搜索结果进入时取 `SearchManager.EXTRA_DATA_KEY`）；`DataUtils.visibleInNoteDatabase(...)` 校验便签存在，不存在则跳回列表并提示；存在则 `WorkingNote.load(this, noteId)`。
   - `ACTION_INSERT_OR_EDIT`：取文件夹 id、组件 id/类型、背景色；若是通话记录便签，先按号码和通话日期查已有记录，查到则加载，查不到 `createEmptyNote` 后 `convertToCallNote`；否则直接 `createEmptyNote`。
   - `mWorkingNote.setOnSettingStatusChangedListener(this)` 注册回调。
3. `onResume` → `initNoteScreen()`：按保存的字号设文字样式；清单模式 `switchToListMode(...)` 按换行拆成多条；普通模式 `setText(...)` 显示正文（搜索关键词加高亮背景），光标移到末尾；再设背景色、修改时间、提醒图标和时间。

### 3.2 编辑过程
- 普通模式：文字直接进 `mNoteEditor`。
- 清单模式：
  - 回车 → `NoteEditText.onKeyUp(KEYCODE_ENTER)` 截断后半段文本 → 回调 `onEditTextEnter(index, text)` → Activity `getListItem(...)` 插入新行，后续行号重排。
  - 空行退格 → `onKeyUp(KEYCODE_DEL)` 光标在 0 且非首行 → 回调 `onEditTextDelete(index, text)` → 删除本行，文本并入上一行。
  - 输入变化 → `onFocusChanged` → `onTextChange(index, hasText)` → 控制复选框显隐。
- 菜单操作：`onOptionsItemSelected` 分发新建、删除、字号、清单/普通模式切换、分享、发送到桌面、设提醒、删提醒。

### 3.3 保存
保存触发时机：`onPause`、`onBackPressed`、`onSaveInstanceState`（新建未入库时先存一次生成 id）、新建便签/分享/发桌面/设闹钟之前。

调用链：
1. `saveNote()` → `getWorkingText()`：
   - 清单模式：遍历每一行，按复选框状态拼前缀 `√ ` 或 `□ `，行尾加 `\n`，写入 `mWorkingNote.setWorkingText(...)`。
   - 普通模式：直接取编辑器文本写入。
2. `WorkingNote.saveNote()` → `isWorthSaving()` 判断是否值得存；未入库先 `Note.getNewNoteId(...)` 插 notes 表拿 id；`mNote.syncNote(...)` 把改动字段和正文写进 Provider。
3. 保存成功 `setResult(RESULT_OK)` 通知列表刷新；有桌面组件则 `onWidgetChanged()` → `updateWidget()` 发广播刷新组件。

### 3.4 设置提醒
1. 菜单 `menu_alert` → `setReminder()` 弹 `DateTimePickerDialog`。
2. 选好时间确定 → `mWorkingNote.setAlertDate(date, true)` → 回调 `onClockAlertChanged(date, set)`。
3. `onClockAlertChanged`：未入库先 `saveNote()`；按便签 id 构造 `PendingIntent`（指向 `AlarmReceiver`），`AlarmManager.set(...)` 注册闹钟；取消提醒则 `alarmManager.cancel(...)`。
4. 到点：广播 → `AlarmReceiver.onReceive` → 启动 `AlarmAlertActivity` → 弹窗 + 响铃 → 可跳回编辑页。

## 4. 这些类之间是什么关系

```
NotesListActivity / 闹钟 / 桌面组件
        │  Intent
        ▼
NoteEditActivity ──持有──▶ WorkingNote ──持有──▶ Note(内部 NoteData)
        │                        │                    │
        │ OnTextViewChangeListener│                    │ ContentResolver
        ▼                        ▼                    ▼
NoteEditText（回调 Activity）   内存模型 diff      NotesProvider → 数据库
        │
WorkingNote ── NoteSettingChangedListener ──▶ Activity 刷新界面
```

- Activity 不直接操作数据库，读写都走 `WorkingNote` / `Note`。
- `NoteEditText` 通过监听接口把“增行/删行/内容变化”抛给 Activity；`WorkingNote` 通过设置变化监听把“背景/闹钟/组件/模式变化”抛给 Activity，两个方向用接口解耦。

## 5. 代码里值得学习的地方

1. **界面与内存模型分离**：Activity 只管交互和刷新，数据加载、是否值得保存、字段 diff 都收敛在 `WorkingNote` / `Note`。
2. **“值得保存”判断**：`isWorthSaving()` 对已删除、空新便签、无改动便签不落库，避免产生空数据垃圾。
3. **diff 字段 + 批量提交**：`Note` 只记录被改动的字段，保存时 `applyBatch` 批量写，减少重复全量更新。
4. **低内存状态恢复**：`onSaveInstanceState` 保存便签 uid，`onRestoreInstanceState` 重建；新建便签先入库拿 id，避免进程被杀后找不到草稿。
5. **监听接口解耦**：模型不持有具体界面引用，只通过回调接口通知，便于替换界面实现。

## 6. 发现的具体问题（B 重点：命名、格式、注释、方法长度、重复逻辑）

> 每条标注文件与位置；已逐条对照源码核实，仅 ANR 一项为代码路径推断、需真机验证。质量报告由 D 汇总，本节材料供 D 使用。

### 6.1 类与方法偏大、职责集中
- `NoteEditActivity.java` 约 873 行（基线 `81a6602`；当前 HEAD 957 行，增加部分为注释与富文本逻辑），同时负责背景色、字号、清单模式、提醒、分享、桌面快捷方式、删除、搜索高亮等，职责过多。
- `onClick(View v)` 用三组静态 Map 做 id 到功能/资源的映射，分支堆叠，新增样式类按钮时容易漏改 Map。
- `initNoteScreen()`、`getListItem()`、`getWorkingText()` 都偏长，夹杂模式判断、UI 刷新和文本拼接。

### 6.2 命名与拼写（已对照源码核实）
- `NoteEditActivity.java:416`（`updateWidget()`）：日志 `"Unspported widget type"`，应为 `Unsupported`。
- `NoteEditActivity.java:680`（`onEditTextEnter()`）：日志 `"Index out of mEditTextList boundrary"`，应为 `boundary`。
- 附带发现：`NotesListActivity.java:698` 同样有 `"Unspported widget type"`（属 C/D 范围，记录给对应负责人）。
- `NoteEditActivity.java:433`：背景色选中态那行行首多了一个一元负号，写成 `- View.VISIBLE);`。`View.VISIBLE` 常量值为 0，`-0` 仍是 0，运行结果恰好等于 VISIBLE、可编译，但这是上游源码自带的笔误，应删去负号。
- 局部缩写较多（`sb`、`cb`、`iv`、`edit`），阅读时需结合上下文还原含义。
- 上述拼写两处与负号一处已在本次分支修正：HEAD 中分别为 `Log.e(TAG, "Unsupported widget type")`、`"Index out of mEditTextList boundary, should not happen"`、`setVisibility(View.VISIBLE)`。

### 6.3 重复逻辑
- 背景色选中态显隐：在 `onClick`、`onBackgroundColorChanged`、`initNoteScreen` 等处重复 `findViewById(...).setVisibility(...)`。
- 背景色和字号各维护一组“按钮 id → 资源 id”和“资源 id → 选中图标 id”的镜像 Map，结构重复，可抽公共工具方法。
- 清单勾选状态的删除线设置在 `getListItem` 复选框监听和初始解析两处各写一遍 Paint flags 逻辑。

### 6.4 注释与可维护性
- 不少 public/protected 方法缺少 Javadoc，参数含义、返回值、回调时机要读代码才能推断。
- `mUserQuery`、`mPattern` 仅用于搜索高亮，字段名未体现用途。
- `DateTimePicker` 与 `AlarmAlertActivity` 中多处 `catch` 仅 `printStackTrace()`，未给用户提示，也没有资源清理说明。

### 6.5 边界与异常（已对照源码核实，除注明外均为确定问题）
- `WorkingNote.loadNote()` / `loadNoteData()`：游标为 null 时记日志后抛 `IllegalArgumentException`，上层 `WorkingNote.load` 未统一兜底，异常路径提示不友好。另注意：`cursor.moveToFirst()` 返回 false（空结果集）时不抛异常，字段保持默认值，与游标为 null 的处理路径不一致。
- 清单前缀误解析（确认存在，属边界情况）：`getListItem()` 在 `NoteEditActivity.java:743/747` 用 `startsWith(√ U+221A / □ U+25A1)` 判断勾选状态，命中后 `substring` 截掉首字符。若普通正文本身以这两个字符开头，再切换到清单模式，开头字符会被误当勾选标记截掉；普通模式直接 `setText` 不解析前缀，只有进入清单模式才触发。
- `DateTimePickerDialog.updateTitle()`（第 80 行）：三目两边都是 `DateUtils.FORMAT_24HOUR`，即 `mIs24HourView ? FORMAT_24HOUR : FORMAT_24HOUR`，非 24 小时分支没有区别对待；12 小时制设备上标题仍可能按 24 小时格式显示，属笔误。此项已在本次分支修正，HEAD 第 84 行为 `mIs24HourView ? FORMAT_24HOUR : FORMAT_12HOUR`。
- 空 catch：`AlarmAlertActivity.playAlarmSound()` 的 `IllegalArgumentException / SecurityException / IllegalStateException / IOException` 四个分支都只 `printStackTrace()`，未提示用户，铃声失败时无降级处理。
- `saveNote()` 在 `onPause` 主线程同步走 Provider 写入（`update` / `applyBatch`），便签很长或数据量大时有 ANR 风险；是否真的卡顿需在真机/大数据量下验证，此处为代码路径推断。

### 6.6 与本次富文本功能直接相关的现状（重要）
- 正文目前以**纯文本 String** 存 data 表 `content` 列；已有的样式只有：全局字号（存 SharedPreferences）、背景色、清单删除线（靠 Paint flags 绘制，不落库，重开时按 `√/□` 前缀重绘）。
- **没有**针对某段文字的粗体、斜体、下划线、删除线区段样式，也没有对应的持久化方案。
- 普通模式编辑器是 `mNoteEditor`（`NoteEditText`）；要做四种格式，需要在选中区间上挂 `Spannable` / `StyleSpan`，并和 A 约定格式如何随正文保存、重开如何恢复；同时要保证 C 搜索时按纯正文匹配，不把格式标记当文字。

## 7. 本次注释记录（对应流程 4.3）

- 范围：B 负责的编辑页、编辑控件、提醒与日期界面，共 8 个文件。
- 口径：只补类职责、方法作用、参数/返回值、复杂分支和易错点说明；保留原有版权头；不逐行翻译，不为凑行数写重复注释。
- 涉及文件：
  - `ui/NoteEditActivity.java`
  - `ui/NoteEditText.java`
  - `model/WorkingNote.java`
  - `model/Note.java`
  - `ui/DateTimePickerDialog.java`
  - `ui/DateTimePicker.java`
  - `ui/AlarmReceiver.java`
  - `ui/AlarmAlertActivity.java`
- 统计：上述 8 个文件新增注释 120 行、51 块；全分支合计 135 行、60 块（另含新增 `RichTextUtils.java` 13 行/7 块，`data/Notes.java` 与 `gtask/remote/GTaskASyncTask.java` 各 1 行/1 块）。分文件明细见 `B-注释与改动统计.md`。
- 说明：`NoteEditText` 回调接口原有英文 Javadoc 改为中文说明，方法签名和逻辑未动。

## 8. 阅读阶段待办及完成情况

- 已完成：在模拟器跑通原版，走完新建、输入、保存、重开、删除（2026-12-14，Pixel_2 / Android 12）。
- 已完成：格式存储位置与旧纯文本兼容方式以文档形式向 A 提出，data5 方案待 A 书面确认。
- 已确认：C 的搜索继续取纯正文，无需剥离标记（正文始终为纯文本，样式只存区间）。
- 已完成：注释保留原有版权头，不逐行翻译，只解释类职责、方法参数/返回值和复杂分支。

## 2026-12-10 复核

第 6 节行号已按原始基线 `81a6602` 重新逐条核对并修正。原 110 行为阅读阶段旧估算，最终以 `B-注释与改动统计.md` 的 135 行为准。第 6 节记录的是改造前的原始现状，不代表富文本仍未实现；实现现状见 `B-当前进度与待办.md`。
