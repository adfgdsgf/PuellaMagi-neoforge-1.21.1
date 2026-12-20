package com.v2t.puellamagi.client.heartseed.workspace;

import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.v2t.puellamagi.foundation.client.render.即时网格;
import com.v2t.puellamagi.foundation.client.surface.光幕组;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.client.heartseed.魔力光绘;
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
    private static ShaderInstance 幕,雾,雾层,雾密度;
    private static final net.minecraft.resources.ResourceLocation 星空=资源工具.GUI纹理("heart_seed/astral_sky");
    private 工坊光绘() {}

    @SubscribeEvent public static void 注册(RegisterShadersEvent 事件) throws IOException {
        事件.registerShader(new ShaderInstance(事件.getResourceProvider(),资源工具.本mod("studio_glass"),
                DefaultVertexFormat.POSITION_TEX),s->幕=s);
        事件.registerShader(new ShaderInstance(事件.getResourceProvider(),资源工具.本mod("studio_field"),
                DefaultVertexFormat.POSITION_TEX_COLOR),s->雾密度=s);
        事件.registerShader(new ShaderInstance(事件.getResourceProvider(),资源工具.本mod("studio_mist"),
                DefaultVertexFormat.POSITION_TEX),s->雾=s);
        事件.registerShader(new ShaderInstance(事件.getResourceProvider(),资源工具.本mod("studio_coating"),
                DefaultVertexFormat.POSITION_TEX_COLOR),s->雾层=s);
    }

    static void 显影(BufferBuilder 图,double 时,double 亮,魔力底色 色) {
        显现(雾层,图,时,亮,色,false);
    }

    private static void 显现(ShaderInstance 程序,BufferBuilder 图,double 时,double 亮,魔力底色 底色,boolean 立体) {
        int 色=底色.值();
        程序.safeGetUniform("Flow").set((float)时,雾光浓度.基准,立体?1f:0f,(float)亮);
        程序.safeGetUniform("Tint").set((色>>16&255)/255f,(色>>8&255)/255f,(色&255)/255f);
        提交(程序,图);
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

    static void 底幕(RenderLevelStageEvent 事件,光幕组.幕<?> 页,double 时,double 明度) {
        if(幕==null || 页.进度()<.01) return;
        var m=页.面().矩阵(事件.getPoseStack().last().pose(),事件.getCamera().getPosition());
        float w=(float)页.半宽(),h=(float)页.半高();
        幕.safeGetUniform("Flow").set(w,h,(float)时,(float)(页.进度()*明度));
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
        private 雾光纵深 纵深;

        /** 世界造型用第四通道保留观察深度，工坊仍用它记录保形比例。 */
        void 量深(Vec3 中心,com.v2t.puellamagi.foundation.geometry.球组 形) {
            纵深=雾光纵深.测量(视,中心,形);
        }
        云(RenderLevelStageEvent 事件,空间取景 视,double 时间) {
            this(事件.getPoseStack().last().pose(),视,时间);
        }
        云(Matrix4f 矩阵,空间取景 视,double 时间) {
            this.视=视; this.时间=时间;
            this.矩阵=矩阵;
            图=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
        }
        private double 横展=1;
        void 横展(double 比) {横展=比;}
        void 落点(Vec3 位置,double 核径,double 晕径,double 提示,double 贡献,float 浓度) {
            if(贡献<=0 || 核径<=0 || 浓度<=0) return;
            var v=位置.subtract(视.眼());
            double 深=v.dot(视.前());
            if(深<.12) return;
            if(纵深!=null) 提示=纵深.近度(深);
            double r=Math.max(核径*1.6,晕径);
            int 核比=(int)Math.round(255*核径*1.6/r);
            double 纵展=横展==1?1:Math.sqrt(1+(横展*横展-1)*视.前().y*视.前().y);
            for(int i=0;i<4;i++) {
                int a=i<2?-1:1,b=i==1||i==2?1:-1;
                var p=v.add(视.右().scale(a*r*横展)).add(视.下().scale(b*r*纵展));
                // 同处各份按贡献分摊光学厚度，浓度由实际分布决定。
                图.addVertex(矩阵,(float)p.x,(float)p.y,(float)p.z).setUv((float)贡献,浓度)
                        .setColor(a>0?255:0,b>0?255:0,核比,(int)(提示*255));
            }
        }
        void 显示() {显示(魔力底色.读取(net.minecraft.client.Minecraft.getInstance().player));}
        void 显示(魔力底色 底色) {
            var 网=图.build();
            if(网==null) return;
            try(var 场=雾光缓冲.开始()) {
                场.累加(雾密度,网);
            }
            // 前一步已经按世界深度筛过所有贡献，纹理只在最终屏幕像素上计算一次。
            int 旧=RenderSystem.getShaderTexture(0);
            try {
                RenderSystem.setShaderTexture(0,雾光缓冲.纹理());
                var 页=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX);
                页.addVertex(-1,-1,0).setUv(0,0);
                页.addVertex(1,-1,0).setUv(1,0);
                页.addVertex(1,1,0).setUv(1,1);
                页.addVertex(-1,1,0).setUv(0,1);
                显现(雾,页,时间,1,底色,纵深!=null);
            } finally {RenderSystem.setShaderTexture(0,旧);}
        }
    }
}
