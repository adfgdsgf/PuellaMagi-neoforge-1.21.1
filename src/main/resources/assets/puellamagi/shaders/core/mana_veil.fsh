#version 150
uniform float Seconds;
in vec2 sheet;
in vec3 tint;
in vec3 cold;
in vec3 azure;
in vec3 mint;
flat in float junction;
in vec2 load;
in float alpha;
flat in float span;
flat in vec2 drive;
flat in float selected;
flat in vec2 effects;
out vec4 fragColor;

float glow(float x) {return exp2(-x*x);}
float fibre(float d, float w, float px) {
    float width=max(w,px*.67);
    return glow(d/width)*min(1.,w/width);
}
float star(vec2 p,float size,float px) {
    vec2 q=abs(p)/max(size,px);
    float star=glow((q.x+.6*q.y+8.*q.x*q.y)*2.7);
    return star+glow(length(q)*3.)*.38;
}
float hash(float a) {
    a=fract(a*.1031);
    a*=a+33.33;
    return fract(a*(a+a));
}

void main(){
    float x=sheet.x, y=sheet.y;
    float outside=max(0.,max(-x,x-span));
    float px=max(.003,fwidth(y));
    float t=Seconds;
    float thrust=drive.x, brake=drive.y;
    float stress=min(1.,load.x*2.3+load.y);
    float activePower=max(abs(thrust),brake);
    float u=clamp((x+1.)/(span+2.),0.,1.);
    float edge=smoothstep(0.,2.6,min(x,span-x)+.85);
    float compact=1.-smoothstep(0.,3.,span);
    float w=mix(.24+1.03*edge,1.,compact);
    float fall=glow(outside*1.55)*(1.-smoothstep(1.38,2.04,abs(y)));
    float s=x*.61+u*1.7;
    float phase=t*.61;
    float adv=x-thrust*t*4.5;
    float inward=abs(x-span*.5)+t*2.3;
    float drift=sin(s*.84+phase)+.34*sin(s*1.73-phase*1.36);
    float axis=w*(.155*drift+.045*cos(adv*1.87-phase)+brake*.087*sin(inward*2.1));
    float v=y-axis;
    float rim=glow(v/(.89*w+.23)+.05);
    vec3 pearl=mix(tint,vec3(1.),.64);
    vec3 gold=vec3(1.,.665,.28);
    if(junction>.5){
        // Two open gold leaves at the shared contact; the tips follow the two surfaces.
        vec2 p=vec2(x,y);
        float leaf=max(0.,1.-abs(x));
        float bow=leaf*(.30+.31*abs(x))*(1.+.1*sin(t*2.));
        float lace=fibre(abs(y)-bow,.019,px)+.64*fibre(abs(y)-bow*.6,.012,px);
        float ink=lace*smoothstep(0.,.14,leaf);
        float vein=fibre(y,.04,px)*leaf;
        float core=star(p,.64,px)*smoothstep(0.,.2,leaf);
        float aura=glow(length(p*vec2(1.3,2.6)))*smoothstep(0.,.36,leaf);
        vec3 lit=gold*(.87*ink+core)+pearl*(core+vein)+mint*aura*.46;
        fragColor=vec4(1.-exp(-lit),clamp(aura*.28+ink*.38+core+vein*.35,0.,1.))*alpha;
        return;
    }
    vec3 dye=mix(cold,mint,.5+.5*sin(s*.51-.72*phase));
    vec3 light=azure*rim*.21;
    float opacity=.105*rim;
    // A sheet of light with a sharp folded hem and a translucent, streaked falloff.
    float crease=sin(s-.72*phase+1.12*cos(s*.37+phase));
    float seam=w*(.31*crease+.13*sin(s*1.56-phase)-.13);
    float h=(v-seam)/(.22+w*(.79+.27*cos(s+phase)));
    float ray=sin(x*25.+sin(6.7*x+phase)*2.2+t);
    float curtain=glow(h*(h>0.?1.52:5.2))*(.81+.15*ray+.08*cos(41.*x-1.9*t));
    light+=dye*curtain*.38+mix(dye,pearl,.4)*fibre(v-seam,.026,px)*.95;
    opacity+=curtain*.25;
    // Fibres share the same coordinate across every collision sample.
    for(int i=0;i<4;++i){
        float j=float(i),q=j*1.82;
        float fold=sin(s*.87-phase+q+sin(s*.55+phase)*1.14)+.3*sin(s*1.48+q+t);
        fold+=.155*cos(2.3*s+q+phase*1.3);
        float line=w*(.39*fold+.125*sin(adv*.98+q-phase));
        float width=.15+.07*sin(.84*s+q+phase);
        vec3 filament=mix(dye,tint,.34+.22*sin(s*.83+q));
        float d=v-line;
        float band=glow(d/(width*w+.084));
        float grain=sin(17.*d+q+sin(s*1.55-phase));
        float silk=fibre(d,.017,px)+.44*fibre(d+width*w*.7,.010,px);
        light+=filament*band*(.16+.036*grain)+mix(filament,pearl,.41)*silk*.52;
        opacity+=band*.083+silk*.087;
    }
    // Fine gold embroidery and travelling glints on the folds.
    float thread=w*(.63*sin(s*.78-.6*phase)+.15*cos(1.1*s+phase)-.08);
    float petal=pow(abs(sin(s*1.26-t*.22)),1.7)*(.25+.16*sin(.6*s+t))*w;
    float glint=.72+.34*sin(s*1.84+phase)+.32*activePower+.52*stress;
    float ink=(fibre(v-thread,.017,px)+.83*fibre(v-thread-petal,.013,px))*glint;
    float dots=pow(.5+.5*cos(31.*x),5.)*fibre(v-thread-petal*.67,.027,px);
    ink+=.57*glint*dots;
    light+=gold*ink;
    opacity+=.28*ink;
    float cell=3.85;
    float id=floor((x+cell*.5)/cell);
    float dx=x-cell*(id+.34*(hash(id+11.)-.5));
    float shine=(.69+.24*sin(t*1.61+id*4.)+.26*activePower+.38*stress)*edge;
    vec2 knot=vec2(dx,v-thread);
    float size=.115+.126*hash(id+6.);
    float jewel=star(knot,size*1.9,px);
    float pattern=fibre(abs(knot.x)+abs(knot.y)*.68-size,.019,px);
    float wing=fibre(abs(knot.x)*.28+abs(knot.y)-size*.68,.012,px);
    light+=shine*(gold*(1.27*pattern+.72*wing+.42*glow(length(knot)*3.2))+pearl*jewel);
    opacity+=.32*shine*(pattern+wing);
    // The larger folds open between narrower spans. Their size is independent of the sample grid.
    float lobe=sin(s*.61+phase*.29);
    float wingShape=pow(abs(lobe),2.)*edge*(1.-compact);
    float side=lobe<0.?-1.:1.;
    float plume=side*v-w*(.24+wingShape*.73);
    float vane=wingShape*(fibre(plume,.022,px)+.52*fibre(plume+.15*wingShape,.012,px));
    float veil=wingShape*glow((plume+.16)/.20);
    light+=mix(dye,pearl,.28)*(.87*vane+.34*veil);
    opacity+=.29*vane+.14*veil;
    // Motion is signed along the actual push axis. Drag converges, independent of thrust.
    float flowX=mod(adv+2.,4.)-2.;
    float stopX=mod(inward+1.65,3.3)-1.65;
    float trail=abs(thrust)*glow((flowX+thrust*.35)*2.)+brake*glow((stopX-.26)*3.);
    float wake=v+.26*w*cos(s+phase);
    light+=pearl*(abs(thrust)*star(vec2(flowX,wake),.48,px)+brake*star(vec2(stopX,wake),.32,px));
    light+=trail*mix(mint,pearl,.5)*glow((v+.26*w*cos(s+phase))/.12)*.94;
    for(int i=0;i<3;i++){
        float ii=float(i),offset=ii*2.7;
        float m=(x-t*(.14+ii*.1+thrust*2.1)+offset)/(1.27+ii*.36);
        float r=hash(floor(m)+offset);
        vec2 p=vec2((fract(m)-.5)*(1.27+ii*.36),v-w*(r-.5)*1.86-.14*sin(phase*2.+r*31.));
        float size=.063+.136*r;
        light+=mix(pearl,gold,step(.78,r))*star(p,size,px)*(.66+.47*cos(r*43.+t*2.));
    }
    light+=stress*(glow(v*.94)*mix(dye,pearl,.35)*.72+pearl*fibre(v-seam,.062,px));
    // Fold light towards the constraint axis. The passing echo rides the same wave as compression.
    if(effects.x>0.){
        float gather=fract(t*.65+.06*sin(s*2.));
        float stitch=sin(gather*3.14159)*fibre(abs(y)-(.09+.71*(1.-gather))*w,.025,px);
        float core=fibre(y,.021,px)*(.68+.23*cos(s*3.));
        light+=mix(pearl,dye,.38)*(stitch+core);
        opacity+=.23*(stitch+core);
    }
    if(effects.y>0.){
        float breath=.52+.22*sin(t*1.65+s*.64);
        float fleck=pow(.5+.5*cos(x*6.2),7.)*fibre(v+thread*.56,.04,px);
        light+=gold*fleck*breath+load.y*(gold*.75+pearl*.36)*glow(y*1.55);
        opacity+=.21*fleck+.26*load.y*glow(y*1.4);
    }
    float ends=star(vec2(min(abs(x),abs(x-span)),y),.47,px);
    float tip=glow(length(vec2(min(abs(x),abs(x-span)),y))*3.6);
    float fade=1.-smoothstep(.09,1.56,outside);
    light=light*fall*fade+(pearl*ends+azure*tip*.59)*(1.+selected*.64);
    light*=1.05+.21*activePower+.33*selected;
    float mask=clamp((opacity*fall*fade+.57*ends+.14*tip)*(1.+.38*selected),0.,.88);
    vec3 emission=1.-exp(-light*vec3(.84,.9,1.));
    fragColor=vec4(emission,mask)*alpha;
}
