# B 测试结果与设备待测清单

2026-12-10，本地 member-b-richtext，基线 28650ba + 未提交工作区。JDK 21.0.10，Gradle 9.2.1，AGP 9.0.0，SDK 36；JUnit 4.13.2、Robolectric 4.14.1，测试 Android API 28。没有测覆盖率。

运行：设置 JAVA_HOME 为本机 JDK 21，然后在仓库执行 gradlew.bat :app:testDebugUnitTest :app:assembleDebug。首次需要下载依赖，缓存完整后可加 --offline。机器原 JAVA_HOME 指向不存在目录，本次仅在命令进程设置，不改全局配置。

代码：app/src/test/java/net/micode/notes/tool/RichTextUtilsTest.java。
结果：app/build/test-results/testDebugUnitTest/TEST-net.micode.notes.tool.RichTextUtilsTest.xml；网页 app/build/reports/tests/testDebugUnitTest/index.html。
最后复测 XML：10 项、0 失败、0 错误、0 跳过。以下每项对应一个 @Test，四格式循环不另算测试数。

| 编号 | 输入/操作 | 预期 | 实际/通过 | 对应方法 |
|---|---|---|---|---|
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

上述为真实 Android 文本实现的 JVM 回归，不是设备端到端验证。四按钮选区保持、Activity 生命周期、Provider 实际保存、重启重开、纯格式修改保存、清单确认取消、搜索页跳转、标签/手势联调均待设备测试，不写成通过。设备 emulator-5554 当前 authorizing。

构建结果：assembleDebug 成功，APK app/build/outputs/apk/debug/app-debug.apk。

lint 已单独执行并留档：`gradlew :app:lintDebug` 共 5 errors / 156 warnings，任务因 error 中止；5 个 error 均为原版遗留（4 条中文缺翻译、1 条 targetSdk 28 过期），新增 `RichTextUtils.java` 零命中。详见 `B-lint检查记录.md`，不与测试结论混算。

