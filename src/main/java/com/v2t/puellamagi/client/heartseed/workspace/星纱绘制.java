package com.v2t.puellamagi.client.heartseed.workspace;

import com.mojang.blaze3d.vertex.*;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.foundation.geometry.球组;
import com.v2t.puellamagi.foundation.client.surface.正交取景;
import com.v2t.puellamagi.system.heartseed.flow.魔力造型;
import net.minecraft.client.gui.GuiGraphics;
import com.v2t.puellamagi.system.heartseed.flow.布置空间;
import com.v2t.puellamagi.system.heartseed.flow.魔力作用;
import com.v2t.puellamagi.system.magic.约束场;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.system.heartseed.魔力底色;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.ArrayList;

import static java.lang.Math.*;

/** 在实际截面间连续铺纱，材质坐标取自未受压的路径。所有颜色、作用共用一次提交。 */
@EventBusSubscriber(modid=常量.MOD_ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class 星纱绘制 {
    private static ShaderInstance 程序;
    private final ArrayList<光段> 各段=new ArrayList<>();

    @SubscribeEvent public static void 注册(RegisterShadersEvent 事件) throws IOException {
        事件.registerShader(new ShaderInstance(事件.getResourceProvider(),资源工具.本mod("mana_veil"),
                DefaultVertexFormat.NEW_ENTITY),s->程序=s);
    }

    static boolean 就绪() {return 程序!=null;}

    static boolean 适用(魔力造型 形) {
        return 就绪() && 形.直段或点();
    }

    record 光段(Vec3 中心,球组 原形,球组 前形,球组 现形,double 帧,魔力作用 作用,Vec3 推向,
              int 底色,double 亮,boolean 选中,布置空间 预检,星纱余波 余波,约束场 约束) {}

    void 加入(光段 段) {各段.add(段);}

    /** 复杂轮廓保留原来的体雾，在实际支点显出运作纹理，不把面采样的首尾连成直线。 */
    void 显出作用(Vec3 中心,球组 轮廓,魔力造型 形,魔力作用 作用,Vec3 推向,int 色,double 亮,星纱余波 余波) {
        if(作用.equals(魔力作用.普通)) return;
        var 首=轮廓.各球().getFirst();
        var 核=球组.单球(形.类别()==魔力造型.种类.面 ? Math.max(首.半径(),形.展幅()*.56) : 首.半径());
        加入(new 光段(中心.add(首.偏移()),核,核,核,1,作用,推向,色,亮,false,null,余波,null));
    }

    void 绘制(RenderLevelStageEvent 事件,空间取景 视,double 刻) {
        if(各段.isEmpty() || !就绪()) return;
        绘制(事件.getPoseStack().last().pose(),视,刻,false);
    }

    /** 预览和世界使用相同的材质、相位与形状，正交镜头的观察方向处处相同。 */
    void 预览(GuiGraphics g,正交取景 镜头,int x,int y,double 刻) {
        if(各段.isEmpty()) return;
        var 视=new 空间取景(Vec3.ZERO,镜头.还原(new Vec3(1,0,0)).normalize(),
                镜头.还原(new Vec3(0,1,0)).normalize(),镜头.还原(new Vec3(0,0,-1)).normalize());
        var 矩阵=new Matrix4f(g.pose().last().pose()).translate(x,y,140).scale((float)镜头.单位())
                .rotate(镜头.视角().旋转()).scale(1,-1,1);
        绘制(矩阵,视,刻,true);
    }

    private void 绘制(Matrix4f 矩阵,空间取景 视,double 刻,boolean 正交) {
        var 图=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.NEW_ENTITY);
        var 交织=各段.size()>1?new 星纱交织():null;
        for(int i=0;i<各段.size();i++) 铺开(图,矩阵,视,各段.get(i),刻,交织,i,正交);
        if(交织!=null) 交织.遍历(结->绣合(图,矩阵,视,结));
        int 色=魔力底色.默认.值();
        程序.safeGetUniform("BaseTint").set((色>>16&255)/255f,(色>>8&255)/255f,(色&255)/255f);
        程序.safeGetUniform("Seconds").set((float)(刻/20));
        工坊光绘.提交(程序,图);
    }

    record 列(Vec3 中,Vec3 边,float 横,float 压,float 波,int 色) {}

    private static void 铺开(BufferBuilder 图,Matrix4f 矩阵,空间取景 视,光段 段,double 刻,星纱交织 交织,int 序,boolean 正交) {
        var 列表=段.原形.各球();
        int 末=列表.size()-1;
        var 起=列表.getFirst();
        var 轴=列表.getLast().偏移().subtract(起.偏移());
        double 径=起.半径(),长=轴.length();
        var 首=段.中心.add(起.偏移()).subtract(视.眼());
        var 眼向=正交?视.前():首.add(轴.scale(.5)).normalize();
        var 基向=长>1e-6?轴.scale(1/长):段.推向;
        var 横=基向.cross(眼向);
        double 侧见=横.length();
        // 掠过端面时逐渐交给世界空间的体纹，避免把整幅花纹挤在一条边上。
        var 边=侧见>1e-5?横.scale(1/侧见):视.下();
        var 切=边.cross(眼向).reverse().normalize();
        if(切.lengthSqr()==0) 切=视.右();
        float 施=(float)基向.dot(段.推向);
        float 滞=段.作用.有(魔力作用.种类.阻滞)?1:0;
        float 亮=(float)clamp(段.亮,0,1);
        float 展=(float)(长/径);
        if(段.余波!=null) 段.余波.清理(刻);
        int 标记=(段.选中?1:0) | (段.作用.有(魔力作用.种类.约束)?2:0) | (段.作用.有(魔力作用.种类.感应)?4:0);
        if(段.作用.实体化()) 标记|=8;
        double 侧显=末==0?1:Math.clamp(侧见/.48,0,1);
        侧显=侧显*侧显*(3-2*侧显);
        var 光=new 光性(展,亮*(float)侧显,施,滞,标记,0);
        var 体纹=new 星纱体纹(图,矩阵,视,基向,展,亮,施,滞,标记,刻,侧显);
        if(末==0 && 段.约束!=null)
            体纹.汇流(首,径,段.约束.点半径(),段.底色);
        var 反向=基向.reverse();
        列 前=null;
        for(int i=0;i<=末;i++) {
            var a=段.前形.各球().get(i);
            var b=段.现形.各球().get(i);
            var 点=段.中心.add(a.偏移().lerp(b.偏移(),段.帧)).subtract(视.眼());
            double 竖=a.半径()+(b.半径()-a.半径())*段.帧;
            double 宽=a.横径()+(b.横径()-a.横径())*段.帧;
            var 侧=边.scale(2.1*sqrt(宽*宽*边.horizontalDistanceSqr()+竖*竖*边.y*边.y));
            float x=末==0?0:i==末?展:展*i/末;
            float 压=(float)clamp(1-竖/列表.get(i).半径(),0,1);
            float 波=段.余波==null?0:段.余波.强度(x,刻);
            boolean 受阻=段.预检!=null && 段.预检.受阻(i);
            int 色=受阻?0xff564b:段.底色;
            if(交织!=null && !受阻) {
                var 内向=末==0?Vec3.ZERO:i==0?基向:i==末?反向:Vec3.ZERO;
                交织.加入(new 星纱交织.截面(序,点,宽,竖,色,亮,内向),i==0 || i==末);
            }
            体纹.截面(点,宽,竖,x,压,波,色);
            var 本列=new 列(点,侧,x,压,波,色);
            if(i==0) 前=new 列(点.subtract(切.scale(径*1.7)),侧,-1.7f,压,波,色);
            if(光.亮>0) 接(图,矩阵,前,本列,光);
            前=本列;
            if(i==末 && 光.亮>0) {
                var 尾=new 列(点.add(切.scale(径*1.7)),侧,展+1.7f,压,波,色);
                接(图,矩阵,本列,尾,光);
            }
        }
    }

    private static void 绣合(BufferBuilder 图,Matrix4f 矩阵,空间取景 视,星纱交织.结 结) {
        var 心=结.中();
        var 向=结.轴();
        var 法=心.normalize();
        var 横=向.subtract(法.scale(向.dot(法)));
        if(横.lengthSqr()<1e-8) 横=视.右();
        var 切=横.normalize().scale(结.径()*1.26);
        var 边=切.cross(法).scale(2.1);
        var 左=new 列(心.subtract(切),边,-1,0,0,结.甲().色());
        var 右=new 列(心.add(切),边,1,0,0,结.乙().色());
        接(图,矩阵,左,右,new 光性(0,min(结.甲().亮(),结.乙().亮()),0,0,0,1));
    }

    record 光性(float 长,float 亮,float 推,float 滞,int 标记,int 层) {}

    static void 接(BufferBuilder 图,Matrix4f 矩阵,列 a,列 b,光性 光) {
        顶点(图,矩阵,a,-1,光);
        顶点(图,矩阵,a, 1,光);
        顶点(图,矩阵,b, 1,光);
        顶点(图,矩阵,b,-1,光);
    }

    private static void 顶点(BufferBuilder 图,Matrix4f 矩阵,列 a,int 边,光性 光) {
        var 点=a.中.add(a.边.scale(边));
        图.addVertex(矩阵,(float)点.x,(float)点.y,(float)点.z)
                .setColor(a.色>>16&255,a.色>>8&255,a.色&255,round(255*光.亮))
                .setUv(a.横,光.长).setUv1(边,光.标记).setUv2(round(a.压*32767),round(a.波*32767))
                .setNormal(光.推,光.滞,光.层);
    }
}
