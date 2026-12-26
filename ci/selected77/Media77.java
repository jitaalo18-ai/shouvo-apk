import android.media.*;
import java.util.*;
import java.nio.*;
public class Media77 {
 public static void main(String[] args)throws Exception{
  List<Clip> clips=new ArrayList<>();
  for(int i=0;i<7;i++)clips.add(Export77.slice(new Clip(""+i,Track.MAIN,7000),""+i,Track.MAIN,i*1000,1000*i,1000*(i+1)));
  Timeline original=new Timeline(clips);
  Timeline selected=Export77.selection(original,new LinkedHashSet<>(Arrays.asList("5","1","3","4")));
  if(selected.getClips().size()!=4||original.getClips().size()!=7)throw new AssertionError();
  String root="/data/local/tmp/";
  MediaExtractor e=new MediaExtractor();e.setDataSource(root+"source.mp4");
  MediaMuxer mux=new MediaMuxer(root+"selected.mp4",MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
  int n=e.getTrackCount();if(n!=2)throw new AssertionError();
  int[] tracks=new int[n]; long[] last={-1,-1};int[] count=new int[n];
  for(int i=0;i<n;i++){tracks[i]=mux.addTrack(e.getTrackFormat(i));e.selectTrack(i);}
  mux.start();
  ByteBuffer buf=ByteBuffer.allocateDirect(1024*1024);
  MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
  while(e.getSampleTrackIndex()>=0){
   long us=e.getSampleTime();int t=e.getSampleTrackIndex();
   for(Clip c:selected.getClips()){
    long delta=us-c.getSourceStartMs()*1000;
    if(delta<0||us>=c.getSourceEndMs()*1000)continue;
    long pts=c.getTimelineStartMs()*1000+delta;
    if(pts<=last[t])throw new AssertionError("PTS");
    buf.clear();int size=e.readSampleData(buf,0);
    info.set(0,size,pts,(e.getSampleFlags()&MediaExtractor.SAMPLE_FLAG_SYNC)!=0?MediaCodec.BUFFER_FLAG_KEY_FRAME:0);
    mux.writeSampleData(tracks[t],buf,info);count[t]++;last[t]=pts;break;
   }
   if(!e.advance())break;
  }
  mux.stop();mux.release();e.release();
  for(int i=0;i<n;i++)if(count[i]<95||last[i]<3900000||last[i]>=4000000)throw new AssertionError("track "+i+" "+count[i]+" "+last[i]);
  System.out.println("PASS selected MP4 with video and audio "+Arrays.toString(count));
 }
}
