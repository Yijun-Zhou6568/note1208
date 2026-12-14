package net.micode.notes.tool;

import java.util.ArrayList;
import java.util.Arrays;

/**
 * 构建列表查询条件，不依赖界面或具体的标签存储结构。
 * 标签条件由应用提供，用户输入一律通过参数绑定传入。
 */
public final class NoteSearchQuery {
    public final String selection;
    public final String[] args;

    private NoteSearchQuery(String selection, ArrayList<String> args) {
        this.selection = selection;
        this.args = args.toArray(new String[args.size()]);
    }

    /** 去掉关键词首尾空白；关键词为空时不筛选正文。 */
    public static String normalize(String keyword) {
        return keyword == null ? "" : keyword.trim();
    }

    /** 转义 LIKE 的特殊字符，按字面匹配百分号、下划线和反斜杠。 */
    public static String literalPattern(String keyword) {
        return "%" + normalize(keyword).replace("\\", "\\\\")
                .replace("%", "\\%").replace("_", "\\_") + "%";
    }

    /**
     * 没有筛选条件时保留原有的文件夹列表；有关键词或标签时只显示便签。
     * 在根目录跨文件夹查找，在子文件夹内只查找当前目录。
     * 原有数据库触发器会将完整正文同步到 snippet 字段。
     * SQLite 的 LIKE 默认忽略 ASCII 字母大小写，其他字符按原样匹配。
     * 富文本样式单独保存，snippet 字段保留可见的纯文本。
     */
    public static NoteSearchQuery build(long folderId, String keyword,
            String tagSelection, String[] tagArgs) {
        ArrayList<String> args = new ArrayList<String>();
        boolean hasKeyword = normalize(keyword).length() > 0;
        boolean hasTag = tagSelection != null && tagSelection.trim().length() > 0;
        String selection;
        if (!hasKeyword && !hasTag) {
            selection = folderId == 0
                    ? "((type<>2 AND parent_id=?) OR (_id=-2 AND notes_count>0))"
                    : "parent_id=?";
            args.add(String.valueOf(folderId));
        } else {
            selection = "type=0 AND parent_id<>-3 AND parent_id<>-1";
            if (folderId != 0) {
                selection += " AND parent_id=?";
                args.add(String.valueOf(folderId));
            }
            if (hasKeyword) {
                // 匹配前移除清单标记，与 NoteItemData 的显示方式一致。
                selection += " AND REPLACE(REPLACE(snippet, '\u221a', ''), '\u25a1', '')"
                        + " LIKE ? ESCAPE '\\'";
                args.add(literalPattern(keyword));
            }
            if (hasTag) {
                // 用括号包住标签条件，避免其中的 OR 扩大查询范围。
                selection += " AND (" + tagSelection + ")";
                if (tagArgs != null) {
                    args.addAll(Arrays.asList(tagArgs));
                }
            }
        }
        return new NoteSearchQuery(selection, args);
    }
}
