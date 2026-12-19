#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec2 uv;
out vec4 dust;
out vec2 field;
void main() {
    vec4 view=ModelViewMat*vec4(Position,1.);
    gl_Position=ProjMat*view;
    // 沿同一条视线的前后雾层共用流纹，避免多层相叠抹平明暗细节。
    field=view.xy*(15.9/max(.1,-view.z));
    uv=UV0;
    dust=Color;
}
