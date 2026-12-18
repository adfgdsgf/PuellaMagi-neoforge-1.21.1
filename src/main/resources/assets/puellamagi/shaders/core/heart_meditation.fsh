#version 150
in vec2 uv;
uniform sampler2D Sampler0;
uniform vec4 Flow; // elapsed seconds, entry, hand side, resonance (-1 before readiness)
uniform float Aspect;
out vec4 fragColor;

const float tau = 6.2831853;
const vec3 ice = vec3(.40, .87, 1.);
const vec3 lilac = vec3(.70, .49, 1.);
const vec3 gold = vec3(1., .76, .37);

float hash(vec2 p) {
    vec3 q = fract(p.xyx * vec3(.1031,.11369,.13787));
    q += dot(q, q.yzx + 19.19);
    return fract((q.x+q.y)*q.z);
}

// A sparse field of drifting facets with a four-point diffraction highlight.
float dew(vec2 p, float t) {
    vec2 id = floor(p);
    float s = hash(id);
    vec2 d = abs(fract(p) - .5 + .58*(vec2(s,hash(id+51.))-.5));
    float pulse = .5+.5*cos(t*2.2 + 30.*s);
    d *= mix(1.6,.6,pulse);
    float glint = max(d.x,d.y)*11. + min(d.x,d.y)*53.;
    return smoothstep(.48,.9,s)*pulse*(exp(-glint*glint)+.23*exp(-dot(d,d)*73.));
}

// Fold the local polar angle, then shade the translucent edges and veins separately.
vec3 petals(float a, float r, float count, float curl, vec3 color) {
    float f = fract(a*count/tau + .5 + curl*r) - .5;
    float x = abs(f)*r*1.85;
    float y = clamp(r,0.,1.);
    float w = pow(max(0.,sin(3.141593*y)),.72)*(.13+.45*y);
    float d = x-w;
    float fade = smoothstep(.10,.48,r)*(1.-smoothstep(.99,1.015,r));
    float rim = exp(-abs(d)*95.) + .19*exp(-abs(d)*17.);
    float veins = .28*exp(-x*62.) + .07*cos(32.*d + 6.*r);
    vec3 body = mix(lilac,color,y) * (.11+.23*y*y+veins);
    return fade*(body*(1.-smoothstep(-.01,.01,d)) + color*rim*.86);
}

void main() {
    float t = Flow.x;
    float fade = smoothstep(0.,1.,Flow.y);
    float hand = abs(Flow.z);
    float ready = step(0.,Flow.w);
    float k = smoothstep(0.,1.,Flow.w);
    float lit = step(1.,Flow.w);
    float breath = sin(t*1.7);
    float side = Flow.z < 0. ? -1. : 1.;
    vec2 screen = vec2((uv.x-.5)*Aspect*side,uv.y-.5);
    // Distance is measured in units of the shorter side. Reserve the lower third for the hotbar.
    float unit = min(1., Aspect);
    vec2 center = vec2(min(.277*Aspect,.58) + (.062*(1.-fade)-.018*k)*unit,
                       .061+.009*breath-.112*k+.115*(1.-fade));
    vec2 p = (screen - mix(vec2(0.,.58),center,hand))/unit;
    float r = length(p);
    float edge = smoothstep(.23,.71,length(uv-.5));
    float veil = (.06+.48*edge+.05*breath*edge+.12*k);
    vec3 light = vec3(.10,.085,.27)*edge*(.65+.19*breath);
    vec3 accent = mix(ice,gold,lit);
    float dust = dew(screen*10. + vec2(.13*t, .34*t),t)
               + .54*dew(screen*21. + vec2(-.24*t,.27*t),t*.65);
    light += mix(lilac,ice,uv.y)*dust*(edge+.025+.19*k);
    // Broad silk waves carry narrower moving crests in the same direction.
    float u = abs(p.x);
    float s = sign(p.x);
    float tide = t*(1.3+k)+.7*sin(t);
    float travelling = u*10.+tide*2.;
    float spread = smoothstep(0.,.45,u);
    for(int i=0; i<3; i++) {
        float n = float(i);
        float phase = u*(4.2+n*.5)+tide*.68+n*.78;
        float arc = (.10+.15*n)*sin(phase+s*1.4)+.17*cos(phase*.64-n);
        float y = p.y - spread*(arc-.14*n+.12);
        float width = .0013 + spread*(.006+.008*n);
        float glow = exp(-abs(y)*16.);
        float lace = exp(-abs(y)/(width*.17+.0005));
        float gauze = exp(-abs(y)/width);
        float wave = .5+.5*cos(travelling+n*2.5);
        vec3 hue = mix(i==0 ? lilac : ice,accent,.19+.43*k);
        light += hue*(glow*.058 + gauze*.14 + lace*.41)*
            (.2+.8*wave*wave)*(.5+edge+.4*k);
    }
    vec4 seed = vec4(0.);
    if (hand > .5 && r < .49) {
        float a = atan(p.y,p.x);
        float bloom = .092+.022*ready+.061*k+.004*breath;
        light += (ice*.42 + lilac*.29)*exp(-r*12.);
        if (r < bloom*1.04) {
            vec3 outer = petals(a+.19*t, r/bloom, 8., .32, mix(lilac,ice,k));
            vec3 inner = petals(a-.23*t,r/(bloom*.77), 6., -.21, accent);
            light += (.30+.33*ready+.27*k)*(outer+inner);
        }
        float ray = .5+.5*cos(8.*a+1.5*t-5.*r);
        light += accent*ray*ray*.25*k*exp(-r*7.);
        float size = .136+.006*k+.035*(1.-fade);
        vec2 st = p/size + .5;
        if (all(greaterThanEqual(st,vec2(0))) && all(lessThanEqual(st,vec2(1)))) {
            seed = texture(Sampler0,st);
            seed.rgb += ice*.12*(1.+breath)+gold*.18*lit;
        }
        float star = exp(-abs(p.x)*190.-abs(p.y)*28.)+exp(-abs(p.y)*340.-abs(p.x)*13.);
        vec3 fire = gold*lit*(star*.99 + 1.25*exp(-r*43.));
        light = mix(light,seed.rgb,seed.a)+fire+ice*star*.21*(.35+k);
        veil = mix(veil,1.,seed.a);
    }
    float alpha = max(veil, min(1.,max(max(light.r,light.g),light.b)));
    fragColor = vec4(light/max(alpha,.001),alpha*fade);
}
