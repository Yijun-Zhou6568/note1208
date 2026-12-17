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

import android.content.Context;
import android.text.format.DateUtils;
import android.view.View;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import net.micode.notes.R;
import net.micode.notes.data.Notes;
import net.micode.notes.tool.DataUtils;
import net.micode.notes.tool.ResourceParser.NoteItemBgResources;


/**
 * 便签列表中的一行视图。
 * <p>
 * 视图结构来自 {@code res/layout/note_item.xml}：标题、时间、提醒图标、多选框、
 * 通话便签的联系人姓名。由 {@link NotesListAdapter#bindView} 在列表复用时调用
 * {@link #bind} 重新填充内容，数据来自 {@link NoteItemData}（已把 Cursor 一行解析成对象）。
 * <p>
 * 注意：本类只负责显示，不处理点击和长按，交互由 {@code NotesListActivity} 统一处理。
 */
public class NotesListItem extends LinearLayout {
    private ImageView mAlert;
    private ImageView mCompleted;
    private TextView mTitle;
    private TextView mTime;
    private TextView mTag;
    private TextView mCallName;
    private NoteItemData mItemData;
    private CheckBox mCheckBox;

    public NotesListItem(Context context) {
        super(context);
        inflate(context, R.layout.note_item, this);
        mAlert = (ImageView) findViewById(R.id.iv_alert_icon);
        mCompleted = (ImageView) findViewById(R.id.iv_completed_icon);
        mTitle = (TextView) findViewById(R.id.tv_title);
        mTime = (TextView) findViewById(R.id.tv_time);
        mTag = (TextView) findViewById(R.id.tv_tag);
        mCallName = (TextView) findViewById(R.id.tv_name);
        mCheckBox = (CheckBox) findViewById(android.R.id.checkbox);
    }

    public void bind(Context context, NoteItemData data, boolean choiceMode, boolean checked) {
        if (choiceMode && data.getType() == Notes.TYPE_NOTE) {
            mCheckBox.setVisibility(View.VISIBLE);
            mCheckBox.setChecked(checked);
        } else {
            mCheckBox.setVisibility(View.GONE);
        }
        // D：完成的便签在标题左侧显示绿色对勾，文件夹/系统目录不显示
        boolean completed = data.getType() == Notes.TYPE_NOTE && data.isCompleted();
        mCompleted.setVisibility(completed ? View.VISIBLE : View.GONE);

        // 复用列表项时同时重置文字和可见性，防止文件夹显示上一条便签的标签。
        boolean hasTag = data.getType() == Notes.TYPE_NOTE
                && !android.text.TextUtils.isEmpty(data.getTagName());
        mTag.setText(hasTag ? context.getString(R.string.tag_current, data.getTagName()) : "");
        mTag.setVisibility(hasTag ? View.VISIBLE : View.GONE);
        mItemData = data;
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override
                public void onInitializeAccessibilityNodeInfo(View host,
                        android.view.accessibility.AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    if (mItemData.getType() == Notes.TYPE_NOTE && !choiceMode) {
                        info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
                                R.id.accessibility_toggle_completed, context.getString(R.string.accessibility_toggle_completed)));
                        info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
                                R.id.accessibility_delete_note, context.getString(R.string.menu_delete)));
                    }
                }

                @Override
                public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
                    if (mItemData.getType() == Notes.TYPE_NOTE && !choiceMode
                            && (action == R.id.accessibility_toggle_completed || action == R.id.accessibility_delete_note)) {
                        View parent = (View) getParent();
                        if (parent instanceof SwipeListView) {
                            ((SwipeListView) parent).performItemAction(NotesListItem.this,
                                    action == R.id.accessibility_delete_note);
                            return true;
                        }
                    }
                    return super.performAccessibilityAction(host, action, args);
                }
            });
        }
        if (data.getId() == Notes.ID_CALL_RECORD_FOLDER) {
            mCallName.setVisibility(View.GONE);
            mAlert.setVisibility(View.VISIBLE);
            mTitle.setTextAppearance(context, R.style.TextAppearancePrimaryItem);
            mTitle.setText(context.getString(R.string.folder_title_with_count,
                    context.getString(R.string.call_record_folder_name), data.getNotesCount()));
            mAlert.setImageResource(R.drawable.call_record);
        } else if (data.getParentId() == Notes.ID_CALL_RECORD_FOLDER) {
            mCallName.setVisibility(View.VISIBLE);
            mCallName.setText(data.getCallName());
            mTitle.setTextAppearance(context,R.style.TextAppearanceSecondaryItem);
            mTitle.setText(DataUtils.getFormattedSnippet(data.getSnippet()));
            if (data.hasAlert()) {
                mAlert.setImageResource(R.drawable.clock);
                mAlert.setVisibility(View.VISIBLE);
            } else {
                mAlert.setVisibility(View.GONE);
            }
        } else {
            mCallName.setVisibility(View.GONE);
            mTitle.setTextAppearance(context, R.style.TextAppearancePrimaryItem);

            if (data.getType() == Notes.TYPE_FOLDER) {
                mTitle.setText(context.getString(R.string.folder_title_with_count,
                        data.getSnippet(), data.getNotesCount()));
                mAlert.setVisibility(View.GONE);
            } else {
                mTitle.setText(DataUtils.getFormattedSnippet(data.getSnippet()));
                if (data.hasAlert()) {
                    mAlert.setImageResource(R.drawable.clock);
                    mAlert.setVisibility(View.VISIBLE);
                } else {
                    mAlert.setVisibility(View.GONE);
                }
            }
        }
        mTime.setText(DateUtils.getRelativeTimeSpanString(data.getModifiedDate()));

        setBackground(data);
    }

    /**
     * 根据便签在列表中的位置选择背景九宫格资源，保证圆角和分隔线在视觉上连续：
     * 单条 / 最后一条 / 第一条 / 紧跟文件夹的第一条 / 中间普通条，各用不同 drawable；
     * 文件夹另用一套背景。
     */
    private void setBackground(NoteItemData data) {
        int id = data.getBgColorId();
        if (data.getType() == Notes.TYPE_NOTE) {
            if (data.isSingle() || data.isOneFollowingFolder()) {
                setBackgroundResource(NoteItemBgResources.getNoteBgSingleRes(id));
            } else if (data.isLast()) {
                setBackgroundResource(NoteItemBgResources.getNoteBgLastRes(id));
            } else if (data.isFirst() || data.isMultiFollowingFolder()) {
                setBackgroundResource(NoteItemBgResources.getNoteBgFirstRes(id));
            } else {
                setBackgroundResource(NoteItemBgResources.getNoteBgNormalRes(id));
            }
        } else {
            setBackgroundResource(NoteItemBgResources.getFolderBgRes());
        }
    }

    public NoteItemData getItemData() {
        return mItemData;
    }
}
