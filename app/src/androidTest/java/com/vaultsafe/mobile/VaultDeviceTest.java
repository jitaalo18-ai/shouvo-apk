package com.vaultsafe.mobile;
import android.content.Context;
import android.content.Intent;
import android.app.Instrumentation;
import android.view.View;
import android.view.ViewGroup;
import android.view.KeyEvent;
import android.widget.TextView;
import android.media.MediaScannerConnection;
import android.os.Environment;
import android.graphics.Bitmap;
import android.provider.MediaStore;
import android.database.Cursor;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.util.concurrent.*;
import static org.junit.Assert.*;
@RunWith(AndroidJUnit4.class)
public class VaultDeviceTest {
    private void scan(Context context,File f)throws Exception {
        CountDownLatch l=new CountDownLatch(1);
        MediaScannerConnection.scanFile(context,new String[]{f.getAbsolutePath()},null,(p,u)->l.countDown());
        assertTrue("media scanner timed out",l.await(25,TimeUnit.SECONDS));
    }
    private boolean indexed(Context c,File f){
        try(Cursor q=c.getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,new String[]{"_id"},"_data=?",new String[]{f.getAbsolutePath()},null)){return q!=null&&q.moveToFirst();}
    }
    @Test public void folderRoundTripAndGallery()throws Exception {
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assertTrue("All-files access not granted to target UID",Environment.isExternalStorageManager());
        File folder=new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),"VaultSafe-test-"+System.nanoTime());
        assertTrue(folder.mkdirs());File picture=new File(folder,"sample.jpg");
        Bitmap bm=Bitmap.createBitmap(32,32,Bitmap.Config.ARGB_8888);bm.eraseColor(0xffaabbcc);try(FileOutputStream out=new FileOutputStream(picture)){assertTrue(bm.compress(Bitmap.CompressFormat.JPEG,95,out));}bm.recycle();
        File nested=new File(folder,"nested");assertTrue(nested.mkdirs());File note=new File(nested,"note.txt");try(FileOutputStream out=new FileOutputStream(note)){out.write("test".getBytes());}
        scan(c,picture);assertTrue("initial gallery entry",indexed(c,picture));
        VaultEngine v=new VaultEngine(new File(c.getNoBackupFilesDir(),"test-"+System.nanoTime()),f->{},f->{try{scan(c,f);}catch(Exception ex){throw new RuntimeException(ex);}});
        VaultEngine.Entry e=v.register(folder);v.hide(e);
        assertFalse(folder.exists());assertEquals(VaultEngine.State.HIDDEN,e.state);
        assertFalse("hidden photo must not remain indexed",indexed(c,picture));
        v.restore(e);assertTrue(picture.exists());assertTrue(note.exists());assertTrue("photo restored to gallery",indexed(c,picture));
        v.forget(e);assertTrue(note.delete());assertTrue(nested.delete());assertTrue(picture.delete());assertTrue(folder.delete());scan(c,picture);
    }
    private TextView findText(View v,String value){
        if(v instanceof TextView&&((TextView)v).getText().toString().equals(value))return (TextView)v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){TextView t=findText(g.getChildAt(i),value);if(t!=null)return t;}}
        return null;
    }
    @Test public void opensDashboardAndPicker()throws Exception{
        Instrumentation ins=InstrumentationRegistry.getInstrumentation();
        Context c=ins.getTargetContext();
        MainActivity a=(MainActivity)ins.startActivitySync(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            ins.waitForIdleSync();ins.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);ins.waitForIdleSync();
            ins.runOnMainSync(()->{
                TextView importButton=findText(a.getWindow().getDecorView(),"+  Import files or folders");
                assertNotNull("Dashboard import button",importButton);assertTrue(importButton.performClick());
                assertNotNull("Picker cancel button",findText(a.getWindow().getDecorView(),"Cancel"));
                assertNotNull("Storage location button",findText(a.getWindow().getDecorView(),"Storage locations"));
            });
        }finally{ins.runOnMainSync(a::finish);}
    }
}
