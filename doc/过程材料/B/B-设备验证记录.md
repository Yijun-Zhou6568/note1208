# B 设备验证记录（富文本编辑）

2026-12-14，emulator-5554（AVD Pixel_2，Android 12，1080x1920，系统语言英文）。APK 为 `gradlew assembleDebug` 产物，全部操作由 adb 驱动，截图在 `截图/`。

## 一、验证路径

1. 安装 APK，首次启动进列表页，确认「写便笺」入口可用。
2. 新建便签，进入编辑页，确认正文上方四个按钮（Bold / Italic / Underline / Strike）常驻且不抢焦点。
3. 输入正文 "Hello Rich Text"（先在正文里插入 9 个空行，把文字压到屏幕下半部，避免选区浮动菜单挡住工具栏）。
4. 长按选中单词 "Text"，依次点 Bold → Italic → Bold → Underline → Strike，每一步截图并导出数据库核对 `data5`。
5. 返回列表看摘要；`am force-stop` 强杀进程后重开，再进该便签确认格式还原。

## 二、结果

- 局部加粗：只有选中的 "Text" 变化，其余文字不变，**点击按钮后选区不丢失**。
- 多格式共存：斜体 + 下划线 + 删除线同时作用于同一区间，画面可分辨。
- 取消单个格式：粗体取消后斜体保留，未误伤其他格式。
- 落库：`data.content` 始终是纯文本；`data5 = {"version":1,"ranges":[[20,24,1],[20,24,2],[20,24,3]]}`；`note.snippet` 是纯文本，列表摘要与搜索不会被 JSON 污染。
- 冷启动还原：强杀后重开，三种格式完整恢复。

## 三、过程中踩到的问题（供组内复用）

1. **PowerShell 重定向会破坏二进制**：`adb exec-out screencap -p > x.png` 得到的是 UTF-16 文本。正确做法是 `adb shell screencap -p /sdcard/x.png` 再 `adb pull`。
2. **导出数据库**：设备内没有 sqlite3，`run-as cat > /sdcard` 与 `cp` 都得到 0 字节。可用 `cmd /c "adb exec-out run-as net.micode.notes cat databases/note.db > 本地路径"`，用 cmd 保证按字节写出。
3. **`input keycombination` 不支持修饰键**，Ctrl+A 全选无效，改用长按选词：`input swipe X Y X Y 900`。
4. **选区浮动菜单会盖住工具栏**：把正文推到屏幕下方再长按，弹窗上移、工具栏可点；另外弹窗存在时第一次点击可能被吞掉，需要点第二次，这是系统行为不是功能缺陷。
5. **停用输入法后才能稳定注入文本**：`ime disable com.google.android.inputmethod.latin/...` 之后 `input text` 才能逐字落到 EditText；带空格的字符串在输入法启用时会丢尾部。
6. **截图放大**：本机 python 无 PIL，改用 Windows PowerShell 5.1 + System.Drawing 裁剪放大（把脚本写成 .ps1 用 `powershell.exe -NoProfile -File` 执行）。

## 四、发现并修复的缺陷

`WorkingNote.saveNote()` 把 `Note.syncNote()` 的返回值当失败条件，而 `pushIntoContentResolver` 在「首次插入 data 行」分支固定 `return null`（原版如此，数据其实已写入）。后果是新便签首次保存恒被判失败：欢迎便签的「已插入」标记写不进 `shared_prefs`，每次冷启动都多出一条欢迎便签。已改为只记 `Log.w` 并继续，重装后连续两次冷启动只保留 1 条欢迎便签。

## 五、未覆盖

清单模式下带格式正文的切换确认、插入/删除文字后区间跟随的实机复核、搜索页命中带格式正文、标签筛选与快捷手势联调（依赖 A/C/D 合并到 develop）。
