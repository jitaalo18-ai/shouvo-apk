package com.vaultsafe.mobile;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    private static final int BG=0xff0b1322, CARD=0xff172438, EDGE=0xff293b50, MINT=0xff5de2c3, TEXT=0xfff2f7fc, MUTED=0xff9db0c4, GOLD=0xffffc477;
    private static final int ACCESS=71, AUTH=72;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private VaultEngine engine;
    private List<VaultEngine.Entry> entries=new ArrayList<>();
    private LinearLayout root, list;
    private String filter="All", query="";
    private boolean busy, unlocked, authPending, accessPending, picker, first=true, foreground;
    private File location;
    private TextView status;
    private KeyguardManager keyguard;
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_SECURE,WindowManager.LayoutParams.FLAG_SECURE);
        keyguard=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);
        try {
            engine=new VaultEngine(new File(getNoBackupFilesDir(),"vault"),this::guard,
                f->MediaScannerConnection.scanFile(this,new String[]{f.getAbsolutePath()},null,null));
        }catch(IOException e){new AlertDialog.Builder(this).setTitle("Vault unavailable").setMessage(e.getMessage()).setPositiveButton("Close",(d,w)->finish()).show();}
    }
    @Override protected void onStart(){super.onStart();foreground=true;if(!authPending&&!accessPending&&!unlocked)authenticate();else if(unlocked&&!busy&&!picker)reload();}
    @Override protected void onStop(){foreground=false;super.onStop();if(!authPending&&!accessPending){unlocked=false;picker=false;location=null;query="";}}
    @Override protected void onDestroy(){super.onDestroy();worker.shutdown();}
    private void authenticate(){
        if(engine==null||authPending)return;
        if(!keyguard.isDeviceSecure()){unlocked=true;reload();return;}
        lockedScreen();
        Intent i=keyguard.createConfirmDeviceCredentialIntent("Unlock VaultSafe","Verify your device PIN, pattern or password");
        if(i!=null){authPending=true;startActivityForResult(i,AUTH);}else showError("Device lock is not available. Set up a screen lock and try again.");
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==AUTH){authPending=false;unlocked=result==RESULT_OK;if(unlocked)reload();else lockedScreen();}
        if(request==ACCESS){accessPending=false;if(unlocked){if(Environment.isExternalStorageManager())showPicker(Environment.getExternalStorageDirectory());else home();}else authenticate();}
    }
    private void guard(File f)throws IOException {
        if(!Environment.isExternalStorageManager())throw new IOException("Enable All files access in Android settings.");
        File actual=f.getCanonicalFile();
        for(File base:storageRoots()){
            String prefix=base.getCanonicalPath()+File.separator;
            String p=actual.getPath();
            if(p.startsWith(prefix)){
                String rel=p.substring(prefix.length());
                if(rel.equals("Android")||rel.startsWith("Android/data")||rel.startsWith("Android/obb")||rel.startsWith("Android/media")||rel.equals("DCIM")||rel.equals("Pictures")||rel.equals("Movies")||rel.equals("Download")||rel.equals("Music")||rel.equals("Documents"))
                    throw new IOException("Choose a file or a subfolder, not a system/top-level media directory.");
                return;
            }
        }
        throw new IOException("Only accessible shared-storage files and folders can be imported.");
    }
    private List<File> storageRoots(){
        List<File> out=new ArrayList<>();out.add(Environment.getExternalStorageDirectory());
        for(File f:getExternalFilesDirs(null))if(f!=null){File p=f;for(int i=0;i<4&&p!=null;i++)p=p.getParentFile();if(p!=null&&!out.contains(p)&&p.isDirectory())out.add(p);}
        return out;
    }
    private void requestAccess(){
        if(Environment.isExternalStorageManager()){showPicker(Environment.getExternalStorageDirectory());return;}
        new AlertDialog.Builder(this).setTitle("Allow file management")
            .setMessage("VaultSafe needs All files access to move selected files and folders out of Gallery and restore them to their original paths. Nothing is uploaded.")
            .setNegativeButton("Not now",null).setPositiveButton("Open settings",(d,w)->{
                try{accessPending=true;startActivityForResult(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName())),ACCESS);}
                catch(Exception e){accessPending=false;showError("Open Settings > Apps > Special access > All files access and enable VaultSafe.");}
            }).show();
    }
    private GradientDrawable bg(int c,int radius,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;
    }
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void setup(){
        root=column();root.setBackgroundColor(BG);root.setPadding(dp(18),dp(16),dp(18),dp(14));setContentView(root);
        root.setOnApplyWindowInsetsListener((v,insets)->{android.graphics.Insets i=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(dp(18)+i.left,dp(16)+i.top,dp(18)+i.right,dp(14)+i.bottom);return WindowInsets.CONSUMED;});
        root.requestApplyInsets();
    }
    private TextView label(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private void gap(LinearLayout l,int n){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(n)));}
    private void add(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(-1,-2));}
    private void weight(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    private TextView action(String text,boolean primary,Runnable run){
        TextView b=label(text,14,primary?BG:TEXT,true);b.setGravity(Gravity.CENTER);b.setMinHeight(dp(48));b.setPadding(dp(12),dp(9),dp(12),dp(9));b.setBackground(bg(primary?MINT:CARD,14,primary?0:EDGE));b.setClickable(true);b.setFocusable(true);b.setOnClickListener(v->{if(!busy)run.run();});return b;
    }
    private LinearLayout tile(){LinearLayout c=column();c.setPadding(dp(15),dp(13),dp(15),dp(13));c.setBackground(bg(CARD,18,EDGE));return c;}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void showError(String s){if(!isFinishing()&&foreground)new AlertDialog.Builder(this).setTitle("Action not completed").setMessage(s==null?"Unknown error":s).setPositiveButton("OK",null).show();}
    private String size(long n){if(n>=1073741824L)return String.format(Locale.US,"%.2f GB",n/1073741824d);if(n>=1048576)return String.format(Locale.US,"%.1f MB",n/1048576d);if(n>=1024)return String.format(Locale.US,"%.1f KB",n/1024d);return n+" B";}
    private void lockedScreen(){setup();root.setGravity(Gravity.CENTER);add(root,label("▣   VaultSafe",34,MINT,true));gap(root,12);add(root,label("Your private files are locked.",17,TEXT,false));gap(root,24);add(root,action("Unlock vault",true,this::authenticate));}
    private void reload(){
        if(busy||!unlocked||engine==null)return;
        try{entries=engine.list();}catch(Exception e){showError(e.getMessage());}
        home();
    }
    private void home(){
        if(!unlocked){lockedScreen();return;}picker=false;setup();
        LinearLayout head=row();LinearLayout brand=column();add(brand,label("▣  VaultSafe",28,TEXT,true));add(brand,label("PRIVATE FILE MANAGER",11,MINT,true));weight(head,brand);
        head.addView(action("Lock",false,()->{unlocked=false;lockedScreen();}));add(root,head);gap(root,16);
        int hidden=0, visible=0, recovery=0;long bytes=0;
        for(VaultEngine.Entry e:entries){if(e.state==VaultEngine.State.HIDDEN){hidden++;bytes+=e.bytes;}else if(e.state==VaultEngine.State.VISIBLE)visible++;else{recovery++;bytes+=e.bytes;}}
        LinearLayout hero=tile();add(hero,label("Your protected space",14,MUTED,false));gap(hero,5);
        add(hero,label(hidden+" hidden  ·  "+size(bytes),26,MINT,true));add(hero,label(visible+" visible  /  "+recovery+" needs recovery",13,TEXT,false));gap(hero,10);
        if(!keyguard.isDeviceSecure())add(hero,label("Set a device screen lock to protect app access.",12,GOLD,false));
        add(root,hero);gap(root,12);
        add(root,action("+  Import files or folders",true,this::requestAccess));gap(root,10);
        LinearLayout tabs=row();for(String f:new String[]{"All","Hidden","Visible","Recovery"}){TextView b=action(f,filter.equals(f),()->{filter=f;home();});LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(2),0,dp(2),0);tabs.addView(b,p);}add(root,tabs);gap(root,9);
        EditText search=new EditText(this);search.setSingleLine(true);search.setTextColor(TEXT);search.setHintTextColor(MUTED);search.setHint("Search your vault");search.setTextSize(15);search.setPadding(dp(14),dp(10),dp(14),dp(10));search.setBackground(bg(CARD,12,EDGE));search.setText(query);search.setInputType(android.text.InputType.TYPE_CLASS_TEXT);add(root,search);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int x){}public void onTextChanged(CharSequence s,int a,int b,int c){query=s.toString();renderList();}public void afterTextChanged(Editable e){}});
        gap(root,8);status=label("",12,MUTED,false);add(root,status);gap(root,6);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);list=column();scroll.addView(list);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        gap(root,8);add(root,action("Privacy & recovery guide",false,this::guide));renderList();
        if(first){first=false;new AlertDialog.Builder(this).setTitle("Welcome to VaultSafe").setMessage("Hidden items are moved into private app storage. Restore every hidden item before uninstalling VaultSafe or clearing its data, otherwise the hidden files will be lost. Cloud copies and existing backups are not affected.").setPositiveButton("I understand",null).show();}
    }
    private void renderList(){
        if(list==null||picker)return;list.removeAllViews();int shown=0;
        for(VaultEngine.Entry e:entries){
            boolean ok=filter.equals("All")||(filter.equals("Hidden")&&e.state==VaultEngine.State.HIDDEN)||(filter.equals("Visible")&&e.state==VaultEngine.State.VISIBLE)||(filter.equals("Recovery")&&(e.state==VaultEngine.State.HIDING||e.state==VaultEngine.State.RESTORING));
            if(!ok||!e.name().toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT)))continue;shown++;
            LinearLayout c=tile();String symbol=e.folder?"▰":"▤";
            add(c,label(symbol+"  "+e.name(),17,TEXT,true));gap(c,4);
            int color=e.state==VaultEngine.State.HIDDEN?MINT:e.state==VaultEngine.State.VISIBLE?MUTED:GOLD;
            add(c,label(e.state.name()+"  ·  "+size(e.bytes)+"  ·  "+e.count+" file"+(e.count==1?"":"s"),12,color,true));gap(c,3);
            TextView path=label(e.path,11,MUTED,false);path.setMaxLines(2);path.setEllipsize(TextUtils.TruncateAt.MIDDLE);add(c,path);gap(c,10);
            LinearLayout buttons=row();
            if(e.state==VaultEngine.State.VISIBLE){weight(buttons,action("Hide",true,()->confirmHide(e)));space(buttons);weight(buttons,action("Remove record",false,()->confirmForget(e)));}
            else if(e.state==VaultEngine.State.HIDDEN){weight(buttons,action("Unhide",true,()->confirmRestore(e)));space(buttons);weight(buttons,action("Details",false,()->details(e)));}
            else {weight(buttons,action(e.state==VaultEngine.State.HIDING?"Retry hide":"Retry restore",true,()->{if(e.state==VaultEngine.State.HIDING)confirmHide(e);else confirmRestore(e);}));space(buttons);weight(buttons,action("Unhide",false,()->confirmRestore(e)));}
            add(c,buttons);add(list,c);gap(list,9);
        }
        status.setText(shown+" item"+(shown==1?"":"s"));
        if(shown==0){LinearLayout c=tile();add(c,label(entries.isEmpty()?"No files yet":"No matching items",19,TEXT,true));gap(c,7);add(c,label(entries.isEmpty()?"Import a file or a full folder to get started.":"Try another filter or search.",14,MUTED,false));add(list,c);}
    }
    private void space(LinearLayout row){View v=new View(this);row.addView(v,new LinearLayout.LayoutParams(dp(8),1));}
    private void details(VaultEngine.Entry e){new AlertDialog.Builder(this).setTitle(e.name()).setMessage("Original location:\n"+e.path+"\n\n"+e.count+" files · "+size(e.bytes)+"\nState: "+e.state+"\n\nRestore before uninstalling or clearing app data.").setPositiveButton("Done",null).show();}
    private void guide(){new AlertDialog.Builder(this).setTitle("Privacy & recovery").setMessage("• Import a file or subfolder from shared storage.\n• Hide makes a verified private copy, then removes the public original.\n• Unhide restores to the original location without overwriting different files.\n• Recovery means a move was interrupted. Retry or unhide; keep VaultSafe installed.\n• Gallery updates may take a moment; external backups, duplicates and cloud copies are unaffected.\n• Private files are protected by Android app isolation and device encryption, not a separate vault password.\n• Uninstalling or clearing app data permanently removes hidden files.").setPositiveButton("Close",null).show();}
    private interface Work { void run()throws Exception; }
    private void work(String title,Work task){
        if(busy)return;busy=true;setup();root.setGravity(Gravity.CENTER);ProgressBar p=new ProgressBar(this);root.addView(p,new LinearLayout.LayoutParams(dp(48),dp(48)));gap(root,18);add(root,label(title,22,TEXT,true));gap(root,10);add(root,label("Verifying file contents. Keep VaultSafe installed and avoid editing the source files.",14,MUTED,false));
        worker.execute(()->{String error=null;try{task.run();}catch(Exception e){error=e.getMessage();if(error==null)error=e.getClass().getSimpleName();}String result=error;runOnUiThread(()->{
            busy=false;if(isFinishing()||isDestroyed())return;
            if(unlocked){reload();if(result==null)toast("Completed");else showError(result);}else if(foreground)authenticate();
        });});
    }
    private void confirmHide(VaultEngine.Entry e){new AlertDialog.Builder(this).setTitle("Hide "+e.name()+"?").setMessage("Move the item into VaultSafe and remove the shared-storage original only after verification. It will disappear from ordinary file managers and Gallery. Restore it before uninstalling the app.").setNegativeButton("Cancel",null).setPositiveButton("Hide",(d,w)->work("Hiding files…",()->engine.hide(e))).show();}
    private void confirmRestore(VaultEngine.Entry e){new AlertDialog.Builder(this).setTitle("Unhide "+e.name()+"?").setMessage("Restore to:\n"+e.path+"\n\nThis makes the files publicly visible again. Different existing files are never overwritten.").setNegativeButton("Cancel",null).setPositiveButton("Unhide",(d,w)->work("Restoring files…",()->engine.restore(e))).show();}
    private void confirmForget(VaultEngine.Entry e){new AlertDialog.Builder(this).setTitle("Remove tracking record?").setMessage("Your visible files remain on the phone. This only removes the item from VaultSafe.").setNegativeButton("Cancel",null).setPositiveButton("Remove",(d,w)->work("Removing record…",()->engine.forget(e))).show();}
    private void importItem(File f){
        try{guard(f);}catch(IOException e){showError(e.getMessage());return;}
        new AlertDialog.Builder(this).setTitle("Import "+f.getName()+"?").setMessage("Choose whether to hide it immediately or keep it visible as a tracked item.")
            .setNegativeButton("Cancel",null).setNeutralButton("Keep visible",(d,w)->work("Importing…",()->engine.register(f)))
            .setPositiveButton("Import & hide",(d,w)->work("Importing and hiding…",()->engine.hide(engine.register(f)))).show();
    }
    private void showPicker(File folder){
        if(!unlocked)return;if(!Environment.isExternalStorageManager()){requestAccess();return;}
        picker=true;location=folder;setup();
        LinearLayout top=row();weight(top,label("Import",28,TEXT,true));top.addView(action("Cancel",false,this::home));add(root,top);gap(root,9);
        add(root,label("Select a file or navigate to a subfolder.",14,MUTED,false));gap(root,8);
        LinearLayout paths=tile();add(paths,label(folder.getAbsolutePath(),13,MINT,true));gap(paths,8);LinearLayout buttons=row();
        List<File> roots=storageRoots();boolean atRoot=roots.stream().anyMatch(r->r.equals(folder));
        if(!atRoot){weight(buttons,action("↑  Parent",false,()->showPicker(folder.getParentFile())));space(buttons);weight(buttons,action("Import folder",true,()->importItem(folder)));}
        else {weight(buttons,action("Storage locations",false,()->{String[] names=roots.stream().map(File::getAbsolutePath).toArray(String[]::new);new AlertDialog.Builder(this).setTitle("Storage").setItems(names,(d,i)->showPicker(roots.get(i))).show();}));}
        add(paths,buttons);add(root,paths);gap(root,10);
        ScrollView scroll=new ScrollView(this);LinearLayout things=column();scroll.addView(things);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        File[] files=folder.listFiles();if(files==null){add(things,label("No access to this folder.",15,GOLD,false));return;}
        Arrays.sort(files,Comparator.<File,Boolean>comparing(File::isDirectory).reversed().thenComparing(File::getName,String.CASE_INSENSITIVE_ORDER));
        int shown=0;for(File f:files){
            if(f.getName().equals("Android")||f.getName().startsWith(".vaultsafe-"))continue;
            LinearLayout box=row();box.setPadding(dp(12),dp(6),dp(10),dp(6));box.setBackground(bg(CARD,12,EDGE));
            LinearLayout desc=column();TextView name=label((f.isDirectory()?"▰   ":"▤   ")+f.getName(),15,TEXT,true);add(desc,name);if(!f.isDirectory())add(desc,label(size(f.length()),12,MUTED,false));weight(box,desc);
            TextView open=action(f.isDirectory()?"Open":"Import",false,()->{if(f.isDirectory())showPicker(f);else importItem(f);});box.addView(open);desc.setOnClickListener(v->{if(f.isDirectory())showPicker(f);else importItem(f);});add(things,box);gap(things,7);shown++;
        }
        if(shown==0)add(things,label("Empty folder",15,MUTED,false));
    }
    @Override public void onBackPressed(){if(busy){toast("Please wait for the operation to finish.");return;}if(picker){if(storageRoots().contains(location))home();else showPicker(location.getParentFile());}else super.onBackPressed();}
}
