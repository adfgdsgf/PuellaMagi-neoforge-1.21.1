package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.v2t.puellamagi.client.heartseed.魔力弹特效.光弹;
import com.v2t.puellamagi.foundation.client.render.即时网格;
import com.v2t.puellamagi.system.heartseed.魔力弹道;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import static java.lang.Math.*;

/** 光弹与强化共用一次提交。预乘色允许蓝色外壳遮住亮天空，柔光在暗背景上叠亮。 */
public final class 魔力光绘 {
    private static final double 拖尾时长 = 1.3;
    private final BufferBuilder mesh;
    private final Matrix4f matrix;
    private final Vec3 eye, right, up;
    private 魔力底色 底色=魔力底色.默认;
    void 调色(魔力底色 色) {底色=色;}
    public static final int 银白 = 0xebfaff, 冰蓝 = 魔力底色.默认.值(), 湛蓝 = 0x225fff, 紫 = 0x957bff;

    private 魔力光绘(RenderLevelStageEvent event) {
        var camera = event.getCamera();
        eye = camera.getPosition();
        right = new Vec3(camera.getLeftVector()).scale(-1);
        up = new Vec3(camera.getUpVector());
        matrix = event.getPoseStack().last().pose();
        mesh = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
    }

    private 魔力光绘(Matrix4f 视图) {
        matrix=视图;
        eye=new Vec3(0,0,30);
        right=new Vec3(1,0,0);
        up=new Vec3(0,1,0);
        mesh=Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
    }

    /** 界面使用与世界同一套预乘光带。角色身高归一化到预览坐标。 */
    static void 预览(net.minecraft.client.gui.GuiGraphics g,int x,int y,float 高度,java.util.function.Consumer<魔力光绘> 绘制) {
        平面(g,x,y+高度/2,高度/1.875f,绘制);
    }

    static void 平面(net.minecraft.client.gui.GuiGraphics g,float x,float y,float 比,java.util.function.Consumer<魔力光绘> 绘制) {
        g.flush();
        var 栈=g.pose();
        栈.pushPose();
        try {
            栈.translate(x,y,210);
            栈.scale(比,-比,1);
            var 画=new 魔力光绘(栈.last().pose());
            绘制.accept(画);
            画.提交();
        } finally {栈.popPose();}
    }

    public static void 绘制(RenderLevelStageEvent event) {
        var world = Minecraft.getInstance().level;
        if (world == null) return;
        魔力光绘 draw = null;
        if (感应微光.可见(world.getGameTime())) {
            draw = new 魔力光绘(event);
            感应微光.绘制(draw, draw.eye, world.getGameTime() + event.getCamera().getPartialTickTime());
        }
        for (var player : world.players()) {
            if (放出流光.可见(player)) {
                if (draw == null) draw = new 魔力光绘(event);
                放出流光.绘制(draw, player, event.getCamera(), event.getCamera().getPartialTickTime());
            }
            var 反馈 = 强化流光.可见(player,event);
            if (反馈 == null) continue;
            if (draw == null) draw = new 魔力光绘(event);
            draw.调色(魔力底色.读取(player));
            强化流光.绘制(draw, player, 反馈, event.getCamera());
        }
        for (var bolt : 魔力弹特效.当前光弹()) {
            double age = world.getGameTime() - bolt.开始 + event.getCamera().getPartialTickTime();
            if (age < 0 || age >= bolt.结束 + 魔力弹特效.散逸时间) continue;
            bolt.取手位(world,event.getCamera(),age);
            Vec3 center = bolt.位置(age);
            var bounds = new AABB(center, bolt.位置(age - 拖尾时长)).inflate(max(2 * bolt.截面.尺度(), 12 * bolt.截面.半径()));
            if (!event.getFrustum().isVisible(bounds)) continue;
            if (draw == null) draw = new 魔力光绘(event);
            draw.调色(bolt.底色);
            draw.绘制弹体(bolt, center, age);
        }
        if (draw != null) draw.提交();
    }

    /** 触动落在视野外时沿来向压到视野边缘，正后方落在下沿。 */
    Vec3 触感位置(Vec3 来向) {
        var 前=up.cross(right).normalize();
        var 投影=RenderSystem.getProjectionMatrix();
        double 横=来向.dot(right),纵=来向.dot(up),深=来向.dot(前);
        if(深<=0 && Math.hypot(横,纵)<1e-6) 纵=-1;
        double 比=Math.max(Math.abs(横*投影.m00()),Math.abs(纵*投影.m11()));
        double 尺度=.25/Math.max(1e-6,Math.max(深,比/.84));
        return eye.add(前.scale(.25)).add(right.scale(横*尺度)).add(up.scale(纵*尺度));
    }

    private void 提交() {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        try {
            即时网格.绘制(mesh);
        } finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    private void 绘制弹体(光弹 b, Vec3 center, double age) {
        var 光=放出显影.读取(b.截面);
        double size = 光.尺度(b.截面), power = b.强度(age);
        if (age >= b.结束) {
            散逸(b, center, (age - b.结束) / 魔力弹特效.散逸时间, power*光.光强(), size);
            return;
        }
        double flight = age - 魔力弹道.凝聚时间;
        double radius = b.截面.半径() * (.35 + .65 * power);
        if (flight < 0) {
            // 三股魔力在施放点盘旋收拢，末端比起端更亮。
            for (int i = 0; i < 3; i++) {
                double phase = i * 2 * PI / 3 + age * 2.5;
                Vec3 prev = center, prevSide = Vec3.ZERO;
                for (int k = 0; k <= 32; k++) {
                    double t = k / 32.0;
                    var side = 径向(b, phase + 3.7 * t);
                    Vec3 p = center.add(side.scale((.18 - .10 * power + .105 * t) * size))
                            .add(b.轨迹.方向().scale(-.08 * t));
                    if (k > 0) {
                        double fade = sqrt(1-t) * min(1, t*12);
                        带(prev, p, prevSide, side, .022 * size * fade, .33 * fade * 光.光强(), 湛蓝);
                        带(prev, p, prevSide, side, .005 * size * fade, .96 * fade * 光.光强(), i == 1 ? 紫 : 冰蓝);
                    }
                    if (k % 9 == 4) 晕(p, .012*size*(1-t), 1-t, 银白, .4, 8);
                    prevSide = side;
                    prev = p;
                }
            }
        } else {
            double span = min(flight, 拖尾时长);
            Vec3 tail = b.位置(age - span);
            尖芒(center, tail, radius * (1.1-.45*光.凝度()), .85*光.光强(), 湛蓝);
            尖芒(center, tail, radius * .34, 光.光强(), 冰蓝);
            尖芒(center, tail, radius * .105, 光.光强(), 银白);
            for (int i = 0; i < 2; i++) {
                Vec3 prev = center;
                for (int k = 1; k <= 24; k++) {
                    double t = k / 24.0;
                    var p = b.位置(age - t * span).add(径向(b, PI * i + age * .7 - 6*t)
                            .scale(radius * (1.15 + .5*t) * sin(t * PI)));
                    var side = 带法线(prev, p.subtract(prev));
                    带(prev, p, side, side, radius * .088 * (1-t), .94 * (1-t) * 光.光强(), i == 0 ? 冰蓝 : 紫);
                    prev = p;
                }
            }
        }
        光.光核(this,center,radius,power);
    }

    private static Vec3 径向(光弹 b, double angle) {
        return b.横.scale(cos(angle)).add(b.纵.scale(sin(angle)));
    }

    private void 散逸(光弹 b, Vec3 at, double t, double power,double size) {
        double r = size * (b.命中 ? .87 : .52) * (1 - pow(1-t, 3));
        var center = at.subtract(b.轨迹.方向().scale(.035));
        星芒(center, .16 * size * (1-t), min(1, power));
        // 接触面上的断续弧光与向来路飞溅的菱形碎光。
        if(b.扩散半径>0) {
            // 沿球面均匀送出碎光，落点和最远距离取自同一次服务端接触。
            double 波前=b.扩散半径*(1-pow(1-t,3));
            int 数=48;
            for(int i=0;i<数;i++) {
                double z=(i+.5)*2/数-1;
                var 方向=径向(b,i*PI*(3-sqrt(5))).scale(sqrt(1-z*z)).add(b.轨迹.方向().scale(z));
                var 点=at.add(方向.scale(波前));
                var 尾=at.add(方向.scale(波前*(.64+.36*t)));
                var 法=带法线(尾,点.subtract(尾));
                带(尾,点,Vec3.ZERO,法,.018*min(2,size),power*.76,冰蓝);
                晕(点,.055*min(2,size),power*.52,银白,.55,9);
            }
        }
        if (b.命中) {
            Vec3 prevSide = b.横, prev = center.add(prevSide.scale(r));
            for (int i = 1; i <= 56; i++) {
                double a = i * PI / 28;
                var side = 径向(b, a);
                var next = center.add(side.scale(r));
                double glow = power * pow(.55 + .45 * cos(3*a+2*t), 2);
                带(prev, next, prevSide, side, .13 * (1-t), .45 * glow, 湛蓝);
                带(prev, next, prevSide, side, .023 * (1-t), glow, 冰蓝);
                prevSide = side;
                prev = next;
            }
        }
        int count = eye.distanceToSqr(center) < 24 * 24 ? 28 : 12;
        for (int i = 0; i < count; i++) {
            double phase = i * 2.39996 + .17 * sin(i*17);
            double weight = .6 + .4 * cos(i * 5.4);
            Vec3 ray = 径向(b, phase).add(b.轨迹.方向().scale(-.55 + .48 * sin(phase * 4)));
            var p = center.add(ray.scale(r * (1 + .55 * cos(i * 7.3))));
            var tail = p.subtract(ray.scale(r * (1-t) * weight));
            double width = .045 * size * (1-t) * weight;
            int color = i % 3 == 0 ? 紫 : 冰蓝;
            尖芒(p, tail, width * 2.6, .52 * power, 湛蓝);
            尖芒(p, tail, width * .65, power, color);
            晕(p, .075 * weight * size, .68*power, color, .28, 8);
            晕(p, .029 * weight * size, power, 银白, .38, 6);
            if (weight > .88) 闪光(p, .077 * size * (1-t), power);
        }
    }

    void 闪光(Vec3 p, double r, double light) {
        for (int sign = -1; sign <= 1; sign += 2) {
            尖芒(p, p.add(right.scale(sign*r)), r * .067, light, 冰蓝);
            尖芒(p, p.add(up.scale(sign*r*.72)), r * .052, light, 银白);
        }
    }

    void 星芒(Vec3 p, double r, double brightness) {
        晕(p, 4*r, .29*brightness, 湛蓝, .10, 20);
        晕(p, 1.6*r, brightness, 湛蓝, .96, 20);
        晕(p, r, brightness, 冰蓝, .82, 20);
        晕(p, .67*r, brightness, 银白, .32, 16);
        闪光(p, r * 2.6, brightness);
    }

    Vec3 带法线(Vec3 pos, Vec3 tangent) {
        return tangent.cross(eye.subtract(pos)).normalize();
    }

    private void 尖芒(Vec3 root, Vec3 tip, double width, double light, int color) {
        var normal = 带法线(root, tip.subtract(root)).scale(width);
        for (int sign = -1; sign <= 1; sign += 2) {
            点(root, color, light, .65 * light);
            点(root.add(normal.scale(sign)), color, 0, 0);
            点(tip, color, 0, 0);
        }
    }

    void 晕(Vec3 center, double r, double light, int rgb, double opacity, int steps) {
        var prev = center.add(right.scale(r));
        for (int i = 1; i <= steps; i++) {
            double theta = 2 * PI * i / steps;
            var next = center.add(right.scale(r*cos(theta))).add(up.scale(r*sin(theta)));
            点(center, rgb, light, light * opacity);
            点(prev, rgb, 0, 0);
            点(next, rgb, 0, 0);
            prev = next;
        }
    }

    private static final double 芯面占比=.52;
    /** 亮芯内部保留一段连续的亮面，随后柔和过渡到外晕。 */
    void 芯面(Vec3 中心,double 半径,double 亮,int 色) {
        var 轴=right;
        for(int i=1;i<=32;i++) {
            double 角=i*PI/16;
            var 下=right.scale(cos(角)).add(up.scale(sin(角)));
            var 首=中心.add(轴.scale(半径*芯面占比));
            var 尾=中心.add(下.scale(半径*芯面占比));
            点(中心,色,亮,.72*亮);
            点(首,色,.8*亮,.60*亮);
            点(尾,色,.8*亮,.60*亮);
            羽化(首,尾,中心.add(轴.scale(半径)),中心.add(下.scale(半径)),色,亮*.8);
            轴=下;
        }
    }

    private void 羽化(Vec3 a,Vec3 b,Vec3 外a,Vec3 外b,int 色,double 亮) {
        点(a,色,亮,.75*亮);
        点(b,色,亮,.75*亮);
        点(外a,色,0,0);
        点(b,色,亮,.75*亮);
        点(外a,色,0,0);
        点(外b,色,0,0);
    }

    void 芯带(Vec3 a,Vec3 b,Vec3 根,Vec3 梢,double 半径,double 亮,int 色) {
        for(int 符号=-1;符号<=1;符号+=2) {
            var 首=a.add(根.scale(符号*半径*芯面占比));
            var 尾=b.add(梢.scale(符号*半径*芯面占比));
            点(a,色,亮,.72*亮);
            点(b,色,亮,.72*亮);
            点(首,色,.8*亮,.60*亮);
            点(b,色,亮,.72*亮);
            点(首,色,.8*亮,.60*亮);
            点(尾,色,.8*亮,.60*亮);
            羽化(首,尾,a.add(根.scale(符号*半径)),b.add(梢.scale(符号*半径)),色,.8*亮);
        }
    }

    // 相邻弧段共用端点法线，外缘无楔形缺口。
    void 带(Vec3 a, Vec3 b, Vec3 startNormal, Vec3 endNormal, double width, double light, int rgb) {
        for (int sign = -1; sign <= 1; sign += 2) {
            var outerA = a.add(startNormal.scale(sign * width));
            var outerB = b.add(endNormal.scale(sign * width));
            点(a, rgb, light, light*.65);
            点(b, rgb, light, light*.65);
            点(outerA, rgb, 0, 0);
            点(b, rgb, light, light*.65);
            点(outerA, rgb, 0, 0);
            点(outerB, rgb, 0, 0);
        }
    }

    private void 点(Vec3 p, int rgb, double light, double alpha) {
        rgb=底色.着色(rgb);
        float gain = (float) min(1, light) / 255f;
        mesh.addVertex(matrix, (float)(p.x-eye.x), (float)(p.y-eye.y), (float)(p.z-eye.z))
                .setColor((rgb >> 16) * gain, (rgb >> 8 & 255) * gain, (rgb & 255) * gain, (float) min(1,alpha));
    }
}
