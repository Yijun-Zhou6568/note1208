/*
 * Copyright (c) 2010-2011, The MiCode Open Source Community (www.micode.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *        http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.micode.notes.data;


import android.app.SearchManager;
import android.content.ContentProvider;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Intent;
import android.content.UriMatcher;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;

import net.micode.notes.R;
import net.micode.notes.data.Notes.DataColumns;
import net.micode.notes.data.Notes.NoteColumns;
import net.micode.notes.data.NotesDatabaseHelper.TABLE;


/**
 * 对外提供便签和内容数据的读写入口，按 URI 将请求分发到对应数据表。
 * 数据库结构由 NotesDatabaseHelper 管理，写入后通过通知机制告知观察者。
 */
public class NotesProvider extends ContentProvider {
    private static final UriMatcher mMatcher;

    private NotesDatabaseHelper mHelper;

    private static final String TAG = "NotesProvider";

    // 集合 URI 操作多条记录，ITEM URI 在路径末尾指定记录 ID。
    private static final int URI_NOTE            = 1;
    private static final int URI_NOTE_ITEM       = 2;
    private static final int URI_DATA            = 3;
    private static final int URI_DATA_ITEM       = 4;

    private static final int URI_SEARCH          = 5;
    private static final int URI_SEARCH_SUGGEST  = 6;

    private static final int URI_TAG = 7;
    private static final int URI_TAG_ITEM = 8;

    // # 匹配数字 ID，* 匹配一段任意路径；不在此处执行数据库操作。
    static {
        mMatcher = new UriMatcher(UriMatcher.NO_MATCH);
        mMatcher.addURI(Notes.AUTHORITY, "tag", URI_TAG);
        mMatcher.addURI(Notes.AUTHORITY, "tag/#", URI_TAG_ITEM);
        mMatcher.addURI(Notes.AUTHORITY, "note", URI_NOTE);
        mMatcher.addURI(Notes.AUTHORITY, "note/#", URI_NOTE_ITEM);
        mMatcher.addURI(Notes.AUTHORITY, "data", URI_DATA);
        mMatcher.addURI(Notes.AUTHORITY, "data/#", URI_DATA_ITEM);
        mMatcher.addURI(Notes.AUTHORITY, "search", URI_SEARCH);
        mMatcher.addURI(Notes.AUTHORITY, SearchManager.SUGGEST_URI_PATH_QUERY, URI_SEARCH_SUGGEST);
        mMatcher.addURI(Notes.AUTHORITY, SearchManager.SUGGEST_URI_PATH_QUERY + "/*", URI_SEARCH_SUGGEST);
    }

    /**
     * 搜索结果的标题和描述去除换行，再清除两端空白。
     * SQLite 中 x'0A' 表示换行字符；这里同时设置系统搜索需要的列名。
     */
    private static final String NOTES_SEARCH_PROJECTION = NoteColumns.ID + ","
        + NoteColumns.ID + " AS " + SearchManager.SUGGEST_COLUMN_INTENT_EXTRA_DATA + ","
        + "TRIM(REPLACE(" + NoteColumns.SNIPPET + ", x'0A','')) AS " + SearchManager.SUGGEST_COLUMN_TEXT_1 + ","
        + "TRIM(REPLACE(" + NoteColumns.SNIPPET + ", x'0A','')) AS " + SearchManager.SUGGEST_COLUMN_TEXT_2 + ","
        + R.drawable.search_result + " AS " + SearchManager.SUGGEST_COLUMN_ICON_1 + ","
        + "'" + Intent.ACTION_VIEW + "' AS " + SearchManager.SUGGEST_COLUMN_INTENT_ACTION + ","
        + "'" + Notes.TextNote.CONTENT_TYPE + "' AS " + SearchManager.SUGGEST_COLUMN_INTENT_DATA;

    // 原始搜索对 snippet 做 LIKE 匹配，只返回未处于回收站的便签。
    private static String NOTES_SNIPPET_SEARCH_QUERY = "SELECT " + NOTES_SEARCH_PROJECTION
        + " FROM " + TABLE.NOTE
        + " WHERE " + NoteColumns.SNIPPET + " LIKE ?"
        + " AND " + NoteColumns.PARENT_ID + "<>" + Notes.ID_TRASH_FOLER
        + " AND " + NoteColumns.TYPE + "=" + Notes.TYPE_NOTE;

    // 初始化数据库管理对象，实际建库或升级在首次打开数据库时发生。
    @Override
    public boolean onCreate() {
        mHelper = NotesDatabaseHelper.getInstance(getContext());
        return true;
    }

    /** 查询列表、单条记录或搜索结果；返回的 Cursor 由调用方关闭。 */
    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs,
            String sortOrder) {
        Cursor c = null;
        SQLiteDatabase db = mHelper.getReadableDatabase();
        String id = null;
        switch (mMatcher.match(uri)) {
            case URI_NOTE:
                c = db.query(TABLE.NOTE, projection, selection, selectionArgs, null, null,
                        sortOrder);
                break;
            // 单条查询将路径中的 ID 与调用方附加条件合并。
            case URI_NOTE_ITEM:
                id = uri.getPathSegments().get(1);
                c = db.query(TABLE.NOTE, projection, NoteColumns.ID + "=" + id
                        + parseSelection(selection), selectionArgs, null, null, sortOrder);
                break;
            case URI_DATA:
                c = db.query(TABLE.DATA, projection, selection, selectionArgs, null, null,
                        sortOrder);
                break;
            case URI_DATA_ITEM:
                id = uri.getPathSegments().get(1);
                c = db.query(TABLE.DATA, projection, DataColumns.ID + "=" + id
                        + parseSelection(selection), selectionArgs, null, null, sortOrder);
                break;
            case URI_TAG:
                c = db.query(TABLE.TAG, projection, selection, selectionArgs, null, null,
                        sortOrder == null ? Notes.TagColumns.ID + " ASC" : sortOrder);
                break;
            case URI_TAG_ITEM:
                c = db.query(TABLE.TAG, projection, Notes.TagColumns.ID + "="
                        + ContentUris.parseId(uri) + parseSelection(selection),
                        selectionArgs, null, null, sortOrder);
                break;
            case URI_SEARCH:
            case URI_SEARCH_SUGGEST:
                if (sortOrder != null || projection != null) {
                    throw new IllegalArgumentException(
                            "do not specify sortOrder, selection, selectionArgs, or projection" + "with this query");
                }

                // 搜索建议从路径取词，普通搜索从 pattern 查询参数取词。
                String searchString = null;
                if (mMatcher.match(uri) == URI_SEARCH_SUGGEST) {
                    if (uri.getPathSegments().size() > 1) {
                        searchString = uri.getPathSegments().get(1);
                    }
                } else {
                    searchString = uri.getQueryParameter("pattern");
                }

                if (TextUtils.isEmpty(searchString)) {
                    return null;
                }

                try {
                    // 参数绑定传入 LIKE 模式；这里未转义关键词中的 % 和 _。
                    searchString = String.format("%%%s%%", searchString);
                    c = db.rawQuery(NOTES_SNIPPET_SEARCH_QUERY,
                            new String[] { searchString });
                } catch (IllegalStateException ex) {
                    Log.e(TAG, "got exception: " + ex.toString());
                }
                break;
            default:
                throw new IllegalArgumentException("Unknown URI " + uri);
        }
        if (c != null) {
            // 为结果游标登记观察地址，是否重新查询由调用方的观察机制决定。
            c.setNotificationUri(getContext().getContentResolver(), uri);
        }
        return c;
    }

    /** 插入便签或内容记录，返回附带插入结果 ID 的 URI。 */
    @Override
    public Uri insert(Uri uri, ContentValues values) {
        SQLiteDatabase db = mHelper.getWritableDatabase();
        if (mMatcher.match(uri) == URI_TAG) {
            String name = values == null ? null : values.getAsString(Notes.TagColumns.NAME);
            if (name == null || name.trim().length() == 0) {
                throw new IllegalArgumentException("Tag name must not be empty");
            }
            ContentValues tag = new ContentValues();
            tag.put(Notes.TagColumns.NAME, name.trim());
            long tagId = db.insertOrThrow(TABLE.TAG, null, tag);
            getContext().getContentResolver().notifyChange(Notes.CONTENT_TAG_URI, null);
            return ContentUris.withAppendedId(Notes.CONTENT_TAG_URI, tagId);
        }
        if (mMatcher.match(uri) == URI_NOTE) {
            validateTagId(db, values);
        }
        long dataId = 0, noteId = 0, insertedId = 0;
        switch (mMatcher.match(uri)) {
            case URI_NOTE:
                insertedId = noteId = db.insert(TABLE.NOTE, null, values);
                break;
            case URI_DATA:
                if (values.containsKey(DataColumns.NOTE_ID)) {
                    noteId = values.getAsLong(DataColumns.NOTE_ID);
                } else {
                    Log.d(TAG, "Wrong data format without note id:" + values.toString());
                }
                // 缺少 note_id 时只记录日志，当前实现仍会继续插入。
                insertedId = dataId = db.insert(TABLE.DATA, null, values);
                break;
            default:
                throw new IllegalArgumentException("Unknown URI " + uri);
        }
        // 通知所属便签记录的观察者。
        if (noteId > 0) {
            getContext().getContentResolver().notifyChange(
                    ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, noteId), null);
        }

        // 通知新增内容记录的观察者。
        if (dataId > 0) {
            getContext().getContentResolver().notifyChange(
                    ContentUris.withAppendedId(Notes.CONTENT_DATA_URI, dataId), null);
        }

        // 未在此处单独处理 insert 返回 -1 的失败情况。
        return ContentUris.withAppendedId(uri, insertedId);
    }

    /** 删除匹配记录，返回删除行数；系统目录不允许通过便签入口删除。 */
    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        int count = 0;
        String id = null;
        SQLiteDatabase db = mHelper.getWritableDatabase();
        boolean deleteData = false;
        switch (mMatcher.match(uri)) {
            case URI_NOTE:
                // 集合删除追加正数 ID 条件；selection 为空时需留意字符串拼接结果。
                selection = "(" + selection + ") AND " + NoteColumns.ID + ">0 ";
                count = db.delete(TABLE.NOTE, selection, selectionArgs);
                break;
            case URI_NOTE_ITEM:
                id = uri.getPathSegments().get(1);
                /**
                 * ID 小于或等于 0 的记录属于系统目录，此处禁止删除。
                 */
                long noteId = Long.valueOf(id);
                if (noteId <= 0) {
                    break;
                }
                count = db.delete(TABLE.NOTE,
                        NoteColumns.ID + "=" + id + parseSelection(selection), selectionArgs);
                break;
            case URI_DATA:
                count = db.delete(TABLE.DATA, selection, selectionArgs);
                deleteData = true;
                break;
            case URI_DATA_ITEM:
                id = uri.getPathSegments().get(1);
                count = db.delete(TABLE.DATA,
                        DataColumns.ID + "=" + id + parseSelection(selection), selectionArgs);
                deleteData = true;
                break;
            default:
                throw new IllegalArgumentException("Unknown URI " + uri);
        }
        if (count > 0) {
            // 正文删除可能通过触发器改变 snippet，因此同时通知便签观察者。
            if (deleteData) {
                getContext().getContentResolver().notifyChange(Notes.CONTENT_NOTE_URI, null);
            }
            getContext().getContentResolver().notifyChange(uri, null);
        }
        return count;
    }

    /** 更新匹配记录并返回行数；便签属性更新前先递增记录版本。 */
    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        int count = 0;
        String id = null;
        SQLiteDatabase db = mHelper.getWritableDatabase();
        boolean updateData = false;
        if (mMatcher.match(uri) == URI_NOTE || mMatcher.match(uri) == URI_NOTE_ITEM) {
            validateTagId(db, values);
        }
        switch (mMatcher.match(uri)) {
            case URI_NOTE:
                // 集合更新按筛选条件递增版本，之后再写入属性值。
                increaseNoteVersion(-1, selection, selectionArgs);
                count = db.update(TABLE.NOTE, values, selection, selectionArgs);
                break;
            case URI_NOTE_ITEM:
                id = uri.getPathSegments().get(1);
                increaseNoteVersion(Long.valueOf(id), selection, selectionArgs);
                count = db.update(TABLE.NOTE, values, NoteColumns.ID + "=" + id
                        + parseSelection(selection), selectionArgs);
                break;
            case URI_DATA:
                count = db.update(TABLE.DATA, values, selection, selectionArgs);
                updateData = true;
                break;
            case URI_DATA_ITEM:
                id = uri.getPathSegments().get(1);
                count = db.update(TABLE.DATA, values, DataColumns.ID + "=" + id
                        + parseSelection(selection), selectionArgs);
                updateData = true;
                break;
            default:
                throw new IllegalArgumentException("Unknown URI " + uri);
        }

        if (count > 0) {
            // data 更新可能同步到 note.snippet，额外通知便签观察者。
            if (updateData) {
                getContext().getContentResolver().notifyChange(Notes.CONTENT_NOTE_URI, null);
            }
            getContext().getContentResolver().notifyChange(uri, null);
        }
        return count;
    }

    /** 0 用于取消标签，其他编号必须对应已有标签。 */
    private void validateTagId(SQLiteDatabase db, ContentValues values) {
        if (values == null || !values.containsKey(NoteColumns.TAG_ID)) {
            return;
        }
        Long id = values.getAsLong(NoteColumns.TAG_ID);
        if (id == null || id < 0) {
            throw new IllegalArgumentException("Invalid tag id");
        }
        if (id == Notes.TAG_NONE) {
            return;
        }
        Cursor cursor = db.query(TABLE.TAG, new String[] {Notes.TagColumns.ID},
                Notes.TagColumns.ID + "=?", new String[] {String.valueOf(id)}, null, null, null);
        try {
            if (!cursor.moveToFirst()) {
                throw new IllegalArgumentException("Unknown tag id: " + id);
            }
        } finally {
            cursor.close();
        }
    }

    // 给附加条件加括号，避免其中的 OR 改变与记录 ID 条件的组合关系。
    private String parseSelection(String selection) {
        return (!TextUtils.isEmpty(selection) ? " AND (" + selection + ')' : "");
    }

    // 这里递增的是 note.version，不是 SQLite 数据库的结构版本号。
    private void increaseNoteVersion(long id, String selection, String[] selectionArgs) {
        StringBuilder sql = new StringBuilder(120);
        sql.append("UPDATE ");
        sql.append(TABLE.NOTE);
        sql.append(" SET ");
        sql.append(NoteColumns.VERSION);
        sql.append("=" + NoteColumns.VERSION + "+1 ");

        if (id > 0 || !TextUtils.isEmpty(selection)) {
            sql.append(" WHERE ");
        }
        if (id > 0) {
            sql.append(NoteColumns.ID + "=" + String.valueOf(id));
        }
        if (!TextUtils.isEmpty(selection)) {
            String selectString = id > 0 ? parseSelection(selection) : selection;
            // 此处将参数替换进 SQL，与 query 的参数绑定不同。
            // selectionArgs 为空或参数含特殊字符时，需要单独验证。
            for (String args : selectionArgs) {
                selectString = selectString.replaceFirst("\\?", args);
            }
            sql.append(selectString);
        }

        mHelper.getWritableDatabase().execSQL(sql.toString());
    }

    @Override
    public String getType(Uri uri) {
        if (mMatcher.match(uri) == URI_TAG) {
            return "vnd.android.cursor.dir/vnd.micode.tag";
        }
        if (mMatcher.match(uri) == URI_TAG_ITEM) {
            return "vnd.android.cursor.item/vnd.micode.tag";
        }
        // 其他原始 URI 的 MIME 类型查询仍未实现。
        return null;
    }

}
