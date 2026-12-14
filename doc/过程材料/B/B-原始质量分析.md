# B 原始质量分析证据（供 D 汇总使用）

分析对象固定为提交 81a6602，使用 `git show 81a6602:src/net/micode/notes/...` 复核，不把富文本新增代码计入原始质量结论。阅读笔记第 6 节的行号已按该版本逐条核对。

| 类型 | 文件/方法 | 原行为与分析 | 本轮处理 |
|---|---|---|---|
| 优点 | model/Note.NoteData | 字段差量与 LOCAL_MODIFIED 集中保存，界面与 Provider 分离 | 未改 |
| 优点 | model/WorkingNote.isWorthSaving | 已删除、空新便签、无改动不保存，减少无意义操作 | 未改 |
| 优点 | ui/NoteEditText.OnTextViewChangeListener | 控件通过接口通知编辑页增行、删行、内容状态 | 未改 |
| 问题 | ui/NoteEditActivity.getHighlightQueryResult | `Pattern.compile(userQuery)` 把用户输入当正则，`[` 等字符触发 `PatternSyntaxException`；若输入能匹配空串（如 `a*`），`m.find(start)` 原地返回、`start` 不前进，形成死循环 | 已改为 `Pattern.quote` 字面匹配 + `find()`，已提交 |
| 问题 | ui/DateTimePickerDialog.updateTitle | 三目两边均为 `FORMAT_24HOUR`，12 小时制无效 | 已修，已提交 |
| 问题 | model/WorkingNote.saveNote | 原版忽略 `mNote.syncNote` 返回值；若改为据返回值判定失败则误判（首次插入 data 行返回 null 而数据已写入） | 现仅记录 `Log.w`，不据返回值判定失败；底层失败重试机制仍需独立审查 |
| 边界风险 | ui/NoteEditText.onTouchEvent | `getLayout()` 后无判空，未完成布局时有空指针风险 | 已补判空；设备未复现 |
| 风格 | ui/NoteEditActivity | `- View.VISIBLE` 为无意义负零；`Unspported`、`boundrary` 拼写有误 | 已修，已提交 |
| 待验证风险 | ui/NoteEditActivity.onPause | 主线程同步 Provider 保存，大文本可能卡顿 | 未实测，不得声称发生 ANR |

不填没有工具支持的复杂度或覆盖率数字。旧同步、桌面组件、提醒在当前 Android 版本上的实际可用性仍待验证。
