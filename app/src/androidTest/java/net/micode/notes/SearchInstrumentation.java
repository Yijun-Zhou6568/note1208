package net.micode.notes;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.Instrumentation.ActivityMonitor;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.EditText;
import android.widget.ListView;
import android.view.View;
import net.micode.notes.tool.NoteSearchQuery;
import net.micode.notes.ui.NotesListActivity;
import net.micode.notes.data.Notes;
import java.util.ArrayList;
import java.io.File;
import java.io.FileOutputStream;

/** Dependency-free tests using real Android SQLite and a real list Activity. */
public class SearchInstrumentation extends Instrumentation {
    private int passed;
    private final StringBuilder report = new StringBuilder();
    private Activity activity;
    private final ArrayList<Long> fixtureIds = new ArrayList<Long>();

    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    private void check(String name, boolean value) {
        if (!value) throw new AssertionError(name);
        passed++;
        report.append("PASS " + name + "\n");
    }

    private String ids(SQLiteDatabase db, long folder, String keyword, String tag, String[] args) {
        NoteSearchQuery query = NoteSearchQuery.build(folder, keyword, tag, args);
        Cursor c = db.query("note", new String[] {"_id"}, query.selection, query.args, null, null, "_id");
        ArrayList<Long> ids = new ArrayList<Long>();
        try { while (c.moveToNext()) ids.add(c.getLong(0)); } finally { c.close(); }
        return ids.toString();
    }

    private void sqlTests() {
        SQLiteDatabase db = SQLiteDatabase.create(null);
        try {
            db.execSQL("CREATE TABLE note (_id INTEGER PRIMARY KEY, type INTEGER, parent_id INTEGER, notes_count INTEGER, snippet TEXT, tag_id INTEGER)");
            Object[][] rows = {
                {1,0,0,0,"Hello 学习 100% foo_bar C:\\tmp O'Reilly",1},
                {2,0,10,0,"hello 工作",2}, {3,0,0,0,"unrelated",1},
                {4,0,-3,0,"hello trash",1}, {5,0,-1,0,"hello temporary",1},
                {6,1,0,2,"hello folder",1}, {7,0,0,0,"√ hello □ task",2},
                {8,0,0,0,"100x fooXbar",2}, {9,0,0,0,"<b>literal HTML</b>",1},
                {10,1,0,1,"work",2}, {-2,2,0,1,"calls",null},
                {11,0,-2,0,"hello call",2}
            };
            for (Object[] row : rows) db.execSQL("INSERT INTO note VALUES (?,?,?,?,?,?)", row);
            check("null keyword normalization", NoteSearchQuery.normalize(null).equals(""));
            check("blank root preserves folders", ids(db,0,"  ",null,null).equals("[-2, 1, 3, 6, 7, 8, 9, 10]"));
            check("case and cross-folder scope", ids(db,0,"  HELLO  ",null,null).equals("[1, 2, 7, 11]"));
            check("Chinese body", ids(db,0,"学习",null,null).equals("[1]"));
            check("no matches", ids(db,0,"absent",null,null).equals("[]"));
            check("literal percent", ids(db,0,"100%",null,null).equals("[1]"));
            check("literal underscore", ids(db,0,"foo_bar",null,null).equals("[1]"));
            check("literal backslash", ids(db,0,"C:\\tmp",null,null).equals("[1]"));
            check("literal quote", ids(db,0,"O'Reilly",null,null).equals("[1]"));
            check("SQL injection text", ids(db,0,"' OR 1=1 --",null,null).equals("[]"));
            check("keyword AND tag", ids(db,0,"hello","tag_id=?",new String[]{"1"}).equals("[1]"));
            check("clear keyword keeps tag", ids(db,0,"","tag_id=?",new String[]{"1"}).equals("[1, 3, 9]"));
            check("tag predicate OR stays scoped", ids(db,0,"hello","tag_id=? OR tag_id=?",new String[]{"1","2"}).equals("[1, 2, 7, 11]"));
            check("subfolder keyword", ids(db,10,"hello",null,null).equals("[2]"));
            check("subfolder clear", ids(db,10,"",null,null).equals("[2]"));
            check("subfolder tag AND keyword", ids(db,10,"hello","tag_id=?",new String[]{"1"}).equals("[]"));
            check("checklist markers hidden", ids(db,0,"√",null,null).equals("[]"));
            check("literal HTML not stripped", ids(db,0,"<b>",null,null).equals("[9]"));
            db.execSQL("UPDATE note SET snippet='changed' WHERE _id=1");
            check("edited body refreshed", ids(db,0,"学习",null,null).equals("[]"));
        } finally { db.close(); }
    }

    private long seed(String body) {
        ContentValues note = new ContentValues();
        note.put("snippet",body); note.put("type",0); note.put("parent_id",0);
        long id = ContentUris.parseId(getTargetContext().getContentResolver().insert(Notes.CONTENT_NOTE_URI,note));
        fixtureIds.add(id);
        ContentValues data = new ContentValues();
        data.put("note_id",id); data.put("mime_type",Notes.TextNote.CONTENT_ITEM_TYPE); data.put("content",body);
        getTargetContext().getContentResolver().insert(Notes.CONTENT_DATA_URI,data);
        return id;
    }

    private void main(Runnable action) { runOnMainSync(action); waitForIdleSync(); }
    private void keyword(final String value) {
        main(new Runnable() { public void run() {
            ((EditText) activity.findViewById(R.id.search_input)).setText(value);
        }});
        SystemClock.sleep(600); waitForIdleSync();
    }
    private int count() {
        final int[] count = {0};
        main(new Runnable() { public void run() {
            count[0] = ((ListView)activity.findViewById(R.id.notes_list)).getAdapter().getCount()-1;
        }}); return count[0];
    }
    private void screenshot(String name) throws Exception {
        File dir = getTargetContext().getExternalFilesDir("c-evidence"); dir.mkdirs();
        FileOutputStream stream = new FileOutputStream(new File(dir,name+".png"));
        try { getUiAutomation().takeScreenshot().compress(android.graphics.Bitmap.CompressFormat.PNG,100,stream); }
        finally { stream.close(); }
    }
    private void uiTests() throws Exception {
        final long first = seed("CSEARCH Hello 学习 100% foo_bar O'Reilly");
        seed("CSEARCH hello 工作");
        Intent launch = new Intent(getTargetContext(),NotesListActivity.class);
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity = startActivitySync(launch); waitForIdleSync();
        keyword("CSEARCH"); check("UI realtime input",count()==2); screenshot("01-keyword");
        keyword("csearch HELLO"); check("UI ASCII case",count()==2);
        keyword("100%"); check("UI literal percent",count()==1); screenshot("02-literal-percent");
        keyword("foo_bar"); check("UI literal underscore",count()==1);
        keyword("O'Reilly"); check("UI quote",count()==1);
        keyword("CSEARCH-absent"); check("UI no result count",count()==0);
        final boolean[] visible={false};
        main(new Runnable(){public void run(){visible[0]=activity.findViewById(R.id.search_empty).getVisibility()==View.VISIBLE;}});
        check("UI empty message visible",visible[0]); screenshot("03-no-results");
        main(new Runnable(){public void run(){
            EditText input=(EditText)activity.findViewById(R.id.search_input);
            input.setText("CSEARCH-absent"); input.setText("CSEARCH");
        }}); SystemClock.sleep(600); waitForIdleSync();
        check("UI rapid input latest wins",count()==2);
        main(new Runnable(){public void run(){activity.findViewById(R.id.search_clear).performClick();}});
        SystemClock.sleep(600); check("UI clear restores list",count()>=2);
        // A can supply its real schema here; this exercises the live integration hook.
        main(new Runnable(){public void run(){((NotesListActivity)activity).setTagFilter("_id=?",new String[]{String.valueOf(first)});}});
        keyword("CSEARCH"); check("UI predicate AND keyword",count()==1); screenshot("04-predicate-hook");
        main(new Runnable(){public void run(){((NotesListActivity)activity).setTagFilter(null,null);}});
        keyword("CSEARCH"); check("UI cancel predicate preserves keyword",count()==2);
        ContentValues update=new ContentValues(); update.put("snippet","changed");
        getTargetContext().getContentResolver().update(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI,first),update,null,null);
        SystemClock.sleep(700); waitForIdleSync(); check("UI observer re-applies filter",count()==1);
        final long[] resultId={0};
        main(new Runnable(){public void run(){resultId[0]=((ListView)activity.findViewById(R.id.notes_list)).getAdapter().getItemId(0);}});
        check("UI filtered result stable ID",resultId[0]==fixtureIds.get(1));
        ActivityMonitor editMonitor=addMonitor("net.micode.notes.ui.NoteEditActivity",null,false);
        main(new Runnable(){public void run(){
            ListView list=(ListView)activity.findViewById(R.id.notes_list);
            list.performItemClick(list.getChildAt(0),0,list.getAdapter().getItemId(0));
        }});
        final Activity editor=waitForMonitorWithTimeout(editMonitor,5000);
        check("UI opens filtered note",editor!=null);
        main(new Runnable(){public void run(){((EditText)editor.findViewById(R.id.note_edit_view)).setText("edited away"); editor.finish();}});
        SystemClock.sleep(700); waitForIdleSync();
        check("UI edit save return refilters",count()==0);
        Cursor saved=getTargetContext().getContentResolver().query(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI,resultId[0]),new String[]{"snippet"},null,null,null);
        try{check("UI edit persisted via trigger",saved.moveToFirst() && saved.getString(0).equals("edited away"));}finally{saved.close();}
        removeMonitor(editMonitor);
        ActivityMonitor restoreMonitor=addMonitor("net.micode.notes.ui.NotesListActivity",null,false);
        main(new Runnable(){public void run(){activity.recreate();}});
        Activity restored=waitForMonitorWithTimeout(restoreMonitor,5000);
        check("UI activity recreation",restored!=null);
        activity=restored; SystemClock.sleep(700); waitForIdleSync();
        final String[] restoredText={null};
        main(new Runnable(){public void run(){restoredText[0]=((EditText)activity.findViewById(R.id.search_input)).getText().toString();}});
        check("UI keyword restored","CSEARCH".equals(restoredText[0]));
        check("UI restored result filtered",count()==0);
        removeMonitor(restoreMonitor);
    }

    private void batchRefresh() throws Exception {
        android.content.ContentResolver resolver = getTargetContext().getContentResolver();
        ContentValues folder = new ContentValues();
        folder.put("snippet", "VerifyMoveFolder"); folder.put("type", Notes.TYPE_FOLDER); folder.put("parent_id", 0);
        long dest = ContentUris.parseId(resolver.insert(Notes.CONTENT_NOTE_URI, folder));
        fixtureIds.add(dest);
        long first = seed("VerifyBatch One"), second = seed("VerifyBatch Two"), other = seed("Unselected note");
        keyword("VerifyBatch");
        check("batch search returns the two intended notes", count() == 2);
        openBatchMenu(R.id.move);
        awaitNode("VerifyMoveFolder", null, false);
        triggerBatchRefresh(other, "VerifyBatch added by refresh");
        awaitNode("VerifyMoveFolder", null, true);
        check("move after refresh preserves both original IDs and excludes the new match",
                await(() -> parentOf(first) == dest && parentOf(second) == dest && parentOf(other) == 0));
        ContentValues root = new ContentValues(); root.put("parent_id", 0);
        resolver.update(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, first), root, null, null);
        resolver.update(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, second), root, null, null);
        triggerBatchRefresh(other, "Independent note");
        keyword("VerifyBatch");
        check("delete search returns the two intended notes", count() == 2);
        openBatchMenu(R.id.delete);
        awaitNode(null, "android:id/button2", false);
        triggerBatchRefresh(other, "VerifyBatch added for cancel");
        awaitNode(null, "android:id/button2", true);
        check("cancel after refresh leaves all records intact", parentOf(first) == 0 && parentOf(second) == 0 && parentOf(other) == 0);
        triggerBatchRefresh(other, "Independent note");
        keyword("VerifyBatch");
        openBatchMenu(R.id.delete);
        awaitNode(null, "android:id/button1", false);
        triggerBatchRefresh(other, "VerifyBatch added for delete");
        awaitNode(null, "android:id/button1", true);
        check("delete after refresh applies to the original IDs only", await(() -> parentOf(first) == Long.MIN_VALUE
                && parentOf(second) == Long.MIN_VALUE && parentOf(other) == 0));
    }

    private void openBatchMenu(final int command) throws Exception {
        java.lang.reflect.Field field = NotesListActivity.class.getDeclaredField("mModeCallBack");
        field.setAccessible(true);
        Object mode = field.get(activity);
        java.lang.reflect.Field action = mode.getClass().getDeclaredField("mActionMode");
        action.setAccessible(true);
        main(() -> {
            ListView list = (ListView) activity.findViewById(R.id.notes_list);
            ((NotesListActivity)activity).onItemLongClick(list, list.getChildAt(0), 0, list.getAdapter().getItemId(0));
            ((net.micode.notes.ui.NotesListAdapter)((android.widget.HeaderViewListAdapter)list.getAdapter()).getWrappedAdapter()).selectAll(true);
            try { ((android.view.ActionMode)action.get(mode)).getMenu().performIdentifierAction(command, 0); }
            catch (IllegalAccessException error) { throw new AssertionError(error); }
        });
    }

    private void triggerBatchRefresh(long other, String body) {
        ContentValues v = new ContentValues(); v.put("snippet", body);
        getTargetContext().getContentResolver().update(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, other), v, null, null);
        if (!await(() -> {
            boolean[] enabled = {false};
            main(() -> enabled[0] = activity.findViewById(R.id.search_input).isEnabled());
            return enabled[0];
        })) throw new AssertionError("list refresh did not complete");
    }

    private long parentOf(long id) {
        try (Cursor c = getTargetContext().getContentResolver().query(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI, id),
                new String[] {"parent_id"}, null, null, null)) {
            return c != null && c.moveToFirst() ? c.getLong(0) : Long.MIN_VALUE;
        }
    }

    private boolean await(java.util.concurrent.Callable<Boolean> check) {
        long deadline = SystemClock.uptimeMillis() + 5000;
        do {
            try { if (check.call()) return true; }
            catch (Exception error) { throw new AssertionError(error); }
            SystemClock.sleep(75);
        } while (SystemClock.uptimeMillis() < deadline);
        return false;
    }

    private void awaitNode(String text, String id, boolean click) {
        if (!await(() -> {
            android.view.accessibility.AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
            if (root == null) return false;
            java.util.List<android.view.accessibility.AccessibilityNodeInfo> matches = text != null
                    ? root.findAccessibilityNodeInfosByText(text) : root.findAccessibilityNodeInfosByViewId(id);
            if (matches.isEmpty()) return false;
            if (!click) return true;
            for (android.view.accessibility.AccessibilityNodeInfo node : matches) {
                while (node != null) {
                    if (node.isClickable() && node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)) return true;
                    node = node.getParent();
                }
            }
            return false;
        })) throw new AssertionError("dialog target not found: " + (text == null ? id : text));
    }

    @Override public void onStart() {
        Bundle result = new Bundle(); int code=Activity.RESULT_OK;
        try { sqlTests(); uiTests(); batchRefresh(); }
        catch(Throwable failure) { code=Activity.RESULT_CANCELED; report.append("FAIL "+failure+"\n");
            java.io.StringWriter trace=new java.io.StringWriter(); failure.printStackTrace(new java.io.PrintWriter(trace)); report.append(trace); }
        finally {
            if(activity!=null) main(new Runnable(){public void run(){activity.finish();}});
            for(long id:fixtureIds) getTargetContext().getContentResolver().delete(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI,id),null,null);
        }
        result.putString("stream",report+"Passed: "+passed+"\n"); finish(code,result);
    }
}
