# B 测试结果与设备验证

2026-12-10 首次运行，2026-12-14 复跑确认；2026-12-14 设备验证。分支 member-b-richtext，基线 28650ba。JDK 21.0.9，Gradle 9.2.1，AGP 9.0.0，SDK 36；JUnit 4.13.2、Robolectric 4.14.1，测试 Android API 28。

运行：设置 JAVA_HOME 为本机 JDK 21，然后在仓库执行 gradlew.bat :app:testDebugUnitTest :app:assembleDebug。首次需要下载依赖，缓存完整后可加 --offline。机器原 JAVA_HOME 指向不存在目录，本次仅在命令进程设置，不改全局配置。

代码：app/src/test/java/net/micode/notes/tool/RichTextUtilsTest.java。  
结果：app/build/test-results/testDebugUnitTest/TEST-net.micode.notes.tool.RichTextUtilsTest.xml；网页 ：app/build/reports/tests/testDebugUnitTest/index.html。  
最后复测（2026-12-14 15:46，UTC+8；`--offline`，`BUILD SUCCESSFUL in 55s`）XML：10 项、0 失败、0 错误、0 跳过，耗时 6.891s。以下每项对应一个 @Test，四格式循环不另算测试数。

| 编号 | 输入/操作 | 预期 | 实际/通过 | 对应方法 |
| --- | --- | --- | --- | --- |
| B-01 | 四格式分别添加再次点击 | 能添加和取消且不改正文 | 符合，通过 | fourFormatsToggleIndependently |
| B-02 | 全段格式中只取消中间 | 两侧样式保留 | 符合，通过 | partialRemovalKeepsBothSides |
| B-03 | 部分有格式选区点击两次 | 先补齐再取消 | 符合，通过 | mixedSelectionFillsAndThenRemoves |
| B-04 | 粗斜组合只取消局部粗体 | 全段斜体保留 | 符合，通过 | combinedStyleKeepsItalicWhenBoldRemoved |
| B-05 | 空选区、负数、越界、无效格式 | 无修改且返回 false | 符合，通过 | emptyOrInvalidSelectionDoesNothing |
| B-06 | 中文/emoji/换行/字面标签，交叉叠加 | JSON 往返正文和样式不变 | 符合，通过 | overlappingFormatsRoundTripWithoutChangingLiteralText |
| B-07 | 样式区间内插入，前方删除 | 重新保存范围随文字移动 | 符合，通过 | insertAndDeleteUpdateSavedRanges |
| B-08 | 搜索高亮与粗体共存 | 不持久化高亮，正文仍含关键词 | 符合，通过 | highlightIsNotPersisted |
| B-09 | 旧正文，空/损坏/未知版本元数据 | 正文原样显示 | 符合，通过 | legacyAndMalformedMetadataKeepBody |
| B-10 | 多项非法区间与一项合法区间 | 忽略非法项保留合法项 | 符合，通过 | invalidRangesIgnoredWithoutDroppingValidOnes |

## 设备端验证（2026-12-14，emulator-5554 / Pixel_2 / Android 12）

环境：Pixel_2 AVD，1080x1920，系统语言英文（按钮显示 Bold/Italic/Underline/Strike）；APK 为 assembleDebug 产物，adb 驱动操作，截图存 `截图/` 目录。每步都导出 `/data/data/net.micode.notes/databases/note.db` 核对落库内容，不只凭画面判断。

| 编号 | 操作 | 结果 | 证据 |
| --- | --- | --- | --- |
| D-01 | 新建便签后查看顶部工具栏 | 四按钮常驻、不抢焦点、布局正常 | 02-新建编辑页.png |
| D-02 | 长按选中单词 "Text" 后点 Bold | 仅选中词变粗，其余不变，**选区保持** | 05-选中Text加粗.png |
| D-03 | 再点 Italic | 粗+斜共存 | 06-粗斜叠加.png |
| D-04 | 再点 Bold | 粗体取消，斜体保留 | 07-只取消粗体保留斜体.png |
| D-05 | 点 Underline、Strike | 与斜体三者共存，画面可辨下划线与贯穿线 | 11-三格式共存渲染.png |
| D-06 | 返回列表看摘要 | 摘要为纯文本「Hello Rich Text」，无 JSON/标记 | 12-冷启动列表摘要纯文本.png |
| D-07 | `am force-stop` 强杀后重开该便签 | 三格式完整还原，正文未变 | 13-冷启动三格式还原.png |
| D-08 | 导出数据库 | `content` 为纯文本；`data5` 为 `{"version":1,"ranges":[[20,24,1],[20,24,2],[20,24,3]]}` | 见下 |

D-08 实测数据（note_id=2）：`content='\n\n\n\n\n\n\n\n\nHello Rich Text'`（纯文本），`data5='{"version":1,"ranges":[[20,24,1],[20,24,2],[20,24,3]]}'`，区间 20–24 正好对应 "Text"；`note.snippet` 同为纯文本，说明 A 关心的触发器复制不会被格式元数据污染。

## 设备验证发现并修复的问题

**现象**：每次冷启动列表里会多出一条「Welcome to use MIUI notes!」，`shared_prefs` 目录始终为空，「已插入欢迎便签」标记永远写不进去。

**原因**：`Note.syncNote` 内部的 `pushIntoContentResolver` 在「首次插入 data 行」分支直接 `return null`（原版实现如此，但数据其实已插入成功），于是 `syncNote` 返回 false。实现过程中曾把该返回值当作失败条件（`if (!syncNote) return false;`），导致新便签首次保存一律被判为失败：`NotesListActivity.setAppInfoFromRawRes()` 因此不写偏好标记，`NoteEditActivity.saveNote()` 也不设置 RESULT_OK。

**修复**：`saveNote()` 不再据 `syncNote` 返回值判定失败，改为记录 `Log.w` 后继续，符合原版语义；已同步修正注释。修复后重装验证：首次启动写入 `net.micode.notes_preferences.xml`，连续两次冷启动数据库中欢迎便签始终只有 1 条。

**另一处非缺陷记录**：选中文字后 Android 原生的 Cut/Copy 浮动菜单会盖住屏幕中部，点击工具栏时首次点击可能被该弹窗消费（表现为“点了无反应”），需再点一次。此为系统行为，非本功能缺陷；演示说明中已标注该操作前提。

仍未做设备验证：清单模式切换确认、插入/删除文字后区间跟随的实机复核、搜索页命中带格式正文、标签与手势联调（受 A/C/D 未合并 develop 限制）。

构建结果：assembleDebug 成功，APK app/build/outputs/apk/debug/app-debug.apk。

lint 已单独执行并留档：`gradlew :app:lintDebug` 共 5 errors / 156 warnings，任务因 error 中止；5 个 error 均为原版遗留（4 条中文缺翻译、1 条 targetSdk 28 过期），新增 `RichTextUtils.java` 零命中。详见 `B-lint检查记录.md`，不与测试结论混算。
