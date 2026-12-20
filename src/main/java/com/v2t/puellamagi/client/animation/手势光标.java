package com.v2t.puellamagi.client.animation;

import com.v2t.puellamagi.client.heartseed.workspace.魔力开发空间;
import com.v2t.puellamagi.client.heartseed.flow.临场塑造;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.v2t.puellamagi.client.input.指向输入;
import com.v2t.puellamagi.system.heartseed.flow.雾团快照;
import com.v2t.puellamagi.foundation.client.render.即时网格;
import com.v2t.puellamagi.foundation.client.render.投影工具;
import com.v2t.puellamagi.常量;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Matrix4f;

/** 只监听手势会话。切线和光标共用屏幕投影，拖动则以虚拟游标反馈方向和速度。 */
@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT)
public final class 手势光标 {
    private static final int 白=0xFFF7FFFF, 蓝=0xFF79F4FF, 紫=0xFF9D8FFF, 暗=0xD00B1635;
    private final Matrix4f matrix;
    private final BufferBuilder buffer;

    private 手势光标(GuiGraphics g) {
        matrix=g.pose().last().pose();
        buffer=Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION_COLOR);
    }

    private static boolean 显示() {
        var mc=Minecraft.getInstance();
        return !mc.options.hideGui && (指向输入.手势中() || 魔力开发空间.操纵中()
                || 雾团快照.牵引中(mc.player)) && mc.getCameraEntity()==mc.player;
    }

    @SubscribeEvent public static void 隐藏准星(RenderGuiLayerEvent.Pre event) {
        if (VanillaGuiLayers.CROSSHAIR.equals(event.getName())
                && (显示() || 临场塑造.绘制中() && !临场塑造.转向中())) event.setCanceled(true);
    }

    @SubscribeEvent public static void 绘制(RenderGuiEvent.Post event) {
        if (!显示()) return;
        long now=Util.getNanos();
        GuiGraphics gui=event.getGuiGraphics();
        gui.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        try {
            var painter=new 手势光标(gui);
            painter.渲染(gui.guiWidth(),gui.guiHeight(),(float)(now*1e-9 % (Math.PI*2)));
            即时网格.绘制(painter.buffer);
        } finally {
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
        }
    }

    private void 渲染(int w,int h,float t) {
        float cx=w*.5f,cy=h*.5f;
        var frame=手势动画.当前帧();
        var path=指向输入.笔迹();
        if (魔力开发空间.光幕中()) {
            var 指针=魔力开发空间.指针();
            cx=(float)(指针.横()*w);
            cy=(float)(指针.纵()*h);
            if(魔力开发空间.显示笔尖()) {
                菱形(cx,cy,1.9f,暗);
                菱形(cx,cy,1.2f,白);
                return;
            }
        } else if (path!=null) {
            var start=投影(path.起点方向(),w,h);
            var end=投影(path.终点方向(),w,h);
            cx=end[0]; cy=end[1];
            光线(start[0],start[1],cx,cy);
            菱形(start[0],start[1],2.7f,蓝);
        } else if (!指向输入.划动中() && !雾团快照.牵引中(Minecraft.getInstance().player)) {
            cx+=frame.游标横()*h*(Minecraft.getInstance().options.getCameraType().isMirrored() ? -1 : 1);
            cy+=frame.游标纵()*h;
        }
        float glow=frame.光强();
        float radius=6.2f+.45f*(float)Math.sin(t*4)+glow;
        光晕(cx,cy,12+glow*4,0x6979F4FF);
        光晕(cx,cy,5+glow,0x9B99BFFF);
        for (int i=0;i<4;i++) {
            double a=i*Math.PI/2;
            float dx=(float)Math.cos(a),dy=(float)Math.sin(a);
            float r=radius-1.25f;
            float px=cx+dx*r,py=cy+dy*r;
            float tx=cx+dx*(radius+2.4f+glow*2),ty=cy+dy*(radius+2.4f+glow*2);
            菱边(px,py,tx,ty,1.25f,暗,暗);
            菱边(px,py,tx,ty,.78f,白,i%2==0 ? 蓝 : 紫);
        }
        菱形(cx,cy,4.25f,暗);
        菱形(cx,cy,3.45f,蓝);
        菱形(cx,cy,2.45f,0xFF153154);
        菱形(cx,cy,1.18f,白);
    }

    private static float[] 投影(Vec3 direction,int w,int h) {
        var camera=Minecraft.getInstance().gameRenderer.getMainCamera();
        // 正面第三人称朝向玩家，笔迹在相机背后。翻转深度，保留与手臂相同的屏幕方向。
        if (Minecraft.getInstance().options.getCameraType().isMirrored()) {
            var forward=new Vec3(camera.getLookVector());
            direction=direction.subtract(forward.scale(2*direction.dot(forward)));
        }
        var p=camera.getPosition().add(direction);
        var point=投影工具.投影到屏幕(p.x,p.y,p.z,w,h);
        if (point==null) return new float[]{w*.5f,h*.5f};
        if (!point.在摄像机前方() || point.screenX()<11 || point.screenY()<11 || point.screenX()>w-11 || point.screenY()>h-11)
            return 投影工具.钉到屏幕边缘(point.screenX(),point.screenY(),point.在摄像机前方(),w,h,11);
        return new float[]{point.screenX(),point.screenY()};
    }

    private void 点(float x,float y,int color) { buffer.addVertex(matrix,x,y,0).setColor(color); }

    private void 菱边(float ax,float ay,float bx,float by,float radius,int c1,int c2) {
        float length=(float)Math.hypot(bx-ax,by-ay);
        if (length<.001f) return;
        float dx=(ay-by)/length*radius,dy=(bx-ax)/length*radius;
        float mx=(ax+bx)*.5f,my=(ay+by)*.5f;
        点(ax,ay,c1); 点(mx+dx,my+dy,c1); 点(bx,by,c2);
        点(ax,ay,c1); 点(bx,by,c2); 点(mx-dx,my-dy,c1);
    }

    private void 菱形(float x,float y,float r,int color) { 菱边(x-r,y,x+r,y,r,color,color); }

    private void 光晕(float x,float y,float r,int color) {
        float px=r,py=0;
        for (int i=1;i<=24;i++) {
            double angle=-Math.PI*i/12;
            float dx=(float)Math.cos(angle)*r,dy=(float)Math.sin(angle)*r;
            点(x,y,color); 点(x+px,y+py,color&0xFFFFFF); 点(x+dx,y+dy,color&0xFFFFFF);
            px=dx;py=dy;
        }
    }

    private void 光线(float x1,float y1,float x2,float y2) {
        菱边(x1,y1,x2,y2,1.8f,0x7008163B,0x8F0A1644);
        菱边(x1,y1,x2,y2,3,0x309588FF,0x484CDEFF);
        菱边(x1,y1,x2,y2,1.25f,0x977ACDFF,0xCE73EFFF);
        菱边(x1,y1,x2,y2,.47f,0xE4E8F7FF,白);
    }
}
