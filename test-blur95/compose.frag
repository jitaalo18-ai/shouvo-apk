precision highp float;
varying highp vec2 uv;
uniform sampler2D video;
uniform sampler2D soft;
uniform vec2 fit;
uniform vec2 stepUV;
uniform vec3 rowX;
uniform vec3 rowY;
void main(){
 vec3 p=vec3(uv*2.-1.,1.);
 vec2 fg=vec2(dot(rowX,p),dot(rowY,p))/fit;
 if(max(abs(fg.x),abs(fg.y))<=1.){
  gl_FragColor=texture2D(video,fg*0.5+0.5);
 }else{
  vec2 a=stepUV,b=vec2(a.x,-a.y);
  vec3 c=texture2D(soft,uv).rgb*4.;
  c+=texture2D(soft,uv+a).rgb+texture2D(soft,uv-a).rgb;
  c+=texture2D(soft,uv+b).rgb+texture2D(soft,uv-b).rgb;
  gl_FragColor=vec4(c*0.125,1.);
 }
}
