/*
 * D 的快捷手势功能测试（§7）：完成状态写入/读取、目标 ID 校验、数据库 V4→V5 升级。
 *
 * 运行方式：gradlew connectedDebugAndroidTest（需要连接真机或模拟器）。
 * 注意：数据库升级用例会删除并重建应用自己的 note.db，因此放在最后执行；
 *       测试数据都是临时插入的，@After 会清理。测试机上的应用数据应为空或可丢弃。
 */
package net.micode.notes.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import net.micode.notes.data.Notes.NoteColumns;
import net.micode.notes.tool.DataUtils;

import org.junit.After;
import org.junit.Before;
import org.junit.FixMethodOrder;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.MethodSorters;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

@RunWith(AndroidJUnit4.class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
public class DGestureDataTest {

    /** V4 时期的 note 表结构（没有 is_completed 列）。 */
    private static final String CREATE_NOTE_TABLE_V4 =
            "CREATE TABLE note ("
                    + "_id INTEGER PRIMARY KEY,"
                    + "parent_id INTEGER NOT NULL DEFAULT 0,"
                    + "alert_date INTEGER NOT NULL DEFAULT 0,"
                    + "bg_color_id INTEGER NOT NULL DEFAULT 0,"
                    + "created_date INTEGER NOT NULL DEFAULT 0,"
                    + "has_attachment INTEGER NOT NULL DEFAULT 0,"
                    + "modified_date INTEGER NOT NULL DEFAULT 0,"
                    + "notes_count INTEGER NOT NULL DEFAULT 0,"
                    + "snippet TEXT NOT NULL DEFAULT '',"
                    + "type INTEGER NOT NULL DEFAULT 0,"
                    + "widget_id INTEGER NOT NULL DEFAULT 0,"
                    + "widget_type INTEGER NOT NULL DEFAULT -1,"
                    + "sync_id INTEGER NOT NULL DEFAULT 0,"
                    + "local_modified INTEGER NOT NULL DEFAULT 0,"
                    + "origin_parent_id INTEGER NOT NULL DEFAULT 0,"
                    + "gtask_id TEXT NOT NULL DEFAULT '',"
                    + "version INTEGER NOT NULL DEFAULT 0"
                    + ")";

    private static final String CREATE_DATA_TABLE_V4 =
            "CREATE TABLE data ("
                    + "_id INTEGER PRIMARY KEY,"
                    + "mime_type TEXT NOT NULL,"
                    + "note_id INTEGER NOT NULL DEFAULT 0,"
                    + "created_date INTEGER NOT NULL DEFAULT 0,"
                    + "modified_date INTEGER NOT NULL DEFAULT 0,"
                    + "content TEXT NOT NULL DEFAULT '',"
                    + "data1 INTEGER,"
                    + "data2 INTEGER,"
                    + "data3 TEXT NOT NULL DEFAULT '',"
                    + "data4 TEXT NOT NULL DEFAULT '',"
                    + "data5 TEXT NOT NULL DEFAULT ''"
                    + ")";

    private Context mContext;

    private ContentResolver mResolver;

    private final List<Long> mCreatedIds = new ArrayList<Long>();

    @Before
    public void setUp() {
        mContext = ApplicationProvider.getApplicationContext();
        mResolver = mContext.getContentResolver();
    }

    @After
    public void tearDown() {
        for (Long id : mCreatedIds) {
            mResolver.delete(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, id), null, null);
        }
        mCreatedIds.clear();
    }

    private long insertNote(String snippet) {
        ContentValues values = new ContentValues();
        values.put(NoteColumns.PARENT_ID, Notes.ID_ROOT_FOLDER);
        values.put(NoteColumns.TYPE, Notes.TYPE_NOTE);
        values.put(NoteColumns.SNIPPET, snippet);
        values.put(NoteColumns.CREATED_DATE, System.currentTimeMillis());
        values.put(NoteColumns.MODIFIED_DATE, System.currentTimeMillis());
        Uri uri = mResolver.insert(Notes.CONTENT_NOTE_URI, values);
        assertTrue("插入便签失败", uri != null);
        long id = ContentUris.parseId(uri);
        mCreatedIds.add(id);
        return id;
    }

    private int queryCompleted(long id) {
        Cursor c = mResolver.query(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, id),
                new String[] { NoteColumns.IS_COMPLETED }, null, null, null);
        assertTrue("查询不到便签 " + id, c != null && c.moveToFirst());
        try {
            return c.getInt(0);
        } finally {
            c.close();
        }
    }

    // ---------------------------------------------------------------------
    // 1. 完成状态：写入、读回、再改回（对应“状态保存”测试点）
    // ---------------------------------------------------------------------
    @Test
    public void test1_setCompletedWritesAndReadsBack() {
        long id = insertNote("d-test-completed");
        assertEquals("新便签默认应为未完成", 0, queryCompleted(id));

        assertTrue(DataUtils.setNoteCompleted(mResolver, id, true));
        assertEquals("应变为已完成", 1, queryCompleted(id));

        assertTrue(DataUtils.setNoteCompleted(mResolver, id, false));
        assertEquals("应恢复未完成", 0, queryCompleted(id));
    }

    // ---------------------------------------------------------------------
    // 2. 只影响目标便签（对应“操作对象 ID 是否正确”测试点）
    // ---------------------------------------------------------------------
    @Test
    public void test2_setCompletedOnlyChangesTargetNote() {
        long first = insertNote("d-test-id-1");
        long second = insertNote("d-test-id-2");

        assertTrue(DataUtils.setNoteCompleted(mResolver, first, true));

        assertEquals("目标便签应为已完成", 1, queryCompleted(first));
        assertEquals("另一条便签不应被改动", 0, queryCompleted(second));
    }

    // ---------------------------------------------------------------------
    // 3. 非法 ID 必须被拒绝
    // ---------------------------------------------------------------------
    @Test
    public void test3_setCompletedRejectsInvalidId() {
        assertFalse("id=0 应被拒绝", DataUtils.setNoteCompleted(mResolver, 0, true));
        assertFalse("负 id 应被拒绝", DataUtils.setNoteCompleted(mResolver, -1, true));
    }

    // ---------------------------------------------------------------------
    // 4. 数据库 V4→V5 升级：旧便签保留、新列默认 0（放最后执行，会重建 note.db）
    // ---------------------------------------------------------------------
    @Test
    public void test9_upgradeFromV4KeepsOldNotes() {
        mContext.deleteDatabase("note.db");
        File dbFile = mContext.getDatabasePath("note.db");
        File parent = dbFile.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        SQLiteDatabase oldDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null);
        try {
            oldDb.execSQL(CREATE_NOTE_TABLE_V4);
            oldDb.execSQL(CREATE_DATA_TABLE_V4);
            oldDb.execSQL("INSERT INTO note (_id, parent_id, type, snippet, created_date,"
                    + " modified_date, version) VALUES (100, 0, 0, 'old-note', 1, 1, 0)");
            oldDb.setVersion(4);
        } finally {
            oldDb.close();
        }

        NotesDatabaseHelper helper = new NotesDatabaseHelper(mContext);
        SQLiteDatabase upgraded = helper.getWritableDatabase();
        try {
            assertEquals("数据库版本应升到 5", 5, upgraded.getVersion());

            boolean hasCompletedColumn = false;
            Cursor columns = upgraded.rawQuery("PRAGMA table_info(note)", null);
            try {
                while (columns.moveToNext()) {
                    if ("is_completed".equals(columns.getString(1))) {
                        hasCompletedColumn = true;
                        break;
                    }
                }
            } finally {
                columns.close();
            }
            assertTrue("升级后应有 is_completed 列", hasCompletedColumn);

            Cursor oldRow = upgraded.rawQuery(
                    "SELECT snippet, is_completed FROM note WHERE _id=100", null);
            try {
                assertTrue("旧便签应保留", oldRow.moveToFirst());
                assertEquals("旧便签内容不应变化", "old-note", oldRow.getString(0));
                assertEquals("旧便签默认应为未完成", 0, oldRow.getInt(1));
            } finally {
                oldRow.close();
            }
        } finally {
            upgraded.close();
        }

        // 清掉测试库，应用下次启动会按 V5 重新建
        mContext.deleteDatabase("note.db");
    }
}
