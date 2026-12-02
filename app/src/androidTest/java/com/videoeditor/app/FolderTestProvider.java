package com.videoeditor.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import java.io.*;
import java.nio.*;
import java.util.*;

/** Test-only provider uses Java: its separate APK process has no app Kotlin runtime. */
public class FolderTestProvider extends ContentProvider {
    private File root() { return new File(getContext().getFilesDir(), "folder_fixture"); }
    @Override public boolean onCreate() { reset(); return true; }
    private void reset() {
        root().mkdirs();
        try {
            for (String name : new String[]{"image_test.png", "portrait_test.mp4"}) {
                try (InputStream in = getContext().getAssets().open(name);
                     OutputStream out = new FileOutputStream(new File(root(), name))) {
                    byte[] buffer = new byte[8192]; int n;
                    while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                }
            }
            int samples = 8000;
            ByteBuffer b = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN);
            b.put("RIFF".getBytes("US-ASCII")).putInt(36 + samples * 2);
            b.put("WAVEfmt ".getBytes("US-ASCII")).putInt(16);
            b.putShort((short)1).putShort((short)1).putInt(8000).putInt(16000).putShort((short)2).putShort((short)16);
            b.put("data".getBytes("US-ASCII")).putInt(samples * 2);
            for (int i=0; i<samples; i++) b.putShort((short)(Math.sin(i * .3) * 5000));
            try (OutputStream out = new FileOutputStream(new File(root(), "sound.wav"))) { out.write(b.array()); }
            try (OutputStream out = new FileOutputStream(new File(root(), "bad.mp4"))) { out.write("invalid".getBytes("US-ASCII")); }
        } catch (IOException e) { throw new IllegalStateException("Cannot prepare folder fixtures", e); }
    }
    @Override public Bundle call(String method, String arg, Bundle extras) {
        if ("reset".equals(method)) { reset(); return new Bundle(); }
        if ("remove_sources".equals(method)) {
            File[] files = root().listFiles();
            if (files != null) for (File file : files) file.delete();
            root().delete(); return new Bundle();
        }
        return super.call(method, arg, extras);
    }
    private String mime(String id) {
        if (Arrays.asList("root","nested","denied","empty","bulk").contains(id)) return DocumentsContract.Document.MIME_TYPE_DIR;
        if (id.startsWith("image")) return "image/png";
        if (id.equals("sound")) return "audio/wav";
        if (id.equals("text")) return "text/plain";
        return "video/mp4";
    }
    private String name(String id) {
        if (id.startsWith("image")) return id + ".png";
        if (id.equals("sound")) return "sound.wav";
        if (id.equals("text")) return "notes.txt";
        return id + ".mp4";
    }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        String id = DocumentsContract.getDocumentId(uri);
        List<String> ids = new ArrayList<>();
        if (!"children".equals(uri.getLastPathSegment())) ids.add(id);
        else if (id.equals("denied")) throw new SecurityException("Fixture denied");
        else if (id.equals("root")) ids.addAll(Arrays.asList("image1","image2","image3","video","sound","text","bad","nested","denied","image1"));
        else if (id.equals("nested")) ids.addAll(Arrays.asList("image4","root"));
        else if (id.equals("bulk")) for (int i=1; i<=55; i++) ids.add("image" + i);
        String[] cols = projection == null ? new String[]{"document_id","_display_name","mime_type","_size","flags"} : projection;
        MatrixCursor cursor = new MatrixCursor(cols);
        for (String item : ids) {
            Object[] row = new Object[cols.length];
            for (int i=0; i<cols.length; i++) {
                switch (cols[i]) {
                    case "document_id": row[i]=item; break;
                    case "_display_name": row[i]=name(item); break;
                    case "mime_type": row[i]=mime(item); break;
                    case "_size": row[i]=0L; break;
                    case "flags": row[i]=0; break;
                }
            }
            cursor.addRow(row);
        }
        return cursor;
    }
    @Override public String getType(Uri uri) { return mime(DocumentsContract.getDocumentId(uri)); }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String id=DocumentsContract.getDocumentId(uri);
        String name=id.startsWith("image") ? "image_test.png" : id.equals("video") ? "portrait_test.mp4" : id.equals("sound") ? "sound.wav" : "bad.mp4";
        return ParcelFileDescriptor.open(new File(root(),name), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
