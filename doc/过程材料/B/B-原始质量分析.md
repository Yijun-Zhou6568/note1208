# B 原始质量分析证据（交 D）

分析对象固定为提交 81a6602，使用 git show 81a6602:src/net/micode/notes/... 复核，不把富文本新增代码算入原始质量报告。阅读笔记旧行号仅作线索，应从固定版本取行号。

| 类型 | 文件/方法 | 原行为与分析 |
|---|---|---|
| 优点 | model/Note.NoteData | 字段差量与 LOCAL_MODIFIED 集中保存，界面和 Provider 分离 |
| 优点 | model/WorkingNote.isWorthSaving | 已删除、空新便签、无改动不保存，减少无意义操作 |
| 优点 | ui/NoteEditText.OnTextViewChangeListener | 控件通过接口通知编辑页增行、删行、内容状态 |
| 问题 | ui/NoteEditActivity.getHighlightQueryResult | Pattern.compile(userQuery) 把正文关键词当正则，[ 等触发异常；可匹配空串表达式还可能不前进。本地改为字面匹配与 find() |
| 问题 | ui/DateTimePickerDialog.updateTitle | 三目两边均 FORMAT_24HOUR，12 小时制无效。本地已修 |
| 问题 | model/WorkingNote.saveNote | 忽略 mNote.syncNote 返回值，失败仍可能通知成功。本地补检查，底层失败重试机制仍需独立审查 |
| 边界风险 | ui/NoteEditText.onTouchEvent | getLayout 后无判空，未完成布局时有空指针风险；本地已判空，设备未复现 |
| 风格 | ui/NoteEditActivity | - View.VISIBLE 为无意义负零；Unspported、boundrary 拼写有误；本地已修 |
| 待验证风险 | ui/NoteEditActivity.onPause | 主线程同步 Provider 保存，大文本可能卡顿；未测不得声称发生 ANR |

不填没有工具支持的复杂度或覆盖率数字；旧同步、桌面、提醒在当前 Android 上的实际可用性仍待验证。
