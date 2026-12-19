package com.videoeditor.app;
import android.content.*;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import java.io.*;
public class ExportTestProvider extends ContentProvider {
    private File dir(){File d=new File(getContext().getCacheDir(),"exports");d.mkdirs();return d;}
    private File file(String name){
        if(!name.matches("V62(Red|Yellow)( \\([0-9]+\\))?\\.mp4"))throw new IllegalArgumentException(name);
        return new File(dir(),name);
    }
    public boolean onCreate(){return true;}
    public Bundle call(String method,String arg,Bundle extras){
        Bundle b=new Bundle();
        if("reset".equals(method)){for(File f:dir().listFiles())f.delete();return b;}
        if(!"android:createDocument".equals(method))throw new IllegalArgumentException(method);
        String name=extras.getString(DocumentsContract.Document.COLUMN_DISPLAY_NAME);
        try{if(!file(name).createNewFile())throw new IllegalArgumentException("duplicate");}
        catch(IOException e){throw new IllegalArgumentException(e);}
        b.putParcelable("uri",DocumentsContract.buildDocumentUri("com.videoeditor.app.test.exports",name));
        return b;
    }
    public MatrixCursor query(Uri uri,String[] p,String s,String[] a,String o){
        MatrixCursor c=new MatrixCursor(new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME});
        for(String n:dir().list())c.addRow(new Object[]{n});
        return c;
    }
    public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        return ParcelFileDescriptor.open(file(DocumentsContract.getDocumentId(uri)),ParcelFileDescriptor.parseMode(mode));
    }
    public String getType(Uri uri){return "video/mp4";}
    public Uri insert(Uri uri,ContentValues v){return null;}
    public int update(Uri uri,ContentValues v,String s,String[] a){return 0;}
    public int delete(Uri uri,String s,String[] a){return 0;}
}
