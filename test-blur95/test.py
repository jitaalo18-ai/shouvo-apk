import os
os.environ.update(PYOPENGL_PLATFORM='egl',EGL_PLATFORM='surfaceless',LIBGL_ALWAYS_SOFTWARE='1')
from OpenGL.EGL import *
from OpenGL.GLES2 import *
from ctypes import c_float,byref,c_int
import numpy as np
d=eglGetDisplay(EGL_DEFAULT_DISPLAY)
assert eglInitialize(d,None,None)
cfg=(EGLConfig*1)()
attr=(EGLint*7)(EGL_SURFACE_TYPE,EGL_PBUFFER_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_RED_SIZE,8,EGL_NONE)
num=EGLint()
assert eglChooseConfig(d,attr,cfg,1,byref(num)) and num.value
ctx=eglCreateContext(d,cfg[0],EGL_NO_CONTEXT,(EGLint*3)(EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE))
surf=eglCreatePbufferSurface(d,cfg[0],(EGLint*5)(EGL_WIDTH,32,EGL_HEIGHT,32,EGL_NONE))
assert eglMakeCurrent(d,surf,surf,ctx)
def prog(f):
 p=glCreateProgram()
 for t,file in [(GL_VERTEX_SHADER,'quad.vert'),(GL_FRAGMENT_SHADER,f)]:
  s=glCreateShader(t);glShaderSource(s,open(file).read());glCompileShader(s)
  assert glGetShaderiv(s,GL_COMPILE_STATUS),glGetShaderInfoLog(s)
  glAttachShader(p,s)
 glBindAttribLocation(p,0,'position');glLinkProgram(p)
 assert glGetProgramiv(p,GL_LINK_STATUS),glGetProgramInfoLog(p)
 return p
a,b=prog('soft.frag'),prog('compose.frag')
buf=(c_float*8)(-1,-1,1,-1,-1,1,1,1)
glVertexAttribPointer(0,2,GL_FLOAT,False,0,buf);glEnableVertexAttribArray(0)
fb=int(glGenFramebuffers(1)); glBindFramebuffer(GL_FRAMEBUFFER,fb)
def tex(w,h,img=None):
 t=int(glGenTextures(1));glBindTexture(GL_TEXTURE_2D,t)
 for k in (GL_TEXTURE_MIN_FILTER,GL_TEXTURE_MAG_FILTER):glTexParameteri(GL_TEXTURE_2D,k,GL_LINEAR)
 for k in (GL_TEXTURE_WRAP_S,GL_TEXTURE_WRAP_T):glTexParameteri(GL_TEXTURE_2D,k,GL_CLAMP_TO_EDGE)
 glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,img)
 return t
def target(p,t,w,h,input):
 glUseProgram(p);glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,t,0)
 assert glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE
 glViewport(0,0,w,h);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,input);glUniform1i(glGetUniformLocation(p,'video'),0)
def run(i,j,w,h,color,shift=0):
 x=np.zeros((j,i,4),np.uint8);x[:,:,:3]=45;x[:,:,color]=220;x[:,::10,:3]=240;x[:,:,3]=255
 sw,sh=max(1,w//12),max(1,h//12);v=tex(i,j,x);blur=tex(sw,sh);out=tex(w,h)
 ratio=(i/j)/(w/h);fit=(min(1,ratio),min(1,1/ratio));cover=fit[::-1];r=min(w,h)*0.009
 target(a,blur,sw,sh,v)
 glUniform2f(glGetUniformLocation(a,'cover'),*cover);glUniform2f(glGetUniformLocation(a,'delta'),r*cover[0]/w,r*cover[1]/h);glDrawArrays(GL_TRIANGLE_STRIP,0,4)
 target(b,out,w,h,v);glActiveTexture(GL_TEXTURE1);glBindTexture(GL_TEXTURE_2D,blur);glUniform1i(glGetUniformLocation(b,'soft'),1)
 glUniform2f(glGetUniformLocation(b,'fit'),*fit);glUniform2f(glGetUniformLocation(b,'stepUV'),.78/sw,.78/sh)
 glUniform3f(glGetUniformLocation(b,'rowX'),1,0,-shift);glUniform3f(glGetUniformLocation(b,'rowY'),0,1,0)
 glDrawArrays(GL_TRIANGLE_STRIP,0,4)
 result=np.empty((h,w,4),np.uint8);glReadPixels(0,0,w,h,GL_RGBA,GL_UNSIGNED_BYTE,result)
 assert result[:,:,color].min()>170 and result[:,:,3].min()==255
 if (i,j)==(w,h) and not shift:assert np.max(abs(x.astype(int)-result))<=1
 if ratio<.95 and not shift:
  side=result[:,:int(w*(1-ratio)/2)-1,(color+1)%3]
  assert side.std()<x[:,:,(color+1)%3].std()*.8,side.std()
 if ratio>1.05 and not shift:
  side=result[:int(h*(1-1/ratio)/2)-1,:,(color+1)%3]
  assert side.std()<x[:,:,(color+1)%3].std()*.8,side.std()
 glDeleteTextures(3,np.array([v,blur,out],np.uint32))
 assert glGetError()==0
dims=[(320,180),(180,320),(240,240),(240,300),(240,320)]
for i,j in dims:
 for w,h in dims:
  for color in range(3):run(i,j,w,h,color)
  run(i,j,w,h,0,.35)
for w,h in [(1920,1080),(1080,1920),(1080,1080),(3840,2160)]:
 run(360,640,w,h,1);run(640,360,w,h,2)
print("PASS 108 GLES renders: orientation, full frame, aspect fit, edge coverage, blur, pan, color sync")
