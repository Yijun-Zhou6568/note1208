package net.micode.notes.tool;

import android.graphics.Typeface;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.BackgroundColorSpan;
import android.text.style.StyleSpan;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class RichTextUtilsTest {
    @Test public void fourFormatsToggleIndependently() {
        for (int f = 0; f < 4; f++) {
            SpannableStringBuilder text = new SpannableStringBuilder("abcdef");
            assertTrue(RichTextUtils.toggle(text, 1, 5, f));
            assertTrue(RichTextUtils.isApplied(text, 1, 5, f));
            RichTextUtils.toggle(text, 1, 5, f);
            assertFalse(RichTextUtils.isApplied(text, 1, 5, f));
            assertEquals("abcdef", text.toString());
        }
    }
    @Test public void partialRemovalKeepsBothSides() {
        for (int f = 0; f < 4; f++) {
            SpannableStringBuilder text = new SpannableStringBuilder("abcdef");
            RichTextUtils.toggle(text, 0, 6, f);
            RichTextUtils.toggle(text, 2, 4, f);
            assertTrue(RichTextUtils.isApplied(text, 0, 2, f));
            assertFalse(RichTextUtils.isApplied(text, 2, 4, f));
            assertTrue(RichTextUtils.isApplied(text, 4, 6, f));
        }
    }
    @Test public void mixedSelectionFillsAndThenRemoves() {
        SpannableStringBuilder text = new SpannableStringBuilder("abcdef");
        RichTextUtils.toggle(text, 0, 2, 0);
        RichTextUtils.toggle(text, 0, 5, 0);
        assertTrue(RichTextUtils.isApplied(text, 0, 5, 0));
        RichTextUtils.toggle(text, 0, 5, 0);
        assertEquals("", RichTextUtils.serialize(text));
    }
    @Test public void combinedStyleKeepsItalicWhenBoldRemoved() {
        SpannableStringBuilder text = new SpannableStringBuilder("abcdef");
        text.setSpan(new StyleSpan(Typeface.BOLD_ITALIC), 0, 6, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        RichTextUtils.toggle(text, 2, 4, 0);
        assertTrue(RichTextUtils.isApplied(text, 0, 6, 1));
        assertFalse(RichTextUtils.isApplied(text, 2, 4, 0));
        assertTrue(RichTextUtils.isApplied(text, 0, 2, 0));
    }
    @Test public void emptyOrInvalidSelectionDoesNothing() {
        SpannableStringBuilder text = new SpannableStringBuilder("abc");
        assertFalse(RichTextUtils.toggle(text, 1, 1, 0));
        assertFalse(RichTextUtils.toggle(text, -1, 2, 0));
        assertFalse(RichTextUtils.toggle(text, 0, 4, 0));
        assertFalse(RichTextUtils.toggle(text, 0, 2, 8));
        assertEquals("", RichTextUtils.serialize(text));
    }
    @Test public void overlappingFormatsRoundTripWithoutChangingLiteralText() {
        SpannableStringBuilder text = new SpannableStringBuilder("中文<b> & 😀\nabcdef");
        for (int f = 0; f < 4; f++) RichTextUtils.toggle(text, f, text.length() - f, f);
        String json = RichTextUtils.serialize(text);
        SpannableStringBuilder restored = RichTextUtils.restore(text.toString(), json);
        assertEquals(text.toString(), restored.toString());
        assertEquals(json, RichTextUtils.serialize(restored));
        for (int f = 0; f < 4; f++) assertTrue(RichTextUtils.isApplied(restored, f, text.length() - f, f));
    }
    @Test public void insertAndDeleteUpdateSavedRanges() {
        SpannableStringBuilder text = new SpannableStringBuilder("abcdef");
        RichTextUtils.toggle(text, 1, 5, 0);
        text.insert(3, "中");
        text.delete(0, 1);
        SpannableStringBuilder restored = RichTextUtils.restore(text.toString(), RichTextUtils.serialize(text));
        assertEquals("bc中def", restored.toString());
        assertTrue(RichTextUtils.isApplied(restored, 0, 5, 0));
        assertFalse(RichTextUtils.isApplied(restored, 5, 6, 0));
    }
    @Test public void highlightIsNotPersisted() {
        SpannableStringBuilder text = new SpannableStringBuilder("keyword");
        text.setSpan(new BackgroundColorSpan(1), 0, 7, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        assertEquals("", RichTextUtils.serialize(text));
        RichTextUtils.toggle(text, 0, 7, 0);
        SpannableStringBuilder restored = RichTextUtils.restore(text.toString(), RichTextUtils.serialize(text));
        assertEquals(0, restored.getSpans(0, 7, BackgroundColorSpan.class).length);
        assertTrue(restored.toString().contains("keyword"));
    }
    @Test public void legacyAndMalformedMetadataKeepBody() {
        String body = "<b>literal</b> & 中文";
        for (String meta : new String[]{null, "", "bad json", "{}", "{\"version\":2}"}) {
            assertEquals(body, RichTextUtils.restore(body, meta).toString());
            assertEquals("", RichTextUtils.serialize(RichTextUtils.restore(body, meta)));
        }
    }
    @Test public void invalidRangesIgnoredWithoutDroppingValidOnes() {
        String json = "{\"version\":1,\"ranges\":[[-1,2,0],[0,99,0],[0,2,9],[2,1,0],[0,2,2]]}";
        SpannableStringBuilder restored = RichTextUtils.restore("abc", json);
        assertTrue(RichTextUtils.isApplied(restored, 0, 2, 2));
        assertFalse(RichTextUtils.isApplied(restored, 0, 2, 0));
    }
}
