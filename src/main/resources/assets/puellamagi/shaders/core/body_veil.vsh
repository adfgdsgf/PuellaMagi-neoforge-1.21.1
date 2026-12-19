#version 150
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec2 uv;
out vec2 rest;
out vec3 tint;
out float fringe;
out vec3 flow;
out vec3 normal;
out float phase;
void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    rest = vec2(UV1) / 4096.0;
    tint = Color.rgb;
    fringe = UV2.y < 0 ? 1. : 0.;
    phase = float(UV2.y & 32767) * (6.28318530718 / 32768.0);
    flow = vec3(Color.a, float((UV2.x >> 8)&255)/255., float(UV2.x & 255)/255.);
    normal = mat3(ModelViewMat)*Normal;
    uv = UV0;
}
