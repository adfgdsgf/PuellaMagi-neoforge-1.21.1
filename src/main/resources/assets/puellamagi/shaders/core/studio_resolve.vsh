#version 150
in vec3 Position;
in vec2 UV0;
uniform mat4 ProjMat;
out vec2 uv;
out vec2 field;
void main() {
    gl_Position=vec4(Position.xy,-1.,1.);
    vec2 scale=vec2(ProjMat[0][0],ProjMat[1][1]);
    // 正交预览沿用世界流纹，随视口纵横比校正纹理尺度。
    field=ProjMat[3][3]==0. ? Position.xy*15.9/scale : Position.xy*vec2(abs(scale.y/scale.x),1.)*10.;
    uv=UV0;
}
