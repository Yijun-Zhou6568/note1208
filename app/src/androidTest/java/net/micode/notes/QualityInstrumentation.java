package net.micode.notes;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.widget.ListView;
import net.micode.notes.data.Contact;
import net.micode.notes.data.Notes;
import net.micode.notes.tool.BackupUtils;
import net.micode.notes.ui.AlarmInitReceiver;
import net.micode.notes.ui.NotesListActivity;
import net.micode.notes.ui.NotesListItem;
import java.io.File;

/** Real-device regression for the quality cleanup. */
public class QualityInstrumentation extends Instrumentation {
    private int passed;
    private final StringBuilder log = new StringBuilder();
    private void check(String name, boolean ok) {
        if (!ok) throw new AssertionError(name);
        passed++; log.append("PASS ").append(name).append("\n");
    }
    private int completed(long id) {
        try (Cursor cursor = getTargetContext().getContentResolver().query(
                ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI,id),
                new String[]{"is_completed"},null,null,null)) {
            return cursor != null && cursor.moveToFirst() ? cursor.getInt(0) : -1;
        }
    }
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    @Override public void onStart() {
        Activity activity=null; long id=-1; int result=Activity.RESULT_OK;
        try {
            check("provider is private", !getTargetContext().getPackageManager()
                    .getProviderInfo(new android.content.ComponentName(getTargetContext(),
                            net.micode.notes.data.NotesProvider.class),0).exported);
            new AlarmInitReceiver().onReceive(getTargetContext(),new Intent("untrusted.action"));
            check("boot receiver ignores unrelated action",true);
            new AlarmInitReceiver().onReceive(getTargetContext(),null);
            check("boot receiver ignores null intent",true);
            check("contact without permission falls back",Contact.getContact(getTargetContext(),"123456789")==null);
            check("singular plural resource",getTargetContext().getResources().getQuantityString(
                    R.plurals.alert_message_delete_notes,1,1).length()>0);
            ContentValues values=new ContentValues();values.put("snippet","QUALITY-ACCESS-TEST");
            values.put("type",0);values.put("parent_id",0);
            id=ContentUris.parseId(getTargetContext().getContentResolver().insert(Notes.CONTENT_NOTE_URI,values));
            final long targetId=id;
            Intent intent=new Intent(getTargetContext(),NotesListActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity=startActivitySync(intent);waitForIdleSync();SystemClock.sleep(1500);
            final Activity owner=activity;
            final boolean[] accepted={false};
            runOnMainSync(() -> {
                ListView list=owner.findViewById(R.id.notes_list);
                for(int i=0;i<list.getChildCount();i++) {
                    View row=list.getChildAt(i);
                    if(row instanceof NotesListItem && ((NotesListItem)row).getItemData().getId()==targetId) {
                        accepted[0]=row.performAccessibilityAction(R.id.accessibility_toggle_completed,null);break;
                    }
                }
            });
            SystemClock.sleep(600);
            check("accessibility completion action accepted",accepted[0]);
            check("accessibility completion changes target",completed(id)==1);
            BackupUtils backup=BackupUtils.getInstance(getTargetContext());
            check("text export succeeds",backup.exportToText()==BackupUtils.STATE_SUCCESS);
            File file=new File(backup.getExportedTextFileDir(),backup.getExportedTextFileName());
            check("export file exists",file.isFile() && file.length()>0);
            check("export uses app documents",file.getCanonicalPath().startsWith(
                    getTargetContext().getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS).getCanonicalPath()));
        } catch(Throwable failure) {result=Activity.RESULT_CANCELED;log.append("FAIL ").append(failure).append("\n");}
        finally {
            if(activity!=null){final Activity a=activity;runOnMainSync(a::finish);}
            if(id>0)getTargetContext().getContentResolver().delete(ContentUris.withAppendedId(Notes.CONTENT_NOTE_URI,id),null,null);
        }
        Bundle output=new Bundle();output.putString("stream",log+"Passed: "+passed+"\n");finish(result,output);
    }
}
