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

package net.micode.notes.gtask.data;

import android.database.Cursor;

import org.json.JSONObject;

/**
 * 远端同步实体的抽象基类，对应 Google Tasks 里的一个"任务"或一个"任务列表"。
 * <p>
 * 子类（{@link Task}、{@link TaskList}、{@link MetaData}）负责本地 JSON 与远端 JSON 的互转；
 * 同步方向由 {@link #getSyncAction(Cursor)} 决定，返回值使用本类的 SYNC_ACTION_* 常量。
 * 九个常量实际分成三类：新增（本地/远端）、删除（本地/远端）、更新（本地/远端/冲突/无变化）。
 */
public abstract class Node {
    public static final int SYNC_ACTION_NONE = 0;

    public static final int SYNC_ACTION_ADD_REMOTE = 1;

    public static final int SYNC_ACTION_ADD_LOCAL = 2;

    public static final int SYNC_ACTION_DEL_REMOTE = 3;

    public static final int SYNC_ACTION_DEL_LOCAL = 4;

    public static final int SYNC_ACTION_UPDATE_REMOTE = 5;

    public static final int SYNC_ACTION_UPDATE_LOCAL = 6;

    public static final int SYNC_ACTION_UPDATE_CONFLICT = 7;

    public static final int SYNC_ACTION_ERROR = 8;

    private String mGid;

    private String mName;

    private long mLastModified;

    private boolean mDeleted;

    public Node() {
        mGid = null;
        mName = "";
        mLastModified = 0;
        mDeleted = false;
    }

    public abstract JSONObject getCreateAction(int actionId);

    public abstract JSONObject getUpdateAction(int actionId);

    /** 用远端 JSON 覆盖当前对象（拉取方向） */
    public abstract void setContentByRemoteJSON(JSONObject js);

    /** 用本地 JSON 覆盖当前对象（推送方向） */
    public abstract void setContentByLocalJSON(JSONObject js);

    /** 把对象内容转成本地数据库使用的 JSON 结构 */
    public abstract JSONObject getLocalJSONFromContent();

    /**
     * 比较远端节点与本地一行数据，返回本次应该执行的同步动作。
     * 具体比较逻辑（修改时间、LOCAL_MODIFIED 标记）在子类里实现。
     */
    public abstract int getSyncAction(Cursor c);

    public void setGid(String gid) {
        this.mGid = gid;
    }

    public void setName(String name) {
        this.mName = name;
    }

    public void setLastModified(long lastModified) {
        this.mLastModified = lastModified;
    }

    public void setDeleted(boolean deleted) {
        this.mDeleted = deleted;
    }

    public String getGid() {
        return this.mGid;
    }

    public String getName() {
        return this.mName;
    }

    public long getLastModified() {
        return this.mLastModified;
    }

    public boolean getDeleted() {
        return this.mDeleted;
    }

}
