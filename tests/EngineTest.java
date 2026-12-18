import com.vaultsafe.mobile.VaultEngine;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public class EngineTest {
    static void check(boolean value,String name){if(!value)throw new AssertionError(name);System.out.println("PASS "+name);}
    static void write(File f,String value)throws Exception{f.getParentFile().mkdirs();Files.writeString(f.toPath(),value);}
    static void fail(Throwing x,String label)throws Exception{try{x.run();throw new AssertionError("Expected failure: "+label);}catch(IOException e){System.out.println("PASS "+label+" ("+e.getMessage()+")");}}
    interface Throwing {void run()throws Exception;}
    public static void main(String[] args)throws Exception{
        File base=Files.createTempDirectory("vault-test").toFile(), shared=new File(base,"shared"), priv=new File(base,"private");shared.mkdir();
        List<File> events=new ArrayList<>();
        VaultEngine.Guard guard=f->{if(!f.getCanonicalPath().startsWith(shared.getCanonicalPath()+File.separator))throw new IOException("outside");};
        VaultEngine e=new VaultEngine(priv,guard,events::add);
        File folder=new File(shared,"Nested বাংলা");File image=new File(folder,"a.jpg"), child=new File(folder,"nested/x.txt"), empty=new File(folder,"empty");
        write(image,"photo data");write(child,"document contents");empty.mkdir();
        VaultEngine.Entry item=e.register(folder);
        check(item.folder&&item.count==2,"recursive import including Unicode");
        fail(()->e.register(child),"overlapping entry rejected");
        e.hide(item);
        check(!folder.exists()&&item.state==VaultEngine.State.HIDDEN,"folder removed from shared storage");
        check(Files.readString(new File(e.payload(item),"nested/x.txt").toPath()).equals("document contents"),"private nested content preserved");
        check(events.contains(image)&&events.contains(child),"media update callbacks");
        VaultEngine restarted=new VaultEngine(priv,guard,events::add);
        VaultEngine.Entry saved=restarted.list().get(0);
        check(saved.state==VaultEngine.State.HIDDEN,"hidden status persisted across restart");
        write(image,"different");
        fail(()->restarted.restore(saved),"restore conflict rejected");
        check(Files.readString(image.toPath()).equals("different")&&saved.state==VaultEngine.State.HIDDEN,"different existing file not overwritten");
        image.delete();folder.delete();restarted.restore(saved);
        check(image.exists()&&child.exists()&&empty.isDirectory()&&saved.state==VaultEngine.State.VISIBLE,"restore files and empty folder to original path");
        check(Files.readString(image.toPath()).equals("photo data"),"byte-exact restoration");
        restarted.hide(saved);restarted.restore(saved);check(image.exists(),"repeat hide and unhide");
        restarted.forget(saved);check(image.exists()&&restarted.list().isEmpty(),"forget leaves visible original");
        File one=new File(shared,"single.txt");write(one,"single");VaultEngine.Entry single=restarted.register(one);
        restarted.hide(single);fail(()->restarted.forget(single),"cannot remove hidden item record");
        restarted.restore(single);check(Files.readString(one.toPath()).equals("single"),"single-file round trip");
        File interruptedFolder=new File(shared,"interrupted");File a=new File(interruptedFolder,"a.txt"),b=new File(interruptedFolder,"b.txt");write(a,"a");write(b,"b");
        VaultEngine crashing=new VaultEngine(priv,guard,f->{throw new RuntimeException("simulated process stop");});
        VaultEngine.Entry interrupted=crashing.register(interruptedFolder);
        try{crashing.hide(interrupted);throw new AssertionError("expected stop");}catch(RuntimeException ex){}
        VaultEngine resumed=new VaultEngine(priv,guard,events::add);VaultEngine.Entry recover=resumed.list().stream().filter(x->x.name().equals("interrupted")).findFirst().get();
        check(recover.state==VaultEngine.State.HIDING,"interrupted hide retains recovery journal");
        resumed.restore(recover);check(a.exists()&&b.exists()&&recover.state==VaultEngine.State.VISIBLE,"partial hide recovered without loss");
        resumed.hide(recover);
        VaultEngine stopRestore=new VaultEngine(priv,guard,f->{throw new RuntimeException("simulated stop during restore");});
        VaultEngine.Entry recovering=stopRestore.list().stream().filter(x->x.name().equals("interrupted")).findFirst().get();
        try{stopRestore.restore(recovering);throw new AssertionError("expected restore stop");}catch(RuntimeException ex){}
        File staging=new File(shared,".vaultsafe-restore-"+recovering.id);
        write(new File(staging,".vaultsafe-test.part"),"unfinished temporary copy");
        VaultEngine retry=new VaultEngine(priv,guard,events::add);
        VaultEngine.Entry restoreRetry=retry.list().stream().filter(x->x.name().equals("interrupted")).findFirst().get();
        check(restoreRetry.state==VaultEngine.State.RESTORING,"interrupted restore journal persisted");
        retry.restore(restoreRetry);
        check(a.exists()&&b.exists()&&!staging.exists(),"interrupted restore staging recovered automatically");
        File broken=new File(shared,"missing.txt");write(broken,"x");VaultEngine.Entry missing=resumed.register(broken);broken.delete();
        fail(()->resumed.hide(missing),"missing original rejected");
        File link=new File(shared,"link");Files.createSymbolicLink(link.toPath(),one.toPath());fail(()->resumed.register(link),"symbolic links rejected");
        fail(()->resumed.register(new File(base,"outside")),"outside path rejected");
        System.out.println("ALL ENGINE TESTS PASSED");
    }
}
