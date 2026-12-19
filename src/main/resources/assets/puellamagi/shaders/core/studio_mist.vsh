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
    field=view.xy*6.;
    uv=UV0;
    dust=Color;
}
