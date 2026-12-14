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

import android.net.Uri;
/**
 * 定义数据访问约定：Provider 标识、访问 URI、表字段和数据类型。
 * 此处仅声明常量，实际建表和读写由数据库管理类及 NotesProvider 完成。
 */
public class Notes {
    // 与清单中 NotesProvider 的 authorities 保持一致。
    public static final String AUTHORITY = "micode_notes";
    public static final String TAG = "Notes";
    // note 表的记录类型，不能与桌面组件类型混用。
    public static final int TYPE_NOTE     = 0;
    public static final int TYPE_FOLDER   = 1;
    public static final int TYPE_SYSTEM   = 2;

    /**
     * 系统目录使用的固定 ID。
     * {@link Notes#ID_ROOT_FOLDER} 表示默认根目录。
     * {@link Notes#ID_TEMPARAY_FOLDER} 表示移动便签时使用的临时目录。
     * {@link Notes#ID_CALL_RECORD_FOLDER} 存放通话便签。
     */
    public static final int ID_ROOT_FOLDER = 0;
    public static final int ID_TEMPARAY_FOLDER = -1;
    public static final int ID_CALL_RECORD_FOLDER = -2;
    public static final int ID_TRASH_FOLER = -3;

    // 页面和组件通过 Intent 传递参数时共用的键名，不是数据库字段。
    public static final String INTENT_EXTRA_ALERT_DATE = "net.micode.notes.alert_date";
    public static final String INTENT_EXTRA_BACKGROUND_ID = "net.micode.notes.background_color_id";
    public static final String INTENT_EXTRA_WIDGET_ID = "net.micode.notes.widget_id";
    public static final String INTENT_EXTRA_WIDGET_TYPE = "net.micode.notes.widget_type";
    public static final String INTENT_EXTRA_FOLDER_ID = "net.micode.notes.folder_id";
    public static final String INTENT_EXTRA_CALL_DATE = "net.micode.notes.call_date";

    // 桌面组件类型：未关联、2×2 和 4×4。
    public static final int TYPE_WIDGET_INVALIDE      = -1;
    public static final int TYPE_WIDGET_2X            = 0;
    public static final int TYPE_WIDGET_4X            = 1;

    /** data 表使用的记录类型，与具体数据类的单条记录 MIME 类型一致。 */
    public static class DataConstants {
        public static final String NOTE = TextNote.CONTENT_ITEM_TYPE;
        public static final String CALL_NOTE = CallNote.CONTENT_ITEM_TYPE;
    }

    /**
     * 便签和文件夹的统一访问地址。
     */
    public static final Uri CONTENT_NOTE_URI = Uri.parse("content://" + AUTHORITY + "/note");

    /**
     * 正文及附加数据的统一访问地址。
     */
    public static final Uri CONTENT_DATA_URI = Uri.parse("content://" + AUTHORITY + "/data");

    /** 标签列表地址，单条标签在末尾追加编号。 */
    public static final Uri CONTENT_TAG_URI = Uri.parse("content://" + AUTHORITY + "/tag");
    public static final long TAG_NONE = 0;

    public interface TagColumns {
        String ID = "_id";
        String NAME = "name";
    }

    /** note 表字段；便签、文件夹和系统目录共用。 */
    public interface NoteColumns {
        /** 标签编号，0 表示无标签。 */
        String TAG_ID = "tag_id";

        /**
         * 本表记录的唯一 ID；note 表和 data 表的 ID 分别管理。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String ID = "_id";

        /**
         * 所属父目录的 ID。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String PARENT_ID = "parent_id";

        /**
         * 记录的创建时间，使用毫秒时间戳。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String CREATED_DATE = "created_date";

        /**
         * 最近修改时间，使用毫秒时间戳。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String MODIFIED_DATE = "modified_date";


        /**
         * 提醒时间，0 表示未设置提醒。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String ALERTED_DATE = "alert_date";

        /**
         * 文件夹名称，或由触发器从正文同步的便签文本。
         * <P> 类型：TEXT </P>
         */
        public static final String SNIPPET = "snippet";

        /**
         * 便签关联的桌面组件 ID。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String WIDGET_ID = "widget_id";

        /**
         * 便签关联的桌面组件类型。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String WIDGET_TYPE = "widget_type";

        /**
         * 背景颜色编号，由资源映射取得实际颜色和图片。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String BG_COLOR_ID = "bg_color_id";

        /**
         * 是否包含附件的标记。
         * <P> 类型：INTEGER </P>
         */
        public static final String HAS_ATTACHMENT = "has_attachment";

        /**
         * 文件夹包含的条目数，由相关触发器维护。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String NOTES_COUNT = "notes_count";

        /**
         * 记录类型，对应便签、普通文件夹或系统目录。
         * <P> 类型：INTEGER </P>
         */
        public static final String TYPE = "type";

        /**
         * 上次同步使用的 ID。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String SYNC_ID = "sync_id";

        /**
         * 本地是否发生修改的标记。
         * <P> 类型：INTEGER </P>
         */
        public static final String LOCAL_MODIFIED = "local_modified";

        /**
         * 移入临时目录前的所属目录 ID。
         * <P> 类型：INTEGER </P>
         */
        public static final String ORIGIN_PARENT_ID = "origin_parent_id";

        /**
         * 关联的远端 Google 任务 ID。
         * <P> 类型：TEXT </P>
         */
        public static final String GTASK_ID = "gtask_id";

        /**
         * 单条便签的版本字段，与数据库结构版本及应用版本号不同。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String VERSION = "version";

        /**
         * 便签是否已完成（D 的快捷手势功能新增字段）
         * <P> Type: INTEGER (0 = 未完成, 1 = 已完成) </P>
         */
        public static final String IS_COMPLETED = "is_completed";
    }

    /** data 表字段；note_id 指向所属便签，扩展字段按 MIME 类型解释。 */
    public interface DataColumns {
        /**
         * 本表记录的唯一 ID；note 表和 data 表的 ID 分别管理。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String ID = "_id";

        /**
         * 数据记录的 MIME 类型，用于区分正文与通话附加数据。
         * <P> 类型：TEXT </P>
         */
        public static final String MIME_TYPE = "mime_type";

        /**
         * 所属便签的 note._id，通过该字段关联两张表。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String NOTE_ID = "note_id";

        /**
         * 记录的创建时间，使用毫秒时间戳。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String CREATED_DATE = "created_date";

        /**
         * 最近修改时间，使用毫秒时间戳。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String MODIFIED_DATE = "modified_date";

        /**
         * 数据内容；普通文本记录在此保存正文。
         * <P> 类型：TEXT </P>
         */
        public static final String CONTENT = "content";


        /**
         * 整数扩展字段，含义由 {@link #MIME_TYPE} 对应的数据类型决定。
         * <P> 类型：INTEGER </P>
         */
        public static final String DATA1 = "data1";

        /**
         * 整数扩展字段，含义由 {@link #MIME_TYPE} 对应的数据类型决定。
         * <P> 类型：INTEGER </P>
         */
        public static final String DATA2 = "data2";

        /**
         * 文本扩展字段，含义由 {@link #MIME_TYPE} 对应的数据类型决定。
         * <P> 类型：TEXT </P>
         */
        public static final String DATA3 = "data3";

        /**
         * 文本扩展字段，含义由 {@link #MIME_TYPE} 对应的数据类型决定。
         * <P> 类型：TEXT </P>
         */
        public static final String DATA4 = "data4";

        /**
         * 文本扩展字段，含义由 {@link #MIME_TYPE} 对应的数据类型决定。
         * <P> 类型：TEXT </P>
         */
        public static final String DATA5 = "data5";
    }

    /** 普通文本的数据约定，正文仍存放在 data 表中。 */
    public static final class TextNote implements DataColumns {
        /**
         * 文本模式复用 data1 字段。
         * <p>整数：1 为清单模式，0 为普通文本模式。</p>
         */
        public static final String MODE = DATA1;

        /** B 富文本 JSON 区间；沿用已有 TEXT 列，无需数据库升级。合并时由 A 核对字段分配。 */
        public static final String RICH_TEXT = DATA5;

        public static final int MODE_CHECK_LIST = 1;

        public static final String CONTENT_TYPE = "vnd.android.cursor.dir/text_note";

        public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/text_note";

        public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY + "/text_note");
    }

    /** 通话附加数据的字段映射，不表示单独创建了一张通话表。 */
    public static final class CallNote implements DataColumns {
        /**
         * 通话时间，复用 data1 字段，使用毫秒时间戳。
         * <P> 类型：INTEGER（Java 中可用 long 读取） </P>
         */
        public static final String CALL_DATE = DATA1;

        /**
         * 电话号码，复用 data3 字段。
         * <P> 类型：TEXT </P>
         */
        public static final String PHONE_NUMBER = DATA3;

        public static final String CONTENT_TYPE = "vnd.android.cursor.dir/call_note";

        public static final String CONTENT_ITEM_TYPE = "vnd.android.cursor.item/call_note";

        public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY + "/call_note");
    }
}
