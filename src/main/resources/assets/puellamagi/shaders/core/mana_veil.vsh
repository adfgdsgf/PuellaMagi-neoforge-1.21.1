#version 150
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

uniform vec3 BaseTint;
out vec2 sheet;
out vec3 cold;
out vec3 azure;
out vec3 mint;
flat out float junction;
out vec3 tint;
out vec2 load;
out float alpha;
flat out float span;
flat out vec2 drive;
flat out float selected;
flat out vec2 effects;
flat out float solid;
flat out float inwardTrace;

void main() {
    vec4 view = ModelViewMat * vec4(Position,1.);
    gl_Position = ProjMat * view;
    sheet = vec2(UV0.x, float(UV1.x)*2.1);
    span = UV0.y;
    selected = float(UV1.y & 1);
    effects = vec2((UV1.y >> 1) & 1,(UV1.y >> 2) & 1);
    solid = float((UV1.y >> 3) & 1);
    inwardTrace = float((UV1.y >> 4) & 1);
    drive = Normal.xy;
    load = vec2(UV2)/32767.;
    tint = Color.rgb;
    junction = Normal.z;
    // Default art uses an authored palette. A custom swatch supplies the hue
    // of every fold, with adjacent undertones derived once per vertex.
    bool original = distance(tint,BaseTint)<0.5/255.;
    vec3 turn = (tint.brg-tint.gbr)*.28;
    vec3 dye = max(tint,vec3(.075));
    cold = original ? vec3(.41,.25,.98) : clamp(.86*dye-turn,0.,1.);
    azure = original ? vec3(.045,.40,1.) : dye;
    mint = original ? vec3(.05,.92,.78) : clamp(dye+turn,0.,1.);
    alpha = Color.a * smoothstep(.10,.66,-view.z);
}
