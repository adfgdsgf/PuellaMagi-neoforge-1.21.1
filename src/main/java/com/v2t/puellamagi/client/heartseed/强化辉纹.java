package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.魔力底色;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.v2t.puellamagi.client.transformation.model.随身光层;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.魔法少女模组;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import java.io.IOException;
import java.util.function.Function;
import static com.v2t.puellamagi.system.heartseed.enhance.强化分配.部位.*;

@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public record 强化辉纹(强化过渡 状态,double 时刻,double 臂,double 身,double 腿,double 入场,魔力底色 底色) implements 随身光层 {
    private static ShaderInstance 程序;

    @SubscribeEvent public static void 注册(RegisterShadersEvent e) {
        程序=null;
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(),资源工具.本mod("body_veil"),
                    DefaultVertexFormat.NEW_ENTITY),s->程序=s);
        } catch(IOException ex) {魔法少女模组.LOGGER.error("无法载入强化辉纹",ex);}
    }

    public static 随身光层 取(Player p,float 帧) {
        var 迹=强化反馈.读取(p);
        if(程序==null || 迹==null || 迹.显影().熄灭(p.tickCount+帧)) return null;
        return new 强化辉纹(迹.显影(),p.tickCount+帧,迹.施力(帧),迹.受击(),迹.支撑(帧),迹.汇入(帧),魔力底色.读取(p));
    }

    static 随身光层 预览(强化过渡 状态,double 时,魔力底色 色) {
        if(程序==null) return null;
        return new 强化辉纹(状态,时,.18,.18,.18,状态.余辉(时),色);
    }

    @Override public VertexConsumer 顶点(MultiBufferSource buffers,ResourceLocation texture) {
        return buffers.getBuffer(纹层.材质.apply(texture));
    }
    @Override public int 底色值() {return 底色.值();}
    @Override public int 相位() {return (int)(时刻*64)&32767;}
    @Override public int 色值(String 名) {
        return switch(名) {
            case "LeftArm","RightArm" -> 调色(状态.强度(双臂,时刻),臂);
            case "LeftLeg","RightLeg" -> 调色(状态.强度(双腿,时刻),腿);
            case "UpBody","DownBody","AllBody" -> 调色(状态.强度(躯干,时刻),身);
            // 保留皮肤、眼睛和表情。仅在全身供能时让鬓发、发带和帽沿接住少许余光。
            case "HairFront","HairBack","LongHair","TempleLocks","Fringe","Bonnet" -> 发梢();
            case "Head" -> -1;
            default -> 0;
        };
    }
    private int 发梢() {
        double 量=Math.min(状态.强度(双臂,时刻),Math.min(状态.强度(双腿,时刻),状态.强度(躯干,时刻)));
        return 量<=0?-1:调色(量,身)|0x02000000;
    }

    private int 调色(double 强,double 脉冲) {
        if(强<=0) return -1;
        return 0x01000000 | (int)(255*强/(强+1.5))<<16
                | (int)(255*Math.min(1,脉冲))<<8 | (int)(255*入场);
    }
    private static final class 纹层 extends RenderType {
        private 纹层() {super("body_veil",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,256,false,false,()->{},()->{});}
        static final Function<ResourceLocation,RenderType> 材质=net.minecraft.Util.memoize(id->
                create("body_veil",DefaultVertexFormat.NEW_ENTITY,VertexFormat.Mode.QUADS,1536,false,false,
                        CompositeState.builder().setShaderState(new ShaderStateShard(()->程序))
                                .setTextureState(new TextureStateShard(id,false,false)).setCullState(NO_CULL)
                                .setWriteMaskState(COLOR_WRITE).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                                .createCompositeState(false)));
    }
}
