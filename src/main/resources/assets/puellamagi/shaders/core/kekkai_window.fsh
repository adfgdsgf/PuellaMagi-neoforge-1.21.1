#version 150

// 结界窗口·片元着色器
//
// 职责只有一件：把「已经画好的结界维度那一整帧」按屏幕坐标取样。
//
// 为什么用 gl_FragCoord 而不是顶点插值出来的 UV：
//   DiffuseSampler 里那张图是用与主画面完全相同的投影矩阵渲染的，
//   只把摄像机平移了一个量。故它的像素 (x, y) 就是「若这块窗是透明的，
//   你在屏幕 (x, y) 处会看到的东西」。直接拿当前片元的窗口坐标去索引，
//   得到的透视关系与真的看过去逐像素一致。
//
//   反过来若用插值 UV（把四个角映射到 0~1），得到的是「把那张图拉伸贴到
//   这块矩形上」——那就是一张画，走近、斜看都会立刻露馅。
//
// 为什么用 textureSize 而不是传一个屏幕尺寸 uniform：
//   缓冲的尺寸恒等于主画布尺寸（由 结界窗口缓冲#准备 每帧校准），
//   而纹理自己就知道自己多大。少一个 uniform 就少一处「忘了更新」的可能，
//   而那种错误的症状是窗口里的景象整体错位，很难一眼归因到尺寸上。
//
// 标识符一律用 ASCII：GLSL 的标识符不允许非 ASCII 字符，
// 用中文变量名会让整支着色器编译失败（error C0000: syntax error），
// 而失败的表现是「窗口完全不出现」，与逻辑错误无法区分。
// 注释里可以写中文，标识符不行。

uniform sampler2D DiffuseSampler;

out vec4 fragColor;

void main() {
    vec2 screenSize = vec2(textureSize(DiffuseSampler, 0));
    fragColor = vec4(texture(DiffuseSampler, gl_FragCoord.xy / screenSize).rgb, 1.0);
}
