#version 150

// 结界窗口·顶点着色器
//
// 只做最基本的变换：把窗口片的世界坐标（已减去摄像机位置）投到屏幕上。
//
// 不传任何 UV：取样靠片元的 gl_FragCoord（理由见 kekkai_window.fsh）。
// 于是顶点格式只需要 POSITION，四边形上传是最省的一种。
//
// 不 #moj_import fog.glsl：窗口不参与雾计算（雾属于「你所在的那个世界」，
// 而窗口里的景象已经在离屏渲染时带上了目标世界自己的雾）。
// 少一个 import 也少一处对原版着色器库路径的依赖。

in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
}
