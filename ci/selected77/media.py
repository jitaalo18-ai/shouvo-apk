import subprocess as sp,sys,math,array
def cmd(*args):return sp.check_output(['ffmpeg','-y','-loglevel','error',*args])
if sys.argv[1]=='generate':
 for i in range(7):
  color=('%02x'%(30+30*i))*3
  cmd('-f','lavfi','-i',f'color=c=0x{color}:s=160x90:r=25:d=1','-f','lavfi','-i',f'sine=frequency={300+i*100}:duration=1:sample_rate=48000','-c:v','libx264','-g','25','-bf','0','-c:a','pcm_s16le',f'{i}.mkv')
 open('list.txt','w').write(''.join(f'file {i}.mkv\n' for i in range(7)))
 cmd('-f','concat','-i','list.txt','-c:v','copy','-c:a','aac','source.mp4')
else:
 video=cmd('-i','selected.mp4','-pix_fmt','gray','-f','rawvideo','-')
 audio=array.array('f',cmd('-i','selected.mp4','-ar','48000','-ac','1','-f','f32le','-'))
 assert len(video)==14400*100 and 189000<len(audio)<196000,(len(video),len(audio))
 for j,i in enumerate([1,3,4,5]):
  pixels=video[j*360000:(j+1)*360000]
  assert max(abs(min(pixels)-30-30*i),abs(max(pixels)-30-30*i))<=4
  values=audio[j*48000+9600:j*48000+38400]
  hz=sum(a<=0<b for a,b in zip(values,values[1:]))/0.6
  assert abs(hz-(300+i*100))<6,(i,hz)
  print('PASS',i,hz)
