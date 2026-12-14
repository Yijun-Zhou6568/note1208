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

package net.micode.notes.model;

import android.appwidget.AppWidgetManager;
import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.text.TextUtils;
import android.util.Log;

import net.micode.notes.data.Notes;
import net.micode.notes.data.Notes.CallNote;
import net.micode.notes.data.Notes.DataColumns;
import net.micode.notes.data.Notes.DataConstants;
import net.micode.notes.data.Notes.NoteColumns;
import net.micode.notes.data.Notes.TextNote;
import net.micode.notes.tool.ResourceParser.NoteBgResources;


/**
 * 正在编辑的便签在内存中的模型。
 * 持有便签正文、模式、背景色、提醒时间、桌面组件等运行时数据，
 * 对外提供加载、保存和各属性的读写；界面变化通过
 * {@link NoteSettingChangedListener} 回调给 {@link net.micode.notes.ui.NoteEditActivity}。
 */
public class WorkingNote {
    // 记录待写入数据库的属性和正文变化。
    private Note mNote;
    // 便签在 note 表中的 ID；新建但未保存时为 0。
    private long mNoteId;
    // 编辑中的正文，对应文本记录的 content。
    private String mContent;
    private String mRichText = "";
    // 文本模式：普通文本或清单。
    private int mMode;

    private long mAlertDate;

    private long mModifiedDate;

    private int mBgColorId;

    private int mWidgetId;

    private int mWidgetType;

    private long mFolderId;

    private long mTagId = Notes.TAG_NONE;

    private Context mContext;

    private static final String TAG = "WorkingNote";

    private boolean mIsDeleted;

    private NoteSettingChangedListener mNoteSettingStatusListener;

    // 查询字段的顺序必须与下面的 DATA_*_COLUMN 下标保持一致。
    public static final String[] DATA_PROJECTION = new String[] {
            DataColumns.ID,
            DataColumns.CONTENT,
            DataColumns.MIME_TYPE,
            DataColumns.DATA1,
            DataColumns.DATA2,
            DataColumns.DATA3,
            DataColumns.DATA4,
            TextNote.RICH_TEXT,
    };

    // note 表中的属性字段；正文由 loadNoteData() 单独读取。
    public static final String[] NOTE_PROJECTION = new String[] {
            NoteColumns.PARENT_ID,
            NoteColumns.ALERTED_DATE,
            NoteColumns.BG_COLOR_ID,
            NoteColumns.WIDGET_ID,
            NoteColumns.WIDGET_TYPE,
            NoteColumns.MODIFIED_DATE,
            NoteColumns.TAG_ID
    };

    private static final int DATA_ID_COLUMN = 0;

    private static final int DATA_CONTENT_COLUMN = 1;

    private static final int DATA_MIME_TYPE_COLUMN = 2;

    private static final int DATA_MODE_COLUMN = 3;
    private static final int DATA_RICH_TEXT_COLUMN = 7;

    private static final int NOTE_PARENT_ID_COLUMN = 0;

    private static final int NOTE_ALERTED_DATE_COLUMN = 1;

    private static final int NOTE_BG_COLOR_ID_COLUMN = 2;

    private static final int NOTE_WIDGET_ID_COLUMN = 3;

    private static final int NOTE_WIDGET_TYPE_COLUMN = 4;

    private static final int NOTE_MODIFIED_DATE_COLUMN = 5;
    private static final int NOTE_TAG_ID_COLUMN = 6;

    // 初始化新便签的内存状态，此时尚未向数据库插入记录。
    private WorkingNote(Context context, long folderId) {
        mContext = context;
        mAlertDate = 0;
        mModifiedDate = System.currentTimeMillis();
        mFolderId = folderId;
        mNote = new Note();
        mNoteId = 0;
        mIsDeleted = false;
        mMode = 0;
        mWidgetType = Notes.TYPE_WIDGET_INVALIDE;
    }

    // 根据已有 ID 加载便签属性及内容。
    private WorkingNote(Context context, long noteId, long folderId) {
        mContext = context;
        mNoteId = noteId;
        mFolderId = folderId;
        mIsDeleted = false;
        mNote = new Note();
        loadNote();
    }

    /** 从 notes 表加载当前便签的元数据（文件夹、背景色、组件、提醒时间、修改时间） */
    private void loadNote() {
        Cursor cursor = mContext.getContentResolver().query(
                ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, mNoteId), NOTE_PROJECTION, null,
                null, null);

        if (cursor != null) {
            if (cursor.moveToFirst()) {
                mFolderId = cursor.getLong(NOTE_PARENT_ID_COLUMN);
                mBgColorId = cursor.getInt(NOTE_BG_COLOR_ID_COLUMN);
                mWidgetId = cursor.getInt(NOTE_WIDGET_ID_COLUMN);
                mWidgetType = cursor.getInt(NOTE_WIDGET_TYPE_COLUMN);
                mAlertDate = cursor.getLong(NOTE_ALERTED_DATE_COLUMN);
                mModifiedDate = cursor.getLong(NOTE_MODIFIED_DATE_COLUMN);
                mTagId = cursor.getLong(NOTE_TAG_ID_COLUMN);
            }
            cursor.close();
        } else {
            Log.e(TAG, "No note with id:" + mNoteId);
            throw new IllegalArgumentException("Unable to find note with id " + mNoteId);
        }
        loadNoteData();
    }

    /** 从 data 表加载正文内容与编辑模式（普通/清单），区分文本便签和通话便签 */
    private void loadNoteData() {
        Cursor cursor = mContext.getContentResolver().query(Notes.CONTENT_DATA_URI, DATA_PROJECTION,
                DataColumns.NOTE_ID + "=?", new String[] {
                    String.valueOf(mNoteId)
                }, null);

        if (cursor != null) {
            if (cursor.moveToFirst()) {
                do {
                    String type = cursor.getString(DATA_MIME_TYPE_COLUMN);
                    if (DataConstants.NOTE.equals(type)) {
                        mContent = cursor.getString(DATA_CONTENT_COLUMN);
                        mRichText = cursor.getString(DATA_RICH_TEXT_COLUMN);
                        mMode = cursor.getInt(DATA_MODE_COLUMN);
                        // 保存 data 记录自身的 ID，后续更新正文时使用。
                        mNote.setTextDataId(cursor.getLong(DATA_ID_COLUMN));
                    } else if (DataConstants.CALL_NOTE.equals(type)) {
                        mNote.setCallDataId(cursor.getLong(DATA_ID_COLUMN));
                    } else {
                        Log.d(TAG, "Wrong note type with type:" + type);
                    }
                } while (cursor.moveToNext());
            }
            cursor.close();
        } else {
            Log.e(TAG, "No data with id:" + mNoteId);
            throw new IllegalArgumentException("Unable to find note's data with id " + mNoteId);
        }
    }

    /** 创建一条全新的空便签，写入默认背景色和桌面组件信息 */
    public static WorkingNote createEmptyNote(Context context, long folderId, int widgetId,
            int widgetType, int defaultBgColorId) {
        WorkingNote note = new WorkingNote(context, folderId);
        note.setBgColorId(defaultBgColorId);
        note.setWidgetId(widgetId);
        note.setWidgetType(widgetType);
        return note;
    }

    /** 按 id 从数据库加载一条已有便签 */
    public static WorkingNote load(Context context, long id) {
        return new WorkingNote(context, id, 0);
    }

    /**
     * 保存当前便签。仅在“值得保存”时入库：未入库的先分配新 id，
     * 再把改动字段和正文通过 {@link Note#syncNote} 写入 Provider；
     * 绑定了桌面组件时回调刷新组件。加 synchronized 防止并发保存。
     * syncNote 返回 false 时只记日志，不据此判定失败，
     * 因此返回 true 不代表全部写入均已成功。
     */
    public synchronized boolean saveNote() {
        if (isWorthSaving()) {
            if (!existInDatabase()) {
                if ((mNoteId = Note.getNewNoteId(mContext, mFolderId)) == 0) {
                    Log.e(TAG, "Create new note fail with id:" + mNoteId);
                    return false;
                }
            }

            // syncNote 在“首次插入 data 行”的分支会返回 false（原版实现如此，
            // 但数据其实已经写入），所以这里只记日志，不能据此判定保存失败。
            if (!mNote.syncNote(mContext, mNoteId)) {
                Log.w(TAG, "syncNote returned false, noteId:" + mNoteId);
            }

            /**
             * 便签关联了有效桌面组件时，通知监听器刷新显示。
             */
            if (mWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
                    && mWidgetType != Notes.TYPE_WIDGET_INVALIDE
                    && mNoteSettingStatusListener != null) {
                mNoteSettingStatusListener.onWidgetChanged();
            }
            return true;
        } else {
            return false;
        }
    }

    // 根据 ID 判断是否已创建记录，不在此处重新查询数据库。
    public boolean existInDatabase() {
        return mNoteId > 0;
    }

    /**
     * 判断是否需要落库：已删除、空的新便签、已有便签且本地无改动，都不保存，避免产生空数据。
     */
    private boolean isWorthSaving() {
        if (mIsDeleted || (!existInDatabase() && TextUtils.isEmpty(mContent))
                || (existInDatabase() && !mNote.isLocalModified())) {
            return false;
        } else {
            return true;
        }
    }

    /** 注册状态变化监听器，由调用方更新界面和相关组件。 */
    public void setOnSettingStatusChangedListener(NoteSettingChangedListener l) {
        mNoteSettingStatusListener = l;
    }

    /** 设置/取消提醒时间，并通过回调通知 Activity 注册或取消闹钟 */
    public void setAlertDate(long date, boolean set) {
        if (date != mAlertDate) {
            mAlertDate = date;
            mNote.setNoteValue(NoteColumns.ALERTED_DATE, String.valueOf(mAlertDate));
        }
        if (mNoteSettingStatusListener != null) {
            mNoteSettingStatusListener.onClockAlertChanged(date, set);
        }
    }

    // 这里只修改内存中的删除标记，不执行数据库删除；标记为删除后不再保存。
    public void markDeleted(boolean mark) {
        mIsDeleted = mark;
        if (mWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID
                && mWidgetType != Notes.TYPE_WIDGET_INVALIDE && mNoteSettingStatusListener != null) {
                mNoteSettingStatusListener.onWidgetChanged();
        }
    }

    // 背景变化时刷新界面，同时记录数据库属性的修改。
    public void setBgColorId(int id) {
        if (id != mBgColorId) {
            mBgColorId = id;
            if (mNoteSettingStatusListener != null) {
                mNoteSettingStatusListener.onBackgroundColorChanged();
            }
            mNote.setNoteValue(NoteColumns.BG_COLOR_ID, String.valueOf(id));
        }
    }

    // 先通知界面按旧、新模式转换内容，再更新模式及待保存值。
    public void setCheckListMode(int mode) {
        if (mMode != mode) {
            if (mNoteSettingStatusListener != null) {
                mNoteSettingStatusListener.onCheckListModeChanged(mMode, mode);
            }
            mMode = mode;
            mNote.setTextData(TextNote.MODE, String.valueOf(mMode));
        }
    }

    // 组件类型作为便签属性保存，仅记录发生变化的值。
    public void setWidgetType(int type) {
        if (type != mWidgetType) {
            mWidgetType = type;
            mNote.setNoteValue(NoteColumns.WIDGET_TYPE, String.valueOf(mWidgetType));
        }
    }

    // 关联组件 ID 发生变化时，加入本次待保存的属性。
    public void setWidgetId(int id) {
        if (id != mWidgetId) {
            mWidgetId = id;
            mNote.setNoteValue(NoteColumns.WIDGET_ID, String.valueOf(mWidgetId));
        }
    }

    /** 更新正文内容；与原内容不同时才写入待同步的数据 */
    public void setWorkingText(String text) {
        if (!TextUtils.equals(mContent, text)) {
            mContent = text;
            mNote.setTextData(DataColumns.CONTENT, mContent);
        }
    }

    // 记录通话时间、号码，并将所属目录设为通话便签目录，等待统一保存。
    public void convertToCallNote(String phoneNumber, long callDate) {
        mNote.setCallData(CallNote.CALL_DATE, String.valueOf(callDate));
        mNote.setCallData(CallNote.PHONE_NUMBER, phoneNumber);
        mNote.setNoteValue(NoteColumns.PARENT_ID, String.valueOf(Notes.ID_CALL_RECORD_FOLDER));
    }

    /** 样式变化也标记为待保存，即使正文没有变化。 */
    public void setRichText(String richText) {
        if (!TextUtils.equals(mRichText, richText)) {
            mRichText = richText;
            mNote.setTextData(TextNote.RICH_TEXT, richText);
        }
    }

    public String getRichText() {
        return mRichText;
    }

    /** 提醒时间大于 0 时视为已设置提醒。 */
    public boolean hasClockAlert() {
        return (mAlertDate > 0 ? true : false);
    }

    public String getContent() {
        return mContent;
    }

    public long getAlertDate() {
        return mAlertDate;
    }

    public long getModifiedDate() {
        return mModifiedDate;
    }

    // 将保存的背景编号转换为界面使用的背景资源 ID。
    public int getBgColorResId() {
        return NoteBgResources.getNoteBgResource(mBgColorId);
    }

    public int getBgColorId() {
        return mBgColorId;
    }

    // 标题背景与正文背景使用同一颜色编号，但返回不同的资源。
    public int getTitleBgResId() {
        return NoteBgResources.getNoteTitleBgResource(mBgColorId);
    }

    public int getCheckListMode() {
        return mMode;
    }

    public long getNoteId() {
        return mNoteId;
    }

    public long getTagId() {
        return mTagId;
    }

    /** 标签变化计入属性修改，只改标签也会触发原有保存流程。 */
    public void setTagId(long tagId) {
        if (tagId < 0) {
            throw new IllegalArgumentException("Invalid tag id: " + tagId);
        }
        if (mTagId != tagId) {
            mTagId = tagId;
            mNote.setNoteValue(NoteColumns.TAG_ID, String.valueOf(tagId));
        }
    }

    public long getFolderId() {
        return mFolderId;
    }

    public int getWidgetId() {
        return mWidgetId;
    }

    public int getWidgetType() {
        return mWidgetType;
    }

    /** 便签设置发生变化时回调给界面的监听接口，由编辑页实现 */
    public interface NoteSettingChangedListener {
        /**
         * 背景颜色变化时通知界面更新。
         */
        void onBackgroundColorChanged();

        /**
         * 设置或取消提醒时通知调用方处理。
         */
        void onClockAlertChanged(long date, boolean set);

        /**
         * 需要刷新便签对应的桌面组件时回调。
         */
        void onWidgetChanged();

        /**
         * 普通文本与清单模式切换时回调。
         * @param oldMode 切换前的模式
         * @param newMode 切换后的模式
         */
        void onCheckListModeChanged(int oldMode, int newMode);
    }
}
