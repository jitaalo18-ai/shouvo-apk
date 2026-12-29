precision highp float;
varying highp vec2 uv;
uniform sampler2D video;
uniform vec2 cover;
uniform vec2 delta;
void main(){
 vec2 center=(uv-0.5)*cover+0.5;
 vec3 col=vec3(0.);
 float weight=0.;
 for(int x=-4;x<=4;x++){
  for(int y=-4;y<=4;y++){
   vec2 d=vec2(float(x),float(y));
   float s=exp(-dot(d,d)*0.125);
   col+=texture2D(video,clamp(center+d*delta,0.,1.)).rgb*s;
   weight+=s;
  }
 }
 gl_FragColor=vec4(col*(0.88/weight),1.);
}
