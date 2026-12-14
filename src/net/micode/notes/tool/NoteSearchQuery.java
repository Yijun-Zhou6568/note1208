package net.micode.notes.tool;

import java.util.ArrayList;
import java.util.Arrays;

/**
 * Builds the list query without depending on the Activity or a tag storage schema.
 * The caller supplies trusted tag SQL; all user text is passed as bound arguments.
 */
public final class NoteSearchQuery {
    public final String selection;
    public final String[] args;

    private NoteSearchQuery(String selection, ArrayList<String> args) {
        this.selection = selection;
        this.args = args.toArray(new String[args.size()]);
    }

    /** Removes surrounding whitespace; an empty keyword disables text filtering. */
    public static String normalize(String keyword) {
        return keyword == null ? "" : keyword.trim();
    }

    /** Quotes LIKE metacharacters so %, _ and backslash are ordinary characters. */
    public static String literalPattern(String keyword) {
        return "%" + normalize(keyword).replace("\\", "\\\\")
                .replace("%", "\\%").replace("_", "\\_") + "%";
    }

    /**
     * With no filter, preserve the original folder list. With a keyword or tag,
     * show notes only; root searches across folders, subfolders keep their scope.
     * snippet contains the full body, maintained by the original data triggers.
     * SQLite LIKE ignores ASCII case by default; other Unicode uses literal case.
     * Rich text must keep snippet as visible plain text (format metadata separate).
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
                // Strip the same checklist markers as NoteItemData before matching.
                selection += " AND REPLACE(REPLACE(snippet, '\u221a', ''), '\u25a1', '')"
                        + " LIKE ? ESCAPE '\\'";
                args.add(literalPattern(keyword));
            }
            if (hasTag) {
                // Parentheses prevent OR inside a tag predicate escaping the scope.
                selection += " AND (" + tagSelection + ")";
                if (tagArgs != null) {
                    args.addAll(Arrays.asList(tagArgs));
                }
            }
        }
        return new NoteSearchQuery(selection, args);
    }
}
