// 和 CPU 调色共用原画基准。反光沿用原明度，高亮的白芯不随色调变暗。
const vec3 pigment=vec3(88.,223.,255.)/255.;
vec3 manaTone(vec3 light,vec3 tint) {
    if(distance(tint,pigment)<.001) return light;
    float peak=max(light.r,max(light.g,light.b));
    float low=min(light.r,min(light.g,light.b));
    float white=max(0.,(low*255.-peak*88.)/167.);
    return vec3(white)+(peak-white)*max(tint,vec3(18./255.));
}
