#version 150
in vec3 Position;
in vec2 UV0;
uniform mat4 ProjMat;
out vec2 uv;
out vec2 field;
void main() {
    gl_Position=vec4(Position.xy,-1.,1.);
    field=Position.xy*15.9/vec2(ProjMat[0][0],ProjMat[1][1]);
    uv=UV0;
}
