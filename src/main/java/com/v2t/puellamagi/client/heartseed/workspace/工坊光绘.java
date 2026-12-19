package com.v2t.puellamagi.client.heartseed.workspace;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.v2t.puellamagi.foundation.client.render.即时网格;
import com.v2t.puellamagi.foundation.client.surface.光幕组;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.常量;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import java.io.IOException;

@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class 工坊光绘 {
    private static ShaderInstance 幕,雾,雾层;
    private static final net.minecraft.resources.ResourceLocation 星空=资源工具.GUI纹理("heart_seed/astral_sky");
    private 工坊光绘() {}

    @SubscribeEvent public static void 注册(RegisterShadersEvent 事件) throws IOException {
        事件.registerShader(new ShaderInstance(事件.getResourceProvider(),资源工具.本mod("studio_glass"),
                DefaultVertexFormat.POSITION_TEX),s->幕=s);
        事件.registerShader(new ShaderInstance(事件.getResourceProvider(),资源工具.本mod("studio_mist"),
                DefaultVertexFormat.POSITION_TEX_COLOR),s->雾=s);
        事件.registerShader(new ShaderInstance(事件.getResourceProvider(),资源工具.本mod("studio_coating"),
                DefaultVertexFormat.POSITION_TEX_COLOR),s->雾层=s);
    }

    static void 显影(BufferBuilder 图,double 时,double 亮) {
        雾层.safeGetUniform("Flow").set((float)时,0,0,(float)亮);
        提交(雾层,图);
    }

    private static void 提交(ShaderInstance 程序,BufferBuilder 图) {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE,GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(()->程序);
        try { 即时网格.绘制(图); }
        finally {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
    }

    static void 底幕(RenderLevelStageEvent 事件,光幕组.幕<?> 页,double 时) {
        if(幕==null || 页.进度()<.01) return;
        var m=页.面().矩阵(事件.getPoseStack().last().pose(),事件.getCamera().getPosition());
        float w=(float)页.半宽(),h=(float)页.半高();
        幕.safeGetUniform("Flow").set(w,h,(float)时,(float)页.进度());
        RenderSystem.setShaderTexture(0,星空);
        var 图=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
        w+=9; h+=9;
        图.addVertex(m,-w,-h,-1).setUv(-w,-h);
        图.addVertex(m,-w,h,-1).setUv(-w,h);
        图.addVertex(m,w,h,-1).setUv(w,h);
        图.addVertex(m,w,-h,-1).setUv(w,-h);
        提交(幕,图);
    }

    static final class 云 {
        private final BufferBuilder 图;
        private final Matrix4f 矩阵;
        private final 空间取景 视;
        private final double 时间;
        云(RenderLevelStageEvent 事件,空间取景 视,double 时间) {
            this.视=视; this.时间=时间;
            矩阵=事件.getPoseStack().last().pose();
            图=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
        }
        void 落点(Vec3 位置,double 径,int 序号,double 贴身,boolean 指向,double 亮) {
            var v=位置.subtract(视.眼());
            if(v.dot(视.前())<.12 || 亮<=0) return;
            // 浓度可高于原始点或远低于它。压缩到颜色通道，明暗在片元中还原。
            int 光=(int)Math.round(255*Math.sqrt(亮/(亮+3)));
            if(光==0) return;
            double t=时间*1.25+序号*2.399963;
            double r=径*(.91+.12*Math.sin(t*.79));
            double x=Math.cos(t)*r*.105,y=Math.sin(t*1.23)*r*.118;
            for(int i=0;i<4;i++) {
                int a=i<2?-1:1,b=i==1||i==2?1:-1;
                var p=v.add(视.右().scale(x+a*r)).add(视.下().scale(y+b*r));
                图.addVertex(矩阵,(float)p.x,(float)p.y,(float)p.z).setUv(a,b)
                        .setColor((序号*137)&255,(int)(贴身*120),指向?255:0,光);
            }
        }
        void 显示(int 色) {
            雾.safeGetUniform("Flow").set((float)时间,0f,0f,0f);
            雾.safeGetUniform("Tint").set((色>>16&255)/255f,(色>>8&255)/255f,(色&255)/255f);
            提交(雾,图);
        }
    }
}
