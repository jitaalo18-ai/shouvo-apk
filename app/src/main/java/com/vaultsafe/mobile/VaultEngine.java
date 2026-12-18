package com.vaultsafe.mobile;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;

/** Private, journaled move engine. Never overwrite an existing, non-identical public file. */
public final class VaultEngine {
    public enum State { VISIBLE, HIDING, HIDDEN, RESTORING }
    public static final class Entry {
        public final String id, path;
        public final boolean folder;
        public State state;
        public long bytes, count;
        Entry(String id, String path, boolean folder, State state, long bytes, long count) {
            this.id=id; this.path=path; this.folder=folder; this.state=state; this.bytes=bytes; this.count=count;
        }
        public String name() { return new File(path).getName(); }
    }
    public interface Listener { void fileChanged(File path); }
    public interface Guard { void check(File path) throws IOException; }
    private final File root;
    private final Guard guard;
    private final Listener listener;
    public VaultEngine(File root, Guard guard, Listener listener) throws IOException {
        this.root=root.getCanonicalFile(); this.guard=guard; this.listener=listener;
        if (!root.isDirectory() && !root.mkdirs()) throw new IOException("Cannot initialize private storage");
    }
    private File meta(Entry e) { return new File(root,e.id+".properties"); }
    private File dir(Entry e) { return new File(root,e.id); }
    public File payload(Entry e) { return new File(dir(e),"payload"); }
    public synchronized List<Entry> list() throws IOException {
        File[] files=root.listFiles((d,n)->n.endsWith(".properties"));
        if(files==null) throw new IOException("Cannot read vault");
        List<Entry> out=new ArrayList<>();
        for(File f:files) {
            Properties p=new Properties();
            try(InputStream in=new FileInputStream(f)){p.load(in);}
            String id=f.getName().replace(".properties","");
            out.add(new Entry(id,p.getProperty("path"),Boolean.parseBoolean(p.getProperty("folder")),
                State.valueOf(p.getProperty("state")),Long.parseLong(p.getProperty("bytes")),Long.parseLong(p.getProperty("count"))));
        }
        out.sort(Comparator.comparing(Entry::name,String.CASE_INSENSITIVE_ORDER)); return out;
    }
    private void save(Entry e) throws IOException {
        Properties p=new Properties(); p.setProperty("path",e.path); p.setProperty("folder",""+e.folder);
        p.setProperty("state",e.state.name()); p.setProperty("bytes",""+e.bytes); p.setProperty("count",""+e.count);
        File tmp=new File(root,e.id+".tmp");
        try(FileOutputStream out=new FileOutputStream(tmp)){p.store(out,null);out.getFD().sync();}
        Files.move(tmp.toPath(),meta(e).toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    }
    private void state(Entry e, State value) throws IOException {
        State prev=e.state; e.state=value; try{save(e);}catch(IOException x){e.state=prev;throw x;}
    }
    public synchronized Entry register(File path) throws IOException {
        safe(path); File f=path.getCanonicalFile(); guard.check(f);
        if(!f.exists())throw new IOException("Selected item no longer exists");
        for(Entry e:list()) {
            if(f.getPath().equals(e.path))return e;
            if(f.getPath().startsWith(e.path+File.separator)||e.path.startsWith(f.getPath()+File.separator))
                throw new IOException("Already tracked inside or around "+e.name());
        }
        long[] s=stats(f);
        Entry e=new Entry(UUID.randomUUID().toString(),f.getPath(),f.isDirectory(),State.VISIBLE,s[0],s[1]);save(e);return e;
    }
    private void check(Entry e) throws IOException { guard.check(new File(e.path)); }
    private static void safe(File f) throws IOException {
        if (!f.getAbsoluteFile().toPath().normalize().equals(f.getCanonicalFile().toPath()) || Files.isSymbolicLink(f.toPath()))
            throw new IOException("Symbolic links and redirected paths are not supported: "+f.getName());
    }
    private static File[] children(File f) throws IOException {
        File[] files=f.listFiles();if(files==null)throw new IOException("Cannot read "+f.getName());return files;
    }
    private static long[] stats(File f) throws IOException {
        safe(f); if(f.isFile())return new long[]{f.length(),1};
        if(!f.isDirectory())throw new IOException("Unsupported file: "+f.getName());
        long[] s={0,0};for(File c:children(f)){long[] a=stats(c);s[0]=Math.addExact(s[0],a[0]);s[1]=Math.addExact(s[1],a[1]);}return s;
    }
    private static byte[] hash(File f) throws IOException {
        safe(f);try {
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            try(InputStream in=new BufferedInputStream(new FileInputStream(f))){byte[] b=new byte[128*1024];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}
            return md.digest();
        }catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    private static boolean sameFile(File a,File b) throws IOException {
        safe(a);safe(b);return a.isFile()&&b.isFile()&&a.length()==b.length()&&MessageDigest.isEqual(hash(a),hash(b));
    }
    private static void compare(File a,File b) throws IOException {
        safe(a);safe(b);
        if(a.isDirectory()&&b.isDirectory()){
            File[] ac=children(a),bc=children(b);
            if(ac.length!=bc.length)throw new IOException("Folder changed during transfer: "+a.getName());
            for(File c:ac)compare(c,new File(b,c.getName()));
        }else if(!sameFile(a,b))throw new IOException("Verification failed: "+a.getName());
    }
    private static void copyFile(File from,File to,File staging) throws IOException {
        safe(from);safe(to);
        if(!from.isFile())throw new IOException("Source unavailable: "+from.getName());
        if(to.exists()) {if(sameFile(from,to))return;throw new IOException("Name conflict: "+to.getName());}
        File parent=to.getParentFile(); if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Cannot create destination");
        File tmp=File.createTempFile(".vaultsafe-", ".part",staging==null?parent:staging);
        try {
            try(InputStream in=new BufferedInputStream(new FileInputStream(from));FileOutputStream out=new FileOutputStream(tmp)){
                byte[] b=new byte[128*1024];int n;while((n=in.read(b))!=-1)out.write(b,0,n);out.getFD().sync();
            }
            if(!sameFile(from,tmp))throw new IOException("File changed or copy failed: "+from.getName());
            tmp.setLastModified(from.lastModified());
            Files.move(tmp.toPath(),to.toPath()); // no replacement
        }finally{if(tmp.exists())tmp.delete();}
    }
    private void copyTree(File from,File to,boolean announce,File staging) throws IOException {
        safe(from);safe(to);
        if(from.isDirectory()){
            if(to.exists()&&!to.isDirectory())throw new IOException("Name conflict: "+to.getName());
            if(!to.isDirectory()&&!to.mkdirs())throw new IOException("Cannot create directory "+to.getName());
            for(File f:children(from))copyTree(f,new File(to,f.getName()),announce,staging);
            to.setLastModified(from.lastModified());
        }else{copyFile(from,to,staging);if(announce)listener.fileChanged(to);}
    }
    private static void cleanup(File f) throws IOException {
        if(!f.exists())return;safe(f);if(f.isDirectory())for(File c:children(f))cleanup(c);
        if(!f.delete())throw new IOException("Could not remove temporary private copy: "+f.getName());
    }
    /** Verify remaining public files are identical to snapshot before deleting any. Missing files are allowed only after journaling. */
    private static void verifySubset(File src,File snapshot) throws IOException {
        safe(src);safe(snapshot);if(!src.exists())return;
        if(src.isDirectory()&&snapshot.isDirectory()){
            for(File c:children(src))verifySubset(c,new File(snapshot,c.getName()));
        }else if(!sameFile(src,snapshot))throw new IOException("Original changed or new file found: "+src.getName()+". Restore or move the conflicting file first.");
    }
    private void deleteVerified(File src,File snapshot) throws IOException {
        safe(src);safe(snapshot);if(!src.exists()){if(snapshot.isFile())listener.fileChanged(src);return;}
        if(src.isDirectory()&&snapshot.isDirectory()){
            for(File c:children(src))deleteVerified(c,new File(snapshot,c.getName()));
            if(!src.delete())throw new IOException("Folder not empty or read-only: "+src.getName());
        }else{
            if(!sameFile(src,snapshot))throw new IOException("Original changed: "+src.getName());
            if(!src.delete())throw new IOException("Cannot hide "+src.getName()+": grant all-files access");
            listener.fileChanged(src);
        }
    }
    private void scanTree(File snapshot,File original) throws IOException {
        if(snapshot.isDirectory())for(File c:children(snapshot))scanTree(c,new File(original,c.getName()));
        else listener.fileChanged(original);
    }
    public synchronized void hide(Entry e) throws IOException {
        check(e);File src=new File(e.path), snap=payload(e);
        if(e.state==State.HIDDEN)return;
        if(e.state==State.RESTORING)throw new IOException("Finish restoring this item first");
        if(e.state==State.VISIBLE){
            safe(src);if(!src.exists())throw new IOException("Original not found");
            if(e.folder!=src.isDirectory())throw new IOException("Original kind changed");
            long[] s=stats(src);
            if(root.getUsableSpace()<s[0]+1024*1024)throw new IOException("Not enough private storage to safely verify a copy");
            cleanup(dir(e));
            try{copyTree(src,snap,false,null);compare(src,snap);e.bytes=s[0];e.count=s[1];state(e,State.HIDING);}
            catch(IOException ex){if(e.state==State.VISIBLE)try{cleanup(dir(e));}catch(IOException ignored){}throw ex;}
        }
        if(!snap.exists())throw new IOException("Private snapshot unavailable; original will not be removed");
        verifySubset(src,snap);deleteVerified(src,snap);
        if(src.exists())throw new IOException("Original still exists");
        scanTree(snap,src);state(e,State.HIDDEN);
    }
    public synchronized void restore(Entry e) throws IOException {
        check(e);if(e.state==State.VISIBLE)return;
        File src=new File(e.path),snap=payload(e);
        if(!snap.exists())throw new IOException("Private snapshot unavailable");
        verifySubset(src,snap); // reject existing unknown or conflicting files
        state(e,State.RESTORING);
        // Public temporary files live in a per-entry hidden sibling directory, not inside
        // the restored tree, so a process interruption cannot make retry see a false conflict.
        File staging=new File(src.getParentFile(),".vaultsafe-restore-"+e.id);
        safe(staging);
        if(!staging.isDirectory()&&!staging.mkdirs())throw new IOException("Cannot create restore staging directory");
        clearRestoreTemps(staging);
        copyTree(snap,src,true,staging);compare(src,snap);
        clearRestoreTemps(staging);
        if(!staging.delete())throw new IOException("Cannot remove restore staging directory");
        state(e,State.VISIBLE);
        try{cleanup(dir(e));}catch(IOException ignored){/* retain verified redundant private bytes */}
    }
    private static void clearRestoreTemps(File staging)throws IOException {
        for(File f:children(staging)){
            safe(f);
            if(!f.isFile()||!f.getName().startsWith(".vaultsafe-")||!f.getName().endsWith(".part"))
                throw new IOException("Unexpected file in restore staging directory; move it away and retry.");
        }
        for(File f:children(staging))if(!f.delete())throw new IOException("Cannot remove interrupted restore temporary file");
    }
    public synchronized void forget(Entry e) throws IOException {
        if(e.state!=State.VISIBLE)throw new IOException("Unhide first to keep your files safe");
        cleanup(dir(e));if(!meta(e).delete())throw new IOException("Cannot remove tracking record");
    }
}
