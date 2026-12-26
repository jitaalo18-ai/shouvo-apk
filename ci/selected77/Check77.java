// Nock Nock 0.77 selected export checks. Standalone JVM/ART harness.
// Mirrors the selection and routing methods with test doubles for the editor and media.
import java.util.*;
class ExportSpeed {}
class AudioFx {}
class Clip{public long getTimelineEndMs(){return TimelineStartMs+getDurationMs();}public Clip group(Clip child){Children=java.util.Arrays.asList(child,new Clip("second",Track,100));return this;}String Id; public String getId(){return Id;}Track Track; public Track getTrack(){return Track;}MediaKind Kind; public MediaKind getKind(){return Kind;}String SourceUri; public String getSourceUri(){return SourceUri;}String MimeType; public String getMimeType(){return MimeType;}String Name; public String getName(){return Name;}Long LibraryItemId; public Long getLibraryItemId(){return LibraryItemId;}long SourceDurationMs; public long getSourceDurationMs(){return SourceDurationMs;}long SourceStartMs; public long getSourceStartMs(){return SourceStartMs;}long SourceEndMs; public long getSourceEndMs(){return SourceEndMs;}long TimelineStartMs; public long getTimelineStartMs(){return TimelineStartMs;}boolean HasAudio; public boolean getHasAudio(){return HasAudio;}float Aspect; public float getAspect(){return Aspect;}int Layer; public int getLayer(){return Layer;}float PosX; public float getPosX(){return PosX;}float PosY; public float getPosY(){return PosY;}float Scale; public float getScale(){return Scale;}float Rotation; public float getRotation(){return Rotation;}float StretchX; public float getStretchX(){return StretchX;}float StretchY; public float getStretchY(){return StretchY;}boolean Selected; public boolean getSelected(){return Selected;}java.util.List<Clip> Children; public java.util.List<Clip> getChildren(){return Children;}String Text; public String getText(){return Text;}String Style; public String getStyle(){return Style;}String CaptionTiming; public String getCaptionTiming(){return CaptionTiming;}AudioFx Audio; public AudioFx getAudio(){return Audio;}public Clip(String Id,Track Track,MediaKind Kind,String SourceUri,String MimeType,String Name,Long LibraryItemId,long SourceDurationMs,long SourceStartMs,long SourceEndMs,long TimelineStartMs,boolean HasAudio,float Aspect,int Layer,float PosX,float PosY,float Scale,float Rotation,float StretchX,float StretchY,boolean Selected,java.util.List<Clip> Children,String Text,String Style,String CaptionTiming,AudioFx Audio){this.Id=Id;this.Track=Track;this.Kind=Kind;this.SourceUri=SourceUri;this.MimeType=MimeType;this.Name=Name;this.LibraryItemId=LibraryItemId;this.SourceDurationMs=SourceDurationMs;this.SourceStartMs=SourceStartMs;this.SourceEndMs=SourceEndMs;this.TimelineStartMs=TimelineStartMs;this.HasAudio=HasAudio;this.Aspect=Aspect;this.Layer=Layer;this.PosX=PosX;this.PosY=PosY;this.Scale=Scale;this.Rotation=Rotation;this.StretchX=StretchX;this.StretchY=StretchY;this.Selected=Selected;this.Children=Children;this.Text=Text;this.Style=Style;this.CaptionTiming=CaptionTiming;this.Audio=Audio;}public Clip copy(String Id,Track Track,MediaKind Kind,String SourceUri,String MimeType,String Name,Long LibraryItemId,long SourceDurationMs,long SourceStartMs,long SourceEndMs,long TimelineStartMs,boolean HasAudio,float Aspect,int Layer,float PosX,float PosY,float Scale,float Rotation,float StretchX,float StretchY,boolean Selected,java.util.List<Clip> Children,String Text,String Style,String CaptionTiming,AudioFx Audio){return new Clip(Id,Track,Kind,SourceUri,MimeType,Name,LibraryItemId,SourceDurationMs,SourceStartMs,SourceEndMs,TimelineStartMs,HasAudio,Aspect,Layer,PosX,PosY,Scale,Rotation,StretchX,StretchY,Selected,Children,Text,Style,CaptionTiming,Audio);}public Clip(String id,Track t,long length){Id=id;Track=t;SourceUri=id;Kind=MediaKind.VIDEO;SourceEndMs=length;HasAudio=true;Audio=new AudioFx();Style="orig";}public boolean isCompound(){return Children!=null;}public long getDurationMs(){return SourceEndMs-SourceStartMs;} }
class Timeline{public Clip getSelected(){return l.get(1);}java.util.List<Clip> l;public Timeline(java.util.List<Clip> data){l=data;}public java.util.List<Clip> getClips(){return l;}}
enum Track {MAIN,OVERLAY,SFX}
enum MediaKind {VIDEO,IMAGE,AUDIO}
class EditorController{
 public Timeline current,out; public Set<String> picked;public String msg;
 public Timeline getTimeline(){return current;}public Set<String> getMultiPick(){return picked;}
 public void setMessage(String s){msg=s;}
 public void export(ExportSpeed s){out=Export77.deliver(this);}
}

class Export77 {
 static final Map<EditorController,Request> requests=new WeakHashMap<>();
 static final ThreadLocal<Request> active=new ThreadLocal<>();
 static class Request {
  final Timeline original,output;
  final Set<String> ids;
  Request(Timeline source,Set<String> picked){
   original=source;ids=picked==null?null:new HashSet<>(picked);
   output=ids==null?source:selection(source,ids);
  }
 }
 static Clip slice(Clip c,String id,Track track,long at,long start,long end){
  return c.copy(id,track,c.getKind(),c.getSourceUri(),c.getMimeType(),c.getName(),c.getLibraryItemId(),c.getSourceDurationMs(),start,end,at,c.getHasAudio(),c.getAspect(),c.getLayer(),c.getPosX(),c.getPosY(),c.getScale(),c.getRotation(),c.getStretchX(),c.getStretchY(),false,c.getChildren(),c.getText(),c.getStyle(),c.getCaptionTiming(),c.getAudio());
 }
 static Timeline selection(Timeline source,Set<String> ids){
  if(ids==null||ids.isEmpty())throw new IllegalArgumentException("Select clips first");
  List<Clip> main=new ArrayList<>(),other=new ArrayList<>(),out=new ArrayList<>();
  Set<String> missing=new HashSet<>(ids);
  for(Clip c:source.getClips())if(missing.remove(c.getId())){
   if(c.getDurationMs()<=0)throw new IllegalArgumentException("Check clip duration");
   (c.getTrack()==Track.MAIN?main:other).add(c);
  }
  if(!missing.isEmpty())throw new IllegalArgumentException("Selection changed. Select clips again");
  if(main.isEmpty())for(Iterator<Clip> it=other.iterator();it.hasNext();){
   Clip c=it.next();if(c.getTrack()==Track.OVERLAY){main.add(c);it.remove();}
  }
  if(main.isEmpty())throw new IllegalArgumentException("Select at least one video or image");
  main.sort(Comparator.comparingLong(Clip::getTimelineStartMs));
  List<long[]> ranges=new ArrayList<>();long at=0;
  for(Clip c:main){
   out.add(slice(c,c.getId(),Track.MAIN,at,c.getSourceStartMs(),c.getSourceEndMs()));
   long s=c.getTimelineStartMs(),e=c.getTimelineEndMs();
   long[] prev=ranges.isEmpty()?null:ranges.get(ranges.size()-1);
   if(prev!=null&&prev[1]==s)prev[1]=e;else ranges.add(new long[]{s,e,at});
   at+=c.getDurationMs();
  }
  for(Clip c:other){
   int parts=0;
   for(long[] r:ranges){
    long s=Math.max(c.getTimelineStartMs(),r[0]),e=Math.min(c.getTimelineEndMs(),r[1]);
    if(s>=e)continue;
    long start=c.getSourceStartMs()+(s-c.getTimelineStartMs());
    out.add(slice(c,parts++==0?c.getId():UUID.randomUUID().toString(),c.getTrack(),r[2]+s-r[0],start,start+e-s));
   }
   if(parts==0)throw new IllegalArgumentException("Selected layer is outside the selected video");
  }
  return new Timeline(out);
 }
 public static Timeline preview(EditorController ctl){
  Request r=requests.get(ctl);return r!=null&&r.ids!=null?r.output:ctl.getTimeline();
 }
 public static Timeline deliver(EditorController ctl){
  Request r=active.get();return r!=null&&r.ids!=null?r.output:ctl.getTimeline();
 }
 public static void confirm(EditorController ctl,ExportSpeed speed){
  Request r=requests.remove(ctl);
  if(r==null||(r.ids!=null&&(ctl.getTimeline()!=r.original||!r.ids.equals(ctl.getMultiPick())))){
   ctl.setMessage("Selection changed. Open Export again");return;
  }
  active.set(r);
  try{ctl.export(speed);}finally{active.remove();}
 }
 }
public class Check77{
 static Clip clip(String id,Track track,long pos,long length){
  return Export77.slice(new Clip(id,track,length+123),id,track,pos,123,length+123);
 }
 static void check(boolean ok){if(!ok)throw new AssertionError();}
 public static void main(String[] args){
  Random rnd=new Random(77); EditorController ctl=new EditorController();
  for(int i=0;i<10000;i++){
   List<Clip> src=new ArrayList<>(),expected=new ArrayList<>();Set<String> ids=new LinkedHashSet<>();
   int n=1+rnd.nextInt(18);long pos=0;
   for(int j=0;j<n;j++){
    int len=120+rnd.nextInt(10000);String id="c"+j; Clip c=clip(id,Track.MAIN,pos,len);
    if(j%3==0)c.group(new Clip("nested",Track.MAIN,200));
    src.add(c);pos+=len;
    if(rnd.nextBoolean()||j==n-1&&ids.isEmpty()){ids.add(id);expected.add(c);}
   }
   src.add(clip("unwanted",Track.SFX,0,pos));Collections.shuffle(src,rnd);
   ctl.current=new Timeline(src);ctl.picked=ids;
   Export77.Request r=new Export77.Request(ctl.current,ids);Export77.requests.put(ctl,r);
   check(Export77.preview(ctl)==r.output);Export77.confirm(ctl,null);check(ctl.out==r.output);
   check(ctl.out.getClips().size()==ids.size()&&ctl.current.getClips().size()==n+1);
   pos=0;int k=0;
   for(Clip c:ctl.out.getClips()){
    Clip e=expected.get(k++);check(e.getId().equals(c.getId())&&e.getChildren()==c.getChildren()&&c.getTimelineStartMs()==pos&&c.getSourceStartMs()==123&&c.getDurationMs()==e.getDurationMs());pos+=e.getDurationMs();
   }
   check(Export77.deliver(ctl)==ctl.current);
   Export77.requests.put(ctl,r);ids.clear();ctl.out=null;Export77.confirm(ctl,null);check(ctl.out==null);
   Export77.requests.put(ctl,new Export77.Request(ctl.current,null));Export77.confirm(ctl,null);check(ctl.out==ctl.current);
  }
  List<Clip> s=new ArrayList<>();for(int i=0;i<7;i++)s.add(clip(""+i,Track.MAIN,1000*i,1000));
  s.add(clip("music",Track.SFX,500,5500));Timeline t=new Timeline(s);
  Set<String> selected=new LinkedHashSet<>(Arrays.asList("5","1","3","4"));
  Timeline out=Export77.selection(t,selected);
  for(Clip c:out.getClips())System.out.println(c.getId());
  check(out.getClips().size()==4);int index=0;for(Clip c:out.getClips()){check(c.getId().equals(new String[]{"1","3","4","5"}[index])); check(c.getTimelineStartMs()==index++*1000L);}
  selected.add("music");out=Export77.selection(t,selected);
  check(out.getClips().size()==6);
  Clip tail=out.getClips().get(5);check(tail.getTimelineStartMs()==1000&&tail.getDurationMs()==3000&&tail.getSourceStartMs()==2623);
  for(String invalid:new String[]{"music","missing"})try{Export77.selection(t,Collections.singleton(invalid));throw new AssertionError();}catch(IllegalArgumentException ok){}
  System.err.println("PASS 10000 cases, compound, selection order, omitted clips/tracks, non-contiguous audio bounds, preview, stale, full export isolation");
 }
}
