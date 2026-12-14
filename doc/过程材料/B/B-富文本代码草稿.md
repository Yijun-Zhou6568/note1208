# B 原草稿复核与替代入口

2026-12-10：原草稿不再作为最终实现依据，工程已接入 RichTextUtils。

原算法存在整 Span 删除误伤选区外格式、混合选区切换语义不明、忽略未知标签导致正文丢失、交叉格式标签闭合不正确四项问题。不得把原草稿用作报告中的最终关键代码。

最终方法位于 src/net/micode/notes/tool/RichTextUtils.java。toggle 拆分跨选区区间；isApplied 判断连续覆盖；serialize 归并区间并输出版本 JSON；restore 检查区间再还原。测试代码见 app/src/test/java/net/micode/notes/tool/RichTextUtilsTest.java。

标记写 content 方案已取消；正文始终纯文本，data5 样式字段合并前交 A 核对。详见 B-富文本设计方案.md。
