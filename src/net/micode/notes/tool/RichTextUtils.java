/*
 * Copyright (c) 2026, The MiCode Open Source Community
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may obtain a copy at http://www.apache.org/licenses/LICENSE-2.0
 * Unless required by law or agreed to in writing, software is distributed
 * on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND.
 */
package net.micode.notes.tool;

import android.graphics.Typeface;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.StrikethroughSpan;
import android.text.style.StyleSpan;
import android.text.style.UnderlineSpan;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** 选区格式与持久化。正文始终为纯文本，样式只保存 UTF-16 区间，不保存搜索高亮和链接。 */
public final class RichTextUtils {
    public static final int BOLD = 0;
    public static final int ITALIC = 1;
    public static final int UNDERLINE = 2;
    public static final int STRIKE = 3;

    private RichTextUtils() {
    }

    private static boolean matches(Object span, int format) {
        if (format == BOLD || format == ITALIC) {
            int style = format == BOLD ? Typeface.BOLD : Typeface.ITALIC;
            return span instanceof StyleSpan && (((StyleSpan) span).getStyle() & style) != 0;
        }
        return format == UNDERLINE ? span instanceof UnderlineSpan
                : format == STRIKE && span instanceof StrikethroughSpan;
    }

    private static Object makeSpan(int format) {
        switch (format) {
            case BOLD: return new StyleSpan(Typeface.BOLD);
            case ITALIC: return new StyleSpan(Typeface.ITALIC);
            case UNDERLINE: return new UnderlineSpan();
            case STRIKE: return new StrikethroughSpan();
            default: throw new IllegalArgumentException("Unknown format: " + format);
        }
    }

    private static void add(Spannable text, int start, int end, int format) {
        if (start < end) {
            text.setSpan(makeSpan(format), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    /** 仅当整个选区均有该格式时返回 true；混合选区再次点击会补齐格式。 */
    public static boolean isApplied(Spanned text, int start, int end, int format) {
        if (start < 0 || end <= start || end > text.length() || format < BOLD || format > STRIKE) {
            return false;
        }
        int covered = start;
        Object[] spans = text.getSpans(start, end, Object.class);
        while (covered < end) {
            int next = covered;
            for (Object span : spans) {
                if (matches(span, format) && text.getSpanStart(span) <= covered) {
                    next = Math.max(next, text.getSpanEnd(span));
                }
            }
            if (next == covered) return false;
            covered = next;
        }
        return true;
    }

    /** 拆分跨选区的 Span，保留两侧及其他格式；兼容 BOLD_ITALIC 组合 Span。 */
    public static boolean toggle(Spannable text, int start, int end, int format) {
        if (start < 0 || end <= start || end > text.length() || format < BOLD || format > STRIKE) {
            return false;
        }
        boolean remove = isApplied(text, start, end, format);
        for (Object span : text.getSpans(start, end, Object.class)) {
            int from = text.getSpanStart(span);
            int to = text.getSpanEnd(span);
            if (!matches(span, format) || from >= end || to <= start) continue;
            text.removeSpan(span);
            if (span instanceof StyleSpan) {
                int other = format == BOLD ? ITALIC : BOLD;
                if (matches(span, other)) add(text, from, to, other);
            }
            add(text, from, Math.min(start, to), format);
            add(text, Math.max(end, from), to, format);
        }
        if (!remove) add(text, start, end, format);
        return true;
    }

    /** 归并相邻/重叠的同类区间，使重复保存结果稳定。无样式用空串兼容旧便签。 */
    public static String serialize(Spanned text) {
        JSONArray ranges = new JSONArray();
        for (int format = BOLD; format <= STRIKE; format++) {
            int start = -1;
            int position = 0;
            while (position < text.length()) {
                int next = text.nextSpanTransition(position, text.length(), Object.class);
                boolean applied = isApplied(text, position, next, format);
                if (applied && start < 0) start = position;
                if (!applied && start >= 0) {
                    ranges.put(new JSONArray().put(start).put(position).put(format));
                    start = -1;
                }
                position = next;
            }
            if (start >= 0) ranges.put(new JSONArray().put(start).put(text.length()).put(format));
        }
        if (ranges.length() == 0) return "";
        try {
            return new JSONObject().put("version", 1).put("ranges", ranges).toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 损坏/未知版本的元数据回退为原正文；越界区间忽略，绝不吞掉用户文字。 */
    public static SpannableStringBuilder restore(String content, String metadata) {
        SpannableStringBuilder text = new SpannableStringBuilder(content == null ? "" : content);
        if (metadata == null || metadata.length() == 0) return text;
        try {
            JSONObject json = new JSONObject(metadata);
            if (json.optInt("version") != 1) return text;
            JSONArray ranges = json.getJSONArray("ranges");
            for (int i = 0; i < ranges.length(); i++) {
                JSONArray range = ranges.optJSONArray(i);
                if (range == null || range.length() != 3) continue;
                int start = range.optInt(0, -1);
                int end = range.optInt(1, -1);
                int format = range.optInt(2, -1);
                if (start >= 0 && start < end && end <= text.length()
                        && format >= BOLD && format <= STRIKE) {
                    add(text, start, end, format);
                }
            }
        } catch (JSONException ignored) {
            // 元数据无效不影响正文读取。
        }
        return text;
    }
}
