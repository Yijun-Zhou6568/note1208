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

package net.micode.notes.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.appwidget.AppWidgetManager;
import android.content.AsyncQueryHandler;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.ContentObserver;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Handler;
import android.preference.PreferenceManager;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.ActionMode;
import android.view.ContextMenu;
import android.view.ContextMenu.ContextMenuInfo;
import android.view.Display;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MenuItem.OnMenuItemClickListener;
import android.view.MotionEvent;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.View.OnCreateContextMenuListener;
import android.view.View.OnTouchListener;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.AdapterView.OnItemClickListener;
import android.widget.AdapterView.OnItemLongClickListener;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import net.micode.notes.R;
import net.micode.notes.data.Notes;
import net.micode.notes.data.Notes.NoteColumns;
import net.micode.notes.gtask.remote.GTaskSyncService;
import net.micode.notes.model.WorkingNote;
import net.micode.notes.tool.BackupUtils;
import net.micode.notes.tool.DataUtils;
import net.micode.notes.tool.ResourceParser;
import net.micode.notes.tool.NoteSearchQuery;
import net.micode.notes.ui.NotesListAdapter.AppWidgetAttribute;
import net.micode.notes.widget.NoteWidgetProvider_2x;
import net.micode.notes.widget.NoteWidgetProvider_4x;

import java.lang.ref.WeakReference;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashSet;
import java.util.ArrayList;

/**
 * 便签列表主界面（应用入口）。
 * <p>
 * 负责：异步查询便签、列表渲染、点击进入文件夹或编辑页、长按进入多选、
 * 批量删除/移动、导入导出备份、以及标题栏与"新建便签"按钮。
 * <p>
 * 列表数据通过 {@link BackgroundQueryHandler}（AsyncQueryHandler）查询，
 * 查询结果交给 {@link NotesListAdapter}；单个列表项由 {@link NotesListItem} 渲染，
 * 数据对象是 {@link NoteItemData}。
 * <p>
 * 本文只补充了触摸相关部分（点击、长按、新建按钮的透明区域转发）的注释。
 */
public class NotesListActivity extends Activity implements OnClickListener, OnItemLongClickListener {
    private static final int FOLDER_NOTE_LIST_QUERY_TOKEN = 0;

    private static final int FOLDER_LIST_QUERY_TOKEN      = 1;

    private static final int MENU_FOLDER_DELETE = 0;

    private static final int MENU_FOLDER_VIEW = 1;

    private static final int MENU_FOLDER_CHANGE_NAME = 2;

    private static final String PREFERENCE_ADD_INTRODUCTION = "net.micode.notes.introduction";

    private enum ListEditState {
        NOTE_LIST, SUB_FOLDER, CALL_RECORD_FOLDER
    };

    private ListEditState mState;

    private BackgroundQueryHandler mBackgroundQueryHandler;

    private NotesListAdapter mNotesListAdapter;

    private ListView mNotesListView;

    private Button mAddNewNote;

    private boolean mDispatch;

    private int mOriginY;

    private int mDispatchY;

    private TextView mTitleBar;

    private long mCurrentFolderId;

    // -1 表示全部标签，0 表示无标签，正数对应 tag 表中的 ID。
    private long mTagFilterId = -1;
    private Button mTagFilter;

    private ContentResolver mContentResolver;

    private ModeCallback mModeCallBack;

    private static final String TAG = "NotesListActivity";

    public static final int NOTES_LISTVIEW_SCROLL_RATE = 30;

    private NoteItemData mFocusNoteDataItem;
    private EditText mSearchInput;
    private TextView mEmptyMessage;
    private String mTagSelection;
    private String[] mTagArgs;
    private int mQueryGeneration;
    private boolean mStarted;
    private final Handler mSearchHandler = new Handler();
    private final Runnable mRefreshList = new Runnable() {
        public void run() {
            if (mStarted) startAsyncNotesListQuery();
        }
    };
    // 编辑便签会通知其独立 URI，因此也监听便签目录 URI 的子路径。
    private final ContentObserver mNotesObserver = new ContentObserver(mSearchHandler) {
        @Override
        public void onChange(boolean selfChange) {
            scheduleSearch();
        }
    };

    private final static int REQUEST_CODE_OPEN_NODE = 102;
    private final static int REQUEST_CODE_NEW_NODE  = 103;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.note_list);
        initResources();
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 201);
        }
        if (savedInstanceState != null) {
            mTagFilterId = savedInstanceState.getLong("tag_filter_id", -1);
            mCurrentFolderId = savedInstanceState.getLong("search.folder", Notes.ID_ROOT_FOLDER);
            mState = mCurrentFolderId == Notes.ID_ROOT_FOLDER ? ListEditState.NOTE_LIST
                    : mCurrentFolderId == Notes.ID_CALL_RECORD_FOLDER
                    ? ListEditState.CALL_RECORD_FOLDER : ListEditState.SUB_FOLDER;
            mTitleBar.setText(savedInstanceState.getString("search.folderTitle"));
            mTitleBar.setVisibility(mState == ListEditState.NOTE_LIST ? View.GONE : View.VISIBLE);
            mAddNewNote.setVisibility(mState == ListEditState.CALL_RECORD_FOLDER ? View.GONE : View.VISIBLE);
            mTagSelection = savedInstanceState.getString("search.tag");
            mTagArgs = savedInstanceState.getStringArray("search.tagArgs");
            mSearchInput.setText(savedInstanceState.getString("search.keyword", ""));
        }

        /**
         * Insert an introduction when user firstly use this application
         */
        setAppInfoFromRawRes();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (resultCode == RESULT_OK
                && (requestCode == REQUEST_CODE_OPEN_NODE || requestCode == REQUEST_CODE_NEW_NODE)) {
            mNotesListAdapter.changeCursor(null);
        } else {
            super.onActivityResult(requestCode, resultCode, data);
        }
    }

    private void setAppInfoFromRawRes() {
        SharedPreferences sp = PreferenceManager.getDefaultSharedPreferences(this);
        if (!sp.getBoolean(PREFERENCE_ADD_INTRODUCTION, false)) {
            StringBuilder sb = new StringBuilder();
            InputStream in = null;
            try {
                 in = getResources().openRawResource(R.raw.introduction);
                if (in != null) {
                    InputStreamReader isr = new InputStreamReader(in);
                    BufferedReader br = new BufferedReader(isr);
                    char [] buf = new char[1024];
                    int len = 0;
                    while ((len = br.read(buf)) > 0) {
                        sb.append(buf, 0, len);
                    }
                } else {
                    Log.e(TAG, "Read introduction file error");
                    return;
                }
            } catch (IOException e) {
                e.printStackTrace();
                return;
            } finally {
                if(in != null) {
                    try {
                        in.close();
                    } catch (IOException e) {
                        // TODO Auto-generated catch block
                        e.printStackTrace();
                    }
                }
            }

            WorkingNote note = WorkingNote.createEmptyNote(this, Notes.ID_ROOT_FOLDER,
                    AppWidgetManager.INVALID_APPWIDGET_ID, Notes.TYPE_WIDGET_INVALIDE,
                    ResourceParser.RED);
            note.setWorkingText(sb.toString());
            if (note.saveNote()) {
                sp.edit().putBoolean(PREFERENCE_ADD_INTRODUCTION, true).apply();
            } else {
                Log.e(TAG, "Save introduction note error");
                return;
            }
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        mStarted = true;
        mContentResolver.registerContentObserver(Notes.CONTENT_NOTE_URI, true, mNotesObserver);
        updateTagFilterLabel();
        startAsyncNotesListQuery();
    }

    @Override
    protected void onStop() {
        mStarted = false;
        mContentResolver.unregisterContentObserver(mNotesObserver);
        mSearchHandler.removeCallbacks(mRefreshList);
        mBackgroundQueryHandler.cancelOperation(FOLDER_NOTE_LIST_QUERY_TOKEN);
        mQueryGeneration++;
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        mNotesListAdapter.changeCursor(null);
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putLong("tag_filter_id", mTagFilterId);
        outState.putLong("search.folder", mCurrentFolderId);
        outState.putString("search.folderTitle", mTitleBar.getText().toString());
        outState.putString("search.keyword", mSearchInput.getText().toString());
        outState.putString("search.tag", mTagSelection);
        outState.putStringArray("search.tagArgs", mTagArgs);
        super.onSaveInstanceState(outState);
    }

    private void initResources() {
        mContentResolver = this.getContentResolver();
        mBackgroundQueryHandler = new BackgroundQueryHandler(this);
        mCurrentFolderId = Notes.ID_ROOT_FOLDER;
        mNotesListView = (ListView) findViewById(R.id.notes_list);
        mNotesListView.addFooterView(LayoutInflater.from(this).inflate(R.layout.note_list_footer, mNotesListView, false),
                null, false);
        mNotesListView.setOnItemClickListener(new OnListItemClickListener());
        mNotesListView.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(View host,
                    android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setContentDescription(getString(R.string.accessibility_list_help));
            }
        });
        mNotesListView.setOnItemLongClickListener(this);
        mNotesListAdapter = new NotesListAdapter(this);
        mNotesListView.setAdapter(mNotesListAdapter);
        mSearchInput = (EditText) findViewById(R.id.search_input);
        mEmptyMessage = (TextView) findViewById(R.id.search_empty);
        if (android.os.Build.VERSION.SDK_INT >= 19) {
            mEmptyMessage.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        }
        mSearchInput.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                scheduleSearch();
            }
            public void afterTextChanged(Editable s) { }
        });
        findViewById(R.id.search_clear).setOnClickListener(new OnClickListener() {
            public void onClick(View v) { mSearchInput.setText(""); }
        });
        // D：注册列表项左右滑动（详见 SwipeListView）
        if (mNotesListView instanceof SwipeListView) {
            ((SwipeListView) mNotesListView).setOnItemSwipeListener(new SwipeListView.OnItemSwipeListener() {
                public void onItemSwiped(int position, boolean toLeft) {
                    onNoteSwiped(position, toLeft);
                }
            });
        }
        mAddNewNote = (Button) findViewById(R.id.btn_new_note);
        mAddNewNote.setOnClickListener(this);
        configureNewNoteTouch();
        mDispatch = false;
        mDispatchY = 0;
        mOriginY = 0;
        mTitleBar = (TextView) findViewById(R.id.tv_title_bar);
        mState = ListEditState.NOTE_LIST;
        mModeCallBack = new ModeCallback();
        mTagFilter = (Button) findViewById(R.id.tag_filter);
        mTagFilter.setOnClickListener(new OnClickListener() {
            public void onClick(View view) { showTagFilterDialog(); }
        });
    }

    /**
     * 处理列表项的左右滑动。
     * <p>
     * 关键：按便签 ID 定位操作对象，不使用"当前列表第几行"，
     * 因此搜索结果、文件夹内的列表里滑动也能命中正确的那条便签。
     * <p>
     * 当前实现：左滑弹删除确认；右滑切换完成状态（is_completed）。
     *
     * @param position 列表位置（含 header 偏移）
     * @param toLeft   true 向左滑，false 向右滑
     */
    private void onNoteSwiped(int position, boolean toLeft) {
        if (mNotesListAdapter.isInChoiceMode()) {
            return;
        }
        int adapterPosition = position - mNotesListView.getHeaderViewsCount();
        if (adapterPosition < 0 || adapterPosition >= mNotesListAdapter.getCount()) {
            return;
        }
        Cursor cursor = (Cursor) mNotesListAdapter.getItem(adapterPosition);
        if (cursor == null) {
            Log.e(TAG, "Invalid cursor when swiping");
            return;
        }
        NoteItemData item = new NoteItemData(this, cursor);
        // 只有便签响应手势，文件夹和系统目录忽略
        if (item.getType() != Notes.TYPE_NOTE) {
            return;
        }
        if (toLeft) {
            showDeleteNoteDialog(item);
        } else {
            toggleNoteCompleted(item);
        }
    }

    /**
     * 右滑切换完成状态：已完成 → 未完成，未完成 → 已完成。
     * 只更新数据库的 is_completed 一列，列表通过 ContentProvider 的
     * notifyChange 自动重新查询并刷新；不修改 modified_date，所以列表顺序不变。
     */
    private void toggleNoteCompleted(final NoteItemData item) {
        boolean target = !item.isCompleted();
        if (!DataUtils.setNoteCompleted(mContentResolver, item.getId(), target)) {
            Log.e(TAG, "Toggle note completed failed, id=" + item.getId());
        }
    }

    /**
     * 左滑后的删除确认框。取消不做任何修改，确认才真正删除。
     * 标题/文案沿用已有字符串资源，不新增资源。
     */
    private void showDeleteNoteDialog(final NoteItemData item) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(R.string.alert_title_delete);
        builder.setIcon(android.R.drawable.ic_dialog_alert);
        builder.setMessage(R.string.alert_message_delete_note);
        builder.setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dialog, int which) {
                deleteNote(item);
            }
        });
        builder.setNegativeButton(android.R.string.cancel, null);
        builder.show();
    }

    /**
     * 删除单条便签，行为与列表多选的批量删除保持一致：
     * 非同步模式直接删除；同步模式移动到回收站（避免下次同步又拉回来）。
     * 删除完成后如果该便签绑定了桌面组件，通知组件刷新。
     */
    private void deleteNote(final NoteItemData item) {
        new DeleteNoteTask(this, item).execute();
    }

    /** 后台任务只持有页面的弱引用，删除使用点击时保存的便签 ID。 */
    private static class DeleteNoteTask extends AsyncTask<Void, Void, Boolean> {
        private final WeakReference<NotesListActivity> activity;
        private final ContentResolver resolver;
        private final long noteId;
        private final int widgetId;
        private final int widgetType;
        private final boolean syncMode;

        DeleteNoteTask(NotesListActivity owner, NoteItemData item) {
            activity = new WeakReference<NotesListActivity>(owner);
            resolver = owner.getApplicationContext().getContentResolver();
            noteId = item.getId();
            widgetId = item.getWidgetId();
            widgetType = item.getWidgetType();
            syncMode = owner.isSyncMode();
        }

        @Override
        protected Boolean doInBackground(Void... unused) {
            HashSet<Long> ids = new HashSet<Long>();
            ids.add(noteId);
            return syncMode
                    ? DataUtils.batchMoveToFolder(resolver, ids, Notes.ID_TRASH_FOLER)
                    : DataUtils.batchDeleteNotes(resolver, ids);
        }

        @Override
        protected void onPostExecute(Boolean result) {
            if (!Boolean.TRUE.equals(result)) {
                Log.e(TAG, "Delete note error, id=" + noteId);
            }
            NotesListActivity owner = activity.get();
            if (owner != null && widgetId != AppWidgetManager.INVALID_APPWIDGET_ID
                    && widgetType != Notes.TYPE_WIDGET_INVALIDE) {
                owner.updateWidget(widgetId, widgetType);
            }
        }
    }

    private class ModeCallback implements ListView.MultiChoiceModeListener, OnMenuItemClickListener {
        private DropdownMenu mDropDownMenu;
        private ActionMode mActionMode;
        private MenuItem mMoveMenu;

        public boolean onCreateActionMode(ActionMode mode, Menu menu) {
            getMenuInflater().inflate(R.menu.note_list_options, menu);
            menu.findItem(R.id.delete).setOnMenuItemClickListener(this);
            mMoveMenu = menu.findItem(R.id.move);
            if (mFocusNoteDataItem.getParentId() == Notes.ID_CALL_RECORD_FOLDER
                    || DataUtils.getUserFolderCount(mContentResolver) == 0) {
                mMoveMenu.setVisible(false);
            } else {
                mMoveMenu.setVisible(true);
                mMoveMenu.setOnMenuItemClickListener(this);
            }
            mActionMode = mode;
            mSearchInput.setEnabled(false);
            findViewById(R.id.search_clear).setEnabled(false);
            mNotesListAdapter.setChoiceMode(true);
            mNotesListView.setLongClickable(false);
            mAddNewNote.setVisibility(View.GONE);

            View customView = LayoutInflater.from(NotesListActivity.this).inflate(
                    R.layout.note_list_dropdown_menu, null);
            mode.setCustomView(customView);
            mDropDownMenu = new DropdownMenu(NotesListActivity.this,
                    (Button) customView.findViewById(R.id.selection_menu),
                    R.menu.note_list_dropdown);
            mDropDownMenu.setOnDropdownMenuItemClickListener(new PopupMenu.OnMenuItemClickListener(){
                public boolean onMenuItemClick(MenuItem item) {
                    mNotesListAdapter.selectAll(!mNotesListAdapter.isAllSelected());
                    updateMenu();
                    return true;
                }

            });
            return true;
        }

        private void updateMenu() {
            int selectedCount = mNotesListAdapter.getSelectedCount();
            // Update dropdown menu
            String format = getResources().getQuantityString(R.plurals.menu_select_title, selectedCount, selectedCount);
            mDropDownMenu.setTitle(format);
            MenuItem item = mDropDownMenu.findItem(R.id.action_select_all);
            if (item != null) {
                if (mNotesListAdapter.isAllSelected()) {
                    item.setChecked(true);
                    item.setTitle(R.string.menu_deselect_all);
                } else {
                    item.setChecked(false);
                    item.setTitle(R.string.menu_select_all);
                }
            }
        }

        public boolean onPrepareActionMode(ActionMode mode, Menu menu) {
            // TODO Auto-generated method stub
            return false;
        }

        public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
            // TODO Auto-generated method stub
            return false;
        }

        public void onDestroyActionMode(ActionMode mode) {
            mActionMode = null;
            mSearchInput.setEnabled(true);
            findViewById(R.id.search_clear).setEnabled(true);
            mNotesListAdapter.setChoiceMode(false);
            mNotesListView.setLongClickable(true);
            mAddNewNote.setVisibility(mCurrentFolderId == Notes.ID_CALL_RECORD_FOLDER
                    ? View.GONE : View.VISIBLE);
        }

        public void finishActionMode() {
            if (mActionMode != null) mActionMode.finish();
        }

        public void onItemCheckedStateChanged(ActionMode mode, int position, long id,
                boolean checked) {
            mNotesListAdapter.setCheckedItem(position, checked);
            updateMenu();
        }

        public boolean onMenuItemClick(MenuItem item) {
            if (mNotesListAdapter.getSelectedCount() == 0) {
                Toast.makeText(NotesListActivity.this, getString(R.string.menu_select_none),
                        Toast.LENGTH_SHORT).show();
                return true;
            }

            if (item.getItemId() == R.id.delete) {
                // 在列表刷新可能替换游标前，保存当前选中的便签和组件信息。
                final HashSet<Long> deleteIds = mNotesListAdapter.getSelectedItemIds();
                final HashSet<AppWidgetAttribute> widgets = mNotesListAdapter.getSelectedWidget();
                AlertDialog.Builder builder = new AlertDialog.Builder(NotesListActivity.this);
                builder.setTitle(getString(R.string.alert_title_delete));
                builder.setIcon(android.R.drawable.ic_dialog_alert);
                builder.setMessage(getResources().getQuantityString(R.plurals.alert_message_delete_notes,
                deleteIds.size(), deleteIds.size()));
                builder.setPositiveButton(android.R.string.ok,
                new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog,
                    int which) {
                        batchDelete(deleteIds, widgets);
                    }
                });
                builder.setNegativeButton(android.R.string.cancel, null);
                builder.show();
                return true;
            }
            else if (item.getItemId() == R.id.move) {
                startQueryDestinationFolders(mNotesListAdapter.getSelectedItemIds());
                return true;
            }
            else {
                return false;
            }

        }
    }

    // 监听器只转发透明区域的触摸；正常按钮点击仍交给 Button.onTouchEvent。
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    private void configureNewNoteTouch() {
        mAddNewNote.setOnTouchListener(new NewNoteOnTouchListener());
    }

    private class NewNoteOnTouchListener implements OnTouchListener {

        /**
         * "新建便签"按钮有一块透明区域盖在列表上，直接点会点到按钮而不是列表。
         * 这里用几何判断（y &lt; -0.12x + 94，单位像素）把落在最后一行可见列表项上的
         * 触摸事件转发给 ListView，让用户以为点的是列表。
         * <p>
         * 注意：公式是硬编码的，与当前按钮背景图强相关；换背景或换分辨率就可能失效，
         * 原作者也标了 HACKME。
         */
        // 未消费的点击交还 Button，不能在这里再执行一次 performClick。
        @android.annotation.SuppressLint("ClickableViewAccessibility")
        public boolean onTouch(View v, MotionEvent event) {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN: {
                    Display display = getWindowManager().getDefaultDisplay();
                    int screenHeight = display.getHeight();
                    int newNoteViewHeight = mAddNewNote.getHeight();
                    int start = screenHeight - newNoteViewHeight;
                    int eventY = start + (int) event.getY();
                    /**
                     * Minus TitleBar's height
                     */
                    if (mState == ListEditState.SUB_FOLDER) {
                        eventY -= mTitleBar.getHeight();
                        start -= mTitleBar.getHeight();
                    }
                    /**
                     * HACKME:When click the transparent part of "New Note" button, dispatch
                     * the event to the list view behind this button. The transparent part of
                     * "New Note" button could be expressed by formula y=-0.12x+94（Unit:pixel）
                     * and the line top of the button. The coordinate based on left of the "New
                     * Note" button. The 94 represents maximum height of the transparent part.
                     * Notice that, if the background of the button changes, the formula should
                     * also change. This is very bad, just for the UI designer's strong requirement.
                     */
                    if (event.getY() < (event.getX() * (-0.12) + 94)) {
                        View view = mNotesListView.getChildAt(mNotesListView.getChildCount() - 1
                                - mNotesListView.getFooterViewsCount());
                        if (view != null && view.getBottom() > start
                                && (view.getTop() < (start + 94))) {
                            mOriginY = (int) event.getY();
                            mDispatchY = eventY;
                            event.setLocation(event.getX(), mDispatchY);
                            mDispatch = true;
                            return mNotesListView.dispatchTouchEvent(event);
                        }
                    }
                    break;
                }
                case MotionEvent.ACTION_MOVE: {
                    if (mDispatch) {
                        mDispatchY += (int) event.getY() - mOriginY;
                        event.setLocation(event.getX(), mDispatchY);
                        return mNotesListView.dispatchTouchEvent(event);
                    }
                    break;
                }
                default: {
                    if (mDispatch) {
                        event.setLocation(event.getX(), mDispatchY);
                        mDispatch = false;
                        return mNotesListView.dispatchTouchEvent(event);
                    }
                    break;
                }
            }
            return false;
        }

    };

    private void updateTagFilterLabel() {
        String name = getString(R.string.tag_none);
        if (mTagFilterId > 0) {
            Cursor tags = mContentResolver.query(Notes.CONTENT_TAG_URI,
                    new String[]{Notes.TagColumns.NAME}, Notes.TagColumns.ID + "=?",
                    new String[]{String.valueOf(mTagFilterId)}, null);
            try {
                if (tags != null && tags.moveToFirst()) name = tags.getString(0);
                else mTagFilterId = -1;
            } finally { if (tags != null) tags.close(); }
        }
        mTagFilter.setText(mTagFilterId < 0 ? getString(R.string.tag_filter_all)
                : getString(R.string.tag_filter_current, name));
    }

    private void showTagFilterDialog() {
        final ArrayList<Long> ids = new ArrayList<Long>();
        ArrayList<String> names = new ArrayList<String>();
        ids.add(-1L); names.add(getString(R.string.tag_filter_all));
        ids.add(Notes.TAG_NONE); names.add(getString(R.string.tag_none));
        Cursor tags = mContentResolver.query(Notes.CONTENT_TAG_URI,
                new String[]{Notes.TagColumns.ID, Notes.TagColumns.NAME}, null, null, null);
        try {
            if (tags != null) while (tags.moveToNext()) {
                ids.add(tags.getLong(0)); names.add(tags.getString(1));
            }
        } finally { if (tags != null) tags.close(); }
        new AlertDialog.Builder(this).setTitle(R.string.tag_filter_title)
                .setSingleChoiceItems(names.toArray(new String[names.size()]),
                        ids.indexOf(mTagFilterId), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface dialog, int which) {
                        // 切换结果集前退出多选，避免原有位置对应到另一条便签。
                        if (mNotesListAdapter.isInChoiceMode()) mModeCallBack.finishActionMode();
                        mTagFilterId = ids.get(which);
                        updateTagFilterLabel();
                        setTagFilter(mTagFilterId < 0 ? null : NoteColumns.TAG_ID + "=?",
                                mTagFilterId < 0 ? null : new String[]{String.valueOf(mTagFilterId)});
                        dialog.dismiss();
                    }
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    /** 立即使旧查询结果失效，等待输入停顿 180 毫秒后再查询。 */
    private void scheduleSearch() {
        mQueryGeneration++;
        mBackgroundQueryHandler.cancelOperation(FOLDER_NOTE_LIST_QUERY_TOKEN);
        mSearchHandler.removeCallbacks(mRefreshList);
        if (mStarted) mSearchHandler.postDelayed(mRefreshList, 180);
    }

    /**
     * 接收标签选择器的筛选条件。条件须由应用提供，使用参数占位符并针对便签表。
     * 两个参数均传入 null 时清除标签筛选。
     */
    public void setTagFilter(String selection, String[] args) {
        mTagSelection = selection;
        mTagArgs = args == null ? null : args.clone();
        scheduleSearch();
    }

    /** 查询原始便签行，让点击和手势操作始终使用原便签 ID。 */
    private void startAsyncNotesListQuery() {
        mSearchHandler.removeCallbacks(mRefreshList);
        mBackgroundQueryHandler.cancelOperation(FOLDER_NOTE_LIST_QUERY_TOKEN);
        NoteSearchQuery query = NoteSearchQuery.build(mCurrentFolderId,
                mSearchInput.getText().toString(), mTagSelection, mTagArgs);
        mBackgroundQueryHandler.startQuery(FOLDER_NOTE_LIST_QUERY_TOKEN,
                Integer.valueOf(++mQueryGeneration), Notes.CONTENT_NOTE_URI,
                NoteItemData.PROJECTION, query.selection, query.args,
                NoteColumns.TYPE + " DESC," + NoteColumns.MODIFIED_DATE + " DESC");
    }

    private static final class BackgroundQueryHandler extends AsyncQueryHandler {
        private final WeakReference<NotesListActivity> owner;
        public BackgroundQueryHandler(NotesListActivity activity) {
            super(activity.getApplicationContext().getContentResolver());
            owner = new WeakReference<>(activity);
        }

        @Override
        protected void onQueryComplete(int token, Object cookie, Cursor cursor) {
            NotesListActivity activity = owner.get();
            if (activity == null || activity.isFinishing()) {
                if (cursor != null) cursor.close();
                return;
            }
            activity.onNotesQueryComplete(token, cookie, cursor);
        }
    }

    private void onNotesQueryComplete(int token, Object cookie, Cursor cursor) {
            switch (token) {
                case FOLDER_NOTE_LIST_QUERY_TOKEN:
                    // 丢弃延迟返回的旧结果，避免覆盖最新关键词的查询结果。
                    if (!mStarted || !Integer.valueOf(mQueryGeneration).equals(cookie)) {
                        if (cursor != null) cursor.close();
                        return;
                    }
                    if (mNotesListAdapter.isInChoiceMode()) mModeCallBack.finishActionMode();
                    mNotesListAdapter.changeCursor(cursor);
                    boolean empty = cursor == null || cursor.getCount() == 0;
                    mEmptyMessage.setText(cursor == null ? R.string.search_failed
                            : NoteSearchQuery.normalize(mSearchInput.getText().toString()).length() > 0
                            || (mTagSelection != null && mTagSelection.trim().length() > 0)
                            ? R.string.search_no_results : R.string.search_empty_notes);
                    mEmptyMessage.setVisibility(empty ? View.VISIBLE : View.GONE);
                    break;
                case FOLDER_LIST_QUERY_TOKEN:
                    if (mStarted && cursor != null && cursor.getCount() > 0) {
                        @SuppressWarnings("unchecked")
                        HashSet<Long> selectedIds = (HashSet<Long>) cookie;
                        showFolderListMenu(cursor, selectedIds);
                    } else {
                        if (cursor != null) cursor.close();
                        Log.e(TAG, "Query folder failed");
                    }
                    break;
                default:
                    return;
            }
    }

    private void showFolderListMenu(Cursor cursor, final HashSet<Long> selectedIds) {
        AlertDialog.Builder builder = new AlertDialog.Builder(NotesListActivity.this);
        builder.setTitle(R.string.menu_title_select_folder);
        final FoldersListAdapter adapter = new FoldersListAdapter(this, cursor);
        builder.setAdapter(adapter, new DialogInterface.OnClickListener() {

            public void onClick(DialogInterface dialog, int which) {
                long folderId = adapter.getItemId(which);
                String folderName = adapter.getFolderName(NotesListActivity.this, which);
                if (DataUtils.batchMoveToFolder(mContentResolver, selectedIds, folderId)) {
                    Toast.makeText(NotesListActivity.this,
                            getResources().getQuantityString(R.plurals.format_move_notes_to_folder, selectedIds.size(), selectedIds.size(), folderName),
                            Toast.LENGTH_SHORT).show();
                } else {
                    Log.e(TAG, "Move notes failed");
                }
                mModeCallBack.finishActionMode();
            }
        });
        AlertDialog dialog = builder.create();
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            public void onDismiss(DialogInterface dialog) {
                adapter.changeCursor(null);
            }
        });
        dialog.show();
    }

    private void createNewNote() {
        Intent intent = new Intent(this, NoteEditActivity.class);
        intent.setAction(Intent.ACTION_INSERT_OR_EDIT);
        intent.putExtra(Notes.INTENT_EXTRA_FOLDER_ID, mCurrentFolderId);
        this.startActivityForResult(intent, REQUEST_CODE_NEW_NODE);
    }

    private void batchDelete(final HashSet<Long> selectedIds, final HashSet<AppWidgetAttribute> widgets) {
        new BatchDeleteTask(this, selectedIds, widgets).execute();
    }

    private static class BatchDeleteTask extends AsyncTask<Void, Void, Boolean> {
        private final WeakReference<NotesListActivity> owner;
        private final ContentResolver resolver;
        private final HashSet<Long> ids;
        private final HashSet<AppWidgetAttribute> widgets;
        private final boolean syncMode;

        BatchDeleteTask(NotesListActivity activity, HashSet<Long> selectedIds,
                HashSet<AppWidgetAttribute> selectedWidgets) {
            owner = new WeakReference<>(activity);
            resolver = activity.getApplicationContext().getContentResolver();
            ids = new HashSet<>(selectedIds);
            widgets = selectedWidgets == null ? null : new HashSet<>(selectedWidgets);
            syncMode = activity.isSyncMode();
        }

        @Override
        protected Boolean doInBackground(Void... unused) {
            return syncMode ? DataUtils.batchMoveToFolder(resolver, ids, Notes.ID_TRASH_FOLER)
                    : DataUtils.batchDeleteNotes(resolver, ids);
        }

        @Override
        protected void onPostExecute(Boolean success) {
            if (!Boolean.TRUE.equals(success)) Log.e(TAG, "Batch delete failed");
            NotesListActivity activity = owner.get();
            if (activity == null || activity.isFinishing()) return;
            if (widgets != null) {
                for (AppWidgetAttribute widget : widgets) {
                    if (widget.widgetId != AppWidgetManager.INVALID_APPWIDGET_ID
                            && widget.widgetType != Notes.TYPE_WIDGET_INVALIDE) {
                        activity.updateWidget(widget.widgetId, widget.widgetType);
                    }
                }
            }
            activity.mModeCallBack.finishActionMode();
        }
    }

    private void deleteFolder(long folderId) {
        if (folderId == Notes.ID_ROOT_FOLDER) {
            Log.e(TAG, "Wrong folder id, should not happen " + folderId);
            return;
        }

        HashSet<Long> ids = new HashSet<Long>();
        ids.add(folderId);
        HashSet<AppWidgetAttribute> widgets = DataUtils.getFolderNoteWidget(mContentResolver,
                folderId);
        if (!isSyncMode()) {
            // if not synced, delete folder directly
            DataUtils.batchDeleteNotes(mContentResolver, ids);
        } else {
            // in sync mode, we'll move the deleted folder into the trash folder
            DataUtils.batchMoveToFolder(mContentResolver, ids, Notes.ID_TRASH_FOLER);
        }
        if (widgets != null) {
            for (AppWidgetAttribute widget : widgets) {
                if (widget.widgetId != AppWidgetManager.INVALID_APPWIDGET_ID
                        && widget.widgetType != Notes.TYPE_WIDGET_INVALIDE) {
                    updateWidget(widget.widgetId, widget.widgetType);
                }
            }
        }
    }

    private void openNode(NoteItemData data) {
        Intent intent = new Intent(this, NoteEditActivity.class);
        intent.setAction(Intent.ACTION_VIEW);
        intent.putExtra(Intent.EXTRA_UID, data.getId());
        this.startActivityForResult(intent, REQUEST_CODE_OPEN_NODE);
    }

    private void openFolder(NoteItemData data) {
        mCurrentFolderId = data.getId();
        startAsyncNotesListQuery();
        if (data.getId() == Notes.ID_CALL_RECORD_FOLDER) {
            mState = ListEditState.CALL_RECORD_FOLDER;
            mAddNewNote.setVisibility(View.GONE);
        } else {
            mState = ListEditState.SUB_FOLDER;
        }
        if (data.getId() == Notes.ID_CALL_RECORD_FOLDER) {
            mTitleBar.setText(R.string.call_record_folder_name);
        } else {
            mTitleBar.setText(data.getSnippet());
        }
        mTitleBar.setVisibility(View.VISIBLE);
    }

    public void onClick(View v) {
        if (v.getId() == R.id.btn_new_note) createNewNote();
    }

    private void showSoftInput() {
        InputMethodManager inputMethodManager = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (inputMethodManager != null) {
            inputMethodManager.toggleSoftInput(InputMethodManager.SHOW_FORCED, 0);
        }
    }

    private void hideSoftInput(View view) {
        InputMethodManager inputMethodManager = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        inputMethodManager.hideSoftInputFromWindow(view.getWindowToken(), 0);
    }

    private void showCreateOrModifyFolderDialog(final boolean create) {
        final AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_edit_text, null);
        final EditText etName = (EditText) view.findViewById(R.id.et_foler_name);
        showSoftInput();
        if (!create) {
            if (mFocusNoteDataItem != null) {
                etName.setText(mFocusNoteDataItem.getSnippet());
                builder.setTitle(getString(R.string.menu_folder_change_name));
            } else {
                Log.e(TAG, "The long click data item is null");
                return;
            }
        } else {
            etName.setText("");
            builder.setTitle(this.getString(R.string.menu_create_folder));
        }

        builder.setPositiveButton(android.R.string.ok, null);
        builder.setNegativeButton(android.R.string.cancel, new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface dialog, int which) {
                hideSoftInput(etName);
            }
        });

        final Dialog dialog = builder.setView(view).show();
        final Button positive = (Button)dialog.findViewById(android.R.id.button1);
        positive.setOnClickListener(new OnClickListener() {
            public void onClick(View v) {
                hideSoftInput(etName);
                String name = etName.getText().toString();
                if (DataUtils.checkVisibleFolderName(mContentResolver, name)) {
                    Toast.makeText(NotesListActivity.this, getString(R.string.folder_exist, name),
                            Toast.LENGTH_LONG).show();
                    etName.setSelection(0, etName.length());
                    return;
                }
                if (!create) {
                    if (!TextUtils.isEmpty(name)) {
                        ContentValues values = new ContentValues();
                        values.put(NoteColumns.SNIPPET, name);
                        values.put(NoteColumns.TYPE, Notes.TYPE_FOLDER);
                        values.put(NoteColumns.LOCAL_MODIFIED, 1);
                        mContentResolver.update(Notes.CONTENT_NOTE_URI, values, NoteColumns.ID
                                + "=?", new String[] {
                            String.valueOf(mFocusNoteDataItem.getId())
                        });
                    }
                } else if (!TextUtils.isEmpty(name)) {
                    ContentValues values = new ContentValues();
                    values.put(NoteColumns.SNIPPET, name);
                    values.put(NoteColumns.TYPE, Notes.TYPE_FOLDER);
                    mContentResolver.insert(Notes.CONTENT_NOTE_URI, values);
                }
                dialog.dismiss();
            }
        });

        if (TextUtils.isEmpty(etName.getText())) {
            positive.setEnabled(false);
        }
        /**
         * When the name edit text is null, disable the positive button
         */
        etName.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                // TODO Auto-generated method stub

            }

            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (TextUtils.isEmpty(etName.getText())) {
                    positive.setEnabled(false);
                } else {
                    positive.setEnabled(true);
                }
            }

            public void afterTextChanged(Editable s) {
                // TODO Auto-generated method stub

            }
        });
    }

    @Override
    public void onBackPressed() {
        switch (mState) {
            case SUB_FOLDER:
                mCurrentFolderId = Notes.ID_ROOT_FOLDER;
                mState = ListEditState.NOTE_LIST;
                startAsyncNotesListQuery();
                mTitleBar.setVisibility(View.GONE);
                break;
            case CALL_RECORD_FOLDER:
                mCurrentFolderId = Notes.ID_ROOT_FOLDER;
                mState = ListEditState.NOTE_LIST;
                mAddNewNote.setVisibility(View.VISIBLE);
                mTitleBar.setVisibility(View.GONE);
                startAsyncNotesListQuery();
                break;
            case NOTE_LIST:
                super.onBackPressed();
                break;
            default:
                break;
        }
    }

    private void updateWidget(int appWidgetId, int appWidgetType) {
        Intent intent = new Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE);
        if (appWidgetType == Notes.TYPE_WIDGET_2X) {
            intent.setClass(this, NoteWidgetProvider_2x.class);
        } else if (appWidgetType == Notes.TYPE_WIDGET_4X) {
            intent.setClass(this, NoteWidgetProvider_4x.class);
        } else {
            Log.e(TAG, "Unspported widget type");
            return;
        }

        intent.putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, new int[] {
            appWidgetId
        });

        sendBroadcast(intent);
        setResult(RESULT_OK, intent);
    }

    private final OnCreateContextMenuListener mFolderOnCreateContextMenuListener = new OnCreateContextMenuListener() {
        public void onCreateContextMenu(ContextMenu menu, View v, ContextMenuInfo menuInfo) {
            if (mFocusNoteDataItem != null) {
                menu.setHeaderTitle(mFocusNoteDataItem.getSnippet());
                menu.add(0, MENU_FOLDER_VIEW, 0, R.string.menu_folder_view);
                menu.add(0, MENU_FOLDER_DELETE, 0, R.string.menu_folder_delete);
                menu.add(0, MENU_FOLDER_CHANGE_NAME, 0, R.string.menu_folder_change_name);
            }
        }
    };

    @Override
    public void onContextMenuClosed(Menu menu) {
        if (mNotesListView != null) {
            mNotesListView.setOnCreateContextMenuListener(null);
        }
        super.onContextMenuClosed(menu);
    }

    @Override
    public boolean onContextItemSelected(MenuItem item) {
        if (mFocusNoteDataItem == null) {
            Log.e(TAG, "The long click data item is null");
            return false;
        }
        switch (item.getItemId()) {
            case MENU_FOLDER_VIEW:
                openFolder(mFocusNoteDataItem);
                break;
            case MENU_FOLDER_DELETE:
                AlertDialog.Builder builder = new AlertDialog.Builder(this);
                builder.setTitle(getString(R.string.alert_title_delete));
                builder.setIcon(android.R.drawable.ic_dialog_alert);
                builder.setMessage(getString(R.string.alert_message_delete_folder));
                builder.setPositiveButton(android.R.string.ok,
                        new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface dialog, int which) {
                                deleteFolder(mFocusNoteDataItem.getId());
                            }
                        });
                builder.setNegativeButton(android.R.string.cancel, null);
                builder.show();
                break;
            case MENU_FOLDER_CHANGE_NAME:
                showCreateOrModifyFolderDialog(false);
                break;
            default:
                break;
        }

        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        menu.clear();
        if (mState == ListEditState.NOTE_LIST) {
            getMenuInflater().inflate(R.menu.note_list, menu);
            // set sync or sync_cancel
            menu.findItem(R.id.menu_sync).setTitle(
                    GTaskSyncService.isSyncing() ? R.string.menu_sync_cancel : R.string.menu_sync);
        } else if (mState == ListEditState.SUB_FOLDER) {
            getMenuInflater().inflate(R.menu.sub_folder, menu);
        } else if (mState == ListEditState.CALL_RECORD_FOLDER) {
            getMenuInflater().inflate(R.menu.call_record_folder, menu);
        } else {
            Log.e(TAG, "Wrong state:" + mState);
        }
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.menu_new_folder) {
            {
                showCreateOrModifyFolderDialog(true);
                return true;
            }
        }
        else if (item.getItemId() == R.id.menu_export_text) {
            {
                exportNoteToText();
                return true;
            }
        }
        else if (item.getItemId() == R.id.menu_sync) {
            {
                if (isSyncMode()) {
                    if (TextUtils.equals(item.getTitle(), getString(R.string.menu_sync))) {
                        GTaskSyncService.startSync(this);
                    } else {
                        GTaskSyncService.cancelSync(this);
                    }
                } else {
                    startPreferenceActivity();
                }
                return true;
            }
        }
        else if (item.getItemId() == R.id.menu_setting) {
            {
                startPreferenceActivity();
                return true;
            }
        }
        else if (item.getItemId() == R.id.menu_new_note) {
            {
                createNewNote();
                return true;
            }
        }
        else if (item.getItemId() == R.id.menu_search) {
            onSearchRequested();
            return true;
        }

        return true;
    }

    @Override
    public boolean onSearchRequested() {
        mSearchInput.requestFocus();
        ((InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE))
                .showSoftInput(mSearchInput, InputMethodManager.SHOW_IMPLICIT);
        return true;
    }

    private void exportNoteToText() {
        if (android.os.Build.VERSION.SDK_INT >= 23 && android.os.Build.VERSION.SDK_INT < 29
                && checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.WRITE_EXTERNAL_STORAGE}, 202);
            return;
        }
        new ExportTask(this).execute();
    }

    private static class ExportTask extends AsyncTask<Void, Void, Integer> {
        private final WeakReference<NotesListActivity> owner;
        private final BackupUtils backup;

        ExportTask(NotesListActivity activity) {
            owner = new WeakReference<>(activity);
            backup = BackupUtils.getInstance(activity.getApplicationContext());
        }

        @Override
        protected Integer doInBackground(Void... unused) {
            return backup.exportToText();
        }

        @Override
        protected void onPostExecute(Integer result) {
            NotesListActivity activity = owner.get();
            if (activity == null || activity.isFinishing()) return;
            int title = result == BackupUtils.STATE_SUCCESS ? R.string.success_sdcard_export
                    : R.string.failed_sdcard_export;
            String message = result == BackupUtils.STATE_SUCCESS
                    ? activity.getString(R.string.format_exported_file_location,
                            backup.getExportedTextFileName(), backup.getExportedTextFileDir())
                    : activity.getString(result == BackupUtils.STATE_SD_CARD_UNMOUONTED
                            ? R.string.error_sdcard_unmounted : R.string.error_sdcard_export);
            new AlertDialog.Builder(activity).setTitle(title).setMessage(message)
                    .setPositiveButton(android.R.string.ok, null).show();
        }
    }

    private boolean isSyncMode() {
        return NotesPreferenceActivity.getSyncAccountName(this).trim().length() > 0;
    }

    private void startPreferenceActivity() {
        Activity from = getParent() != null ? getParent() : this;
        Intent intent = new Intent(from, NotesPreferenceActivity.class);
        from.startActivityIfNeeded(intent, -1);
    }

    private class OnListItemClickListener implements OnItemClickListener {

        /**
         * 列表项点击：
         * 多选模式下切换选中状态（position 要减去 header 数量才对得上 adapter）；
         * 普通模式下文件夹进下一级，便签进编辑页。
         */
        public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
            if (view instanceof NotesListItem) {
                NoteItemData item = ((NotesListItem) view).getItemData();
                if (mNotesListAdapter.isInChoiceMode()) {
                    if (item.getType() == Notes.TYPE_NOTE) {
                        position = position - mNotesListView.getHeaderViewsCount();
                        mModeCallBack.onItemCheckedStateChanged(null, position, id,
                                !mNotesListAdapter.isSelectedItem(position));
                    }
                    return;
                }

                switch (mState) {
                    case NOTE_LIST:
                        if (item.getType() == Notes.TYPE_FOLDER
                                || item.getType() == Notes.TYPE_SYSTEM) {
                            openFolder(item);
                        } else if (item.getType() == Notes.TYPE_NOTE) {
                            openNode(item);
                        } else {
                            Log.e(TAG, "Wrong note type in NOTE_LIST");
                        }
                        break;
                    case SUB_FOLDER:
                    case CALL_RECORD_FOLDER:
                        if (item.getType() == Notes.TYPE_NOTE) {
                            openNode(item);
                        } else {
                            Log.e(TAG, "Wrong note type in SUB_FOLDER");
                        }
                        break;
                    default:
                        break;
                }
            }
        }

    }

    private void startQueryDestinationFolders(HashSet<Long> selectedIds) {
        String selection = NoteColumns.TYPE + "=? AND " + NoteColumns.PARENT_ID + "<>? AND " + NoteColumns.ID + "<>?";
        selection = (mState == ListEditState.NOTE_LIST) ? selection:
            "(" + selection + ") OR (" + NoteColumns.ID + "=" + Notes.ID_ROOT_FOLDER + ")";

        mBackgroundQueryHandler.startQuery(FOLDER_LIST_QUERY_TOKEN,
                selectedIds,
                Notes.CONTENT_NOTE_URI,
                FoldersListAdapter.PROJECTION,
                selection,
                new String[] {
                        String.valueOf(Notes.TYPE_FOLDER),
                        String.valueOf(Notes.ID_TRASH_FOLER),
                        String.valueOf(mCurrentFolderId)
                },
                NoteColumns.MODIFIED_DATE + " DESC");
    }

    /**
     * 长按列表项：
     * 便签 → 进入多选（ActionMode），并立刻选中当前项；
     * 文件夹 → 挂上文件夹专用的上下文菜单（重命名/查看/删除）。
     * <p>
     * 注意：文件夹分支是在这里临时 setOnCreateContextMenuListener，并返回 false
     * 让 ListView 继续处理长按；菜单是否真的弹出依赖后续分发，容易和多选互相干扰。
     */
    public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
        if (view instanceof NotesListItem) {
            mFocusNoteDataItem = ((NotesListItem) view).getItemData();
            if (mFocusNoteDataItem.getType() == Notes.TYPE_NOTE && !mNotesListAdapter.isInChoiceMode()) {
                if (mNotesListView.startActionMode(mModeCallBack) != null) {
                    mModeCallBack.onItemCheckedStateChanged(null, position, id, true);
                    mNotesListView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                    // 已完成长按选中，消费事件，避免抬手后触发点击取消勾选。
                    return true;
                } else {
                    Log.e(TAG, "startActionMode fails");
                }
            } else if (mFocusNoteDataItem.getType() == Notes.TYPE_FOLDER) {
                mNotesListView.setOnCreateContextMenuListener(mFolderOnCreateContextMenuListener);
            }
        }
        return false;
    }
}
