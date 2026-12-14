/*
 * D 的快捷手势测试（§7）：NoteItemData 从 Cursor 读取 is_completed。
 * 与数据库测试分开，不依赖 note.db。
 */
package net.micode.notes.ui;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.MatrixCursor;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import net.micode.notes.data.Notes;

import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class NoteItemDataCompletedTest {

    /** 按 NoteItemData.PROJECTION 的列顺序构造一行数据。 */
    private MatrixCursor buildCursor(int completed) {
        MatrixCursor cursor = new MatrixCursor(NoteItemData.PROJECTION);
        Object[] row = new Object[] {
                1L,                          // ID
                0L,                          // ALERTED_DATE
                0,                           // BG_COLOR_ID
                System.currentTimeMillis(),  // CREATED_DATE
                0,                           // HAS_ATTACHMENT
                System.currentTimeMillis(),  // MODIFIED_DATE
                0,                           // NOTES_COUNT
                (long) Notes.ID_ROOT_FOLDER, // PARENT_ID
                "d-test-snippet",            // SNIPPET
                Notes.TYPE_NOTE,             // TYPE
                -1,                          // WIDGET_ID
                -1,                          // WIDGET_TYPE
                completed                    // IS_COMPLETED
        };
        cursor.addRow(row);
        cursor.moveToFirst();
        return cursor;
    }

    @Test
    public void isCompleted_readsTrueFromCursor() {
        Context context = ApplicationProvider.getApplicationContext();
        MatrixCursor cursor = buildCursor(1);
        try {
            NoteItemData data = new NoteItemData(context, cursor);
            assertTrue("is_completed=1 时应为已完成", data.isCompleted());
        } finally {
            cursor.close();
        }
    }

    @Test
    public void isCompleted_readsFalseFromCursor() {
        Context context = ApplicationProvider.getApplicationContext();
        MatrixCursor cursor = buildCursor(0);
        try {
            NoteItemData data = new NoteItemData(context, cursor);
            assertFalse("is_completed=0 时应为未完成", data.isCompleted());
        } finally {
            cursor.close();
        }
    }
}
