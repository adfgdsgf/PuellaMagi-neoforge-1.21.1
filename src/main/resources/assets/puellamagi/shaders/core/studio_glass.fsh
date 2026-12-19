#version 150

uniform sampler2D Sampler0;
uniform vec4 Flow;
in vec2 uv;
out vec4 fragColor;

float line(float d, float h) {
    return 1.-smoothstep(h,h+max(fwidth(d),.22),abs(d));
}
float star(vec2 v) {
    v=abs(v);
    return exp(-0.24*length(v))*.5+exp(-v.x*v.y*1.25-.10*dot(v,v));
}
float sparkles(vec2 p,float time) {
    vec2 cell=floor(p/15.);
    vec3 k=fract(vec3(cell.xyx)*vec3(.1031,.103,.0973));
    k+=dot(k,k.yxz+33.33);
    vec2 off=fract((k.xx+k.yz)*k.zy);
    vec2 v=mod(p,15.)-2.-11.*off;
    return exp(-dot(v,v)*2.8)*(.56+.44*sin(time*1.2+off.x*84.))*(.4+off.y*.6);
}
void main(){
    vec2 size=Flow.xy;
    vec2 p=uv;
    float t=Flow.z;
    vec2 a=abs(p);
    vec2 d=a-size;
    float cap=mix(23.,10.,smoothstep(-60.,85.,p.y));
    float edge=max(max(d.x,d.y), (d.x+d.y+cap)*.7071);
    float inner=1.-smoothstep(-.5,.5,edge);
    vec2 q=p/size;
    vec3 gold=vec3(1.,.78,.47), blue=vec3(.28,.88,1.);
    vec3 sky=texture(Sampler0,.5+q*vec2(.30,.446)).rgb;
    float sweep=.5+.5*sin(p.x*.032+p.y*.025-t*.64);
    float hue=.5+.5*sin(q.x*1.5-q.y*2.1+.65);
    vec3 color=vec3(.022,.03,.107)+sky*.33;
    color+=mix(vec3(.09,.036,.14),vec3(.0,.12,.18),hue)*(.42+.45*length(q));
    color+=vec3(.06,.15,.24)*exp(-abs(edge+4.)*.077);
    color+=vec3(.63,.79,1.)*sparkles(p,t)*.67;
    float dist=length(p);
    float phi=atan(p.y,p.x+.0001);
    float k=min(size.x*.83,68.);
    float tick=abs(fract(phi*22.91831+t*.015)-.5);
    float hair=line(dist-k,.10)*.28+line(dist-k-3.,.05)*.12;
    hair+=.43*step(tick,.044)*(1.-smoothstep(.6,2.2,abs(dist-k+2.)));
    hair+=.27*line(dist-k+6.,.10)*smoothstep(.5,.95,sin(4.*phi+.27*t));
    color+=mix(vec3(.40,.54,.99),blue,hue)*hair;
    float arc=abs(length(vec2(p.x*.65,p.y+155.))-132.);
    color+=vec3(.075,.11,.2)*line(arc,.12);
    color+=blue*.16*exp(-.032*dist);
    float glint=sin(q.x*2.15+q.y*1.3-t*.57);
    vec3 rim=mix(vec3(.49,.54,1.),blue,sweep);
    float ends=smoothstep(.5,.96,a.x/size.x)*smoothstep(.54,.91,a.y/size.y);
    vec3 trim=(.38+.48*sweep)*rim*line(edge,.19);
    trim+=mix(rim,gold,ends)*(.23+.65*ends)*line(edge+2.7,.09);
    trim+=gold*line(edge-2.,.10)*smoothstep(.81,.98,glint);
    trim+=rim*exp(-abs(edge)*.43)*(.15+ends*.21);
    trim+=gold*star(vec2(d.x+1.,abs(a.y-size.y+cap+3.)))*.72;
    trim+=gold*star(vec2(p.x,d.y))*1.4;
    float shimmer=exp(-120.*pow(abs(glint-.96),2.))*.045;
    float alpha=inner*(.845+.08*smoothstep(.3,1.,length(q)));
    fragColor=vec4((color+shimmer*blue)*inner+trim,alpha)*Flow.w;
}
