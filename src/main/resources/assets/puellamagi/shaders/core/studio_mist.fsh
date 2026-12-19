#version 150
uniform vec4 Flow;
uniform vec3 Tint;
in vec2 uv;
in vec4 dust;
in vec2 field;
out vec4 fragColor;

float hash(vec2 p) {
    vec3 v=fract(p.xyx*vec3(.1031,.1030,.0973));
    v+=dot(v,v.yxz+33.33);
    return fract((v.x+v.y)*v.z);
}
float noise(vec2 p) {
    vec2 f=fract(p); f=f*f*(3.-2.*f);
    vec2 i=floor(p);
    return mix(mix(hash(i),hash(i+vec2(1,0)),f.x),
               mix(hash(i+vec2(0,1)),hash(i+vec2(1,1)),f.x),f.y);
}
void main(){
    float r2=dot(uv,uv);
    if(r2>1.) discard;
    float t=Flow.x*.42;
    vec2 p=field*(1.+dust.y*.9);
    vec2 wind=vec2(noise(p*.76+vec2(t,-.24*t)),noise(p*.83+vec2(-.4*t,t)));
    p+=1.02*wind-.51;
    float n=noise(p+vec2(.12*t,-.39*t));
    float w=noise(p*2.18+n*1.75+vec2(t*.42,0.));
    float a=noise(p*5.1+w*1.42-.24*t);
    float f=n*.48+w*.34+a*.18;
    float r=sqrt(r2);
    float g=exp(-r2*3.6)*(1.-smoothstep(.62,1.,r));
    float filament=exp(-abs(.54-f)*61.)*.4+exp(-abs(.64-f)*33.)*.24;
    float thick=g*(.12+.95*f*f+.14*filament);
    vec3 violet=vec3(.26,.12,.88);
    vec3 color=mix(violet,Tint,smoothstep(.20,.61,f));
    color+=vec3(.05,.54,.53)*filament+vec3(.31,.46,.36)*smoothstep(.57,.91,f);
    float alpha=thick*.235;
    float density=1.-dust.y*.76;
    color=color*alpha+Tint*g*(.013+filament*.072);
    color*=1.+.15*dust.z;
    vec2 z=abs(uv);
    float glint=pow(.5+.5*sin(t*3.4+dust.x*73.),9.);
    float pinpoint=exp(-r2*1450.);
    float rays=exp(-z.x*z.y*1800.-r2*71.);
    color+=vec3(.8,.97,1.)*(pinpoint+.34*rays)*glint*.78;
    fragColor=vec4(color,alpha)*density*(4.*dust.w*dust.w);
}
