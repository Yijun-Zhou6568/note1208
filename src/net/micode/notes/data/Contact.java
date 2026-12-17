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

import android.content.Context;
import android.database.Cursor;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.ContactsContract.Data;
import android.telephony.PhoneNumberUtils;
import android.util.Log;

import java.util.HashMap;

/**
 * 按电话号码查询系统通讯录中的显示名称，并缓存已查询到的结果。
 * 只负责号码到姓名的查询，不负责编辑器中的号码识别或拨号。
 */
public class Contact {
    // 以传入号码为键缓存姓名；当前没有监听通讯录变化来清除缓存。
    private static HashMap<String, String> sContactCache;
    private static final String TAG = "Contact";

    // PHONE_NUMBERS_EQUAL 比较号码，MIME 条件限定电话号码记录。
    // min_match 缩小候选范围，字符串中的 + 在查询前替换为号码匹配值。
    private static final String CALLER_ID_SELECTION = "PHONE_NUMBERS_EQUAL(" + Phone.NUMBER
    + ",?) AND " + Data.MIMETYPE + "='" + Phone.CONTENT_ITEM_TYPE + "'"
    + " AND " + Data.RAW_CONTACT_ID + " IN "
            + "(SELECT raw_contact_id "
            + " FROM phone_lookup"
            + " WHERE min_match = '+')";

    /**
     * 返回号码匹配到的联系人姓名；未匹配或读取结果异常时返回 null。
     * 未获通讯录权限时返回 null，由调用者退回显示号码。
     */
    public static String getContact(Context context, String phoneNumber) {
        if(sContactCache == null) {
            sContactCache = new HashMap<String, String>();
        }

        // 命中缓存时直接返回，避免同一号码重复查询系统数据。
        if(sContactCache.containsKey(phoneNumber)) {
            return sContactCache.get(phoneNumber);
        }

        if (android.os.Build.VERSION.SDK_INT >= 23
                && context.checkSelfPermission(android.Manifest.permission.READ_CONTACTS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) return null;
        String selection = CALLER_ID_SELECTION.replace("+",
                PhoneNumberUtils.toCallerIDMinMatch(phoneNumber));
        Cursor cursor = null;
        try {
            cursor = context.getContentResolver().query(Data.CONTENT_URI,
                    new String[]{Phone.DISPLAY_NAME}, selection, new String[]{phoneNumber}, null);
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                sContactCache.put(phoneNumber, name);
                return name;
            }
            return null;
        } catch (SecurityException | IndexOutOfBoundsException e) {
            Log.w(TAG, "Contact lookup unavailable", e);
            return null;
        } finally {
            if (cursor != null) cursor.close();
        }
    }
}
