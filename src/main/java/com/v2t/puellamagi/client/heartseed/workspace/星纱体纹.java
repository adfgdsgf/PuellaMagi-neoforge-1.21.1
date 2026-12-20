package com.v2t.puellamagi.client.heartseed.workspace;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.v2t.puellamagi.client.heartseed.workspace.星纱绘制.列;
import com.v2t.puellamagi.client.heartseed.workspace.星纱绘制.光性;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import static java.lang.Math.*;

/** 截面上的丝束沿同一世界轴穿插。观察方向只影响光晕宽度，不改变纹路的空间位置。 */
final class 星纱体纹 {
    private static final int 股数=5;
    private static final double 黄金角=PI*(3-sqrt(5));
    private final BufferBuilder 图;
    private final Matrix4f 矩阵;
    private final 空间取景 视;
    private final Vec3 横,纵;
    private final double 秒;
    private final float 亮;
    private final 光性 纹;
    private final 列[] 上列=new 列[股数],待连=new 列[股数];
    private Vec3 前心;
    private double 前宽,前高;
    private float 前距,前压,前波;
    private final double 端显;

    星纱体纹(BufferBuilder 图,Matrix4f 矩阵,空间取景 视,Vec3 轴,float 展,float 亮,float 推,float 滞,int 标记,double 刻,double 侧显) {
        this.图=图;
        this.矩阵=矩阵;
        this.视=视;
        端显=1-侧显;
        this.亮=亮;
        秒=刻/20;
        var 参照=abs(轴.y)<.99?new Vec3(0,1,0):new Vec3(1,0,0);
        横=轴.cross(参照).normalize();
        纵=横.cross(轴);
        纹=new 光性(展,亮*(float)(.88-.61*侧显),推,滞,标记,-1);
    }

    void 截面(Vec3 心,double 宽,double 高,float x,float 压,float 波,int 色) {
        if(纹.长()==0) return;
        // 按投影尺寸细分，端面看得到的近处弧段需要更多切线样本。
        if(前心!=null) {
            double 像素=空间取景.焦距*宽/max(宽,心.length());
            int n=clamp((int)ceil(sqrt(像素*(.2+.8*端显)/4)),1,8);
            for(int j=1;j<n;j++) {
                float 比=(float)j/n;
                穿插(前心.lerp(心,比),前宽+(宽-前宽)*比,前高+(高-前高)*比,
                        前距+(x-前距)*比,前压+(压-前压)*比,前波+(波-前波)*比,色);
            }
        }
        穿插(心,宽,高,x,压,波,色);
        前心=心;前宽=宽;前高=高;前距=x;前压=压;前波=波;
        if(x>=纹.长()) for(int i=0;i<股数;i++) 补边(i,null,宽);
    }

    private void 穿插(Vec3 心,double 宽,double 高,float x,float 压,float 波,int 色) {
        double 缩=.3+.7*min(1,min(x,纹.长()-x)/1.9);
        for(int i=0;i<股数;i++) {
            double 相=TAU*i/股数;
            double 旋=相+(.42*x+.32*sin(.74*x+相+秒*.74))*(i%2==0?1:-1)+.26*sin(秒+相);
            double 距=缩*(.61+.29*cos(.87*x+相*2+秒*.69));
            var 径向=横.scale(cos(旋)).add(纵.scale(sin(旋))).multiply(宽,高,宽);
            var 点=心.add(径向.scale(距));
            补边(i,new 列(点,Vec3.ZERO,x,压,波,色),宽);
        }
    }

    /** 用相邻两段的共同切线定宽，避免端视时急弯内侧翻过中心，露出放射状三角边。 */
    private void 补边(int i,列 后,double 宽) {
        var 中=待连[i];
        待连[i]=后;
        if(中==null) return;
        var 前=上列[i];
        var 切=(后==null?中:后).中().subtract((前==null?中:前).中()).normalize();
        var 边=切.cross(中.中()).normalize();
        if(边.lengthSqr()==0) 边=前==null?视.右():前.边().normalize();
        if(前!=null && 边.dot(前.边())<0) 边=边.reverse();
        double 半宽=宽*(.34+.06*端显);
        if(前!=null && 后!=null) {
            var 入=中.中().subtract(前.中());
            var 出=后.中().subtract(中.中());
            double 弯=出.normalize().subtract(入.normalize()).length();
            if(弯>0) 半宽=min(半宽,min(入.length(),出.length())/弯);
        }
        var 本=new 列(中.中(),边.scale(半宽),中.横(),中.压(),中.波(),中.色());
        if(前!=null) 星纱绘制.接(图,矩阵,前,本,纹);
        上列[i]=本;
    }

    /** 按实际引力范围分布向内的短流迹。离散亮丝只提示方向，不画实心外壳。 */
    void 汇流(Vec3 心,double 径,double 范围,int 色) {
        if(范围<=径) return;
        var 光=new 光性(1,亮,0,0,16,-1);
        int 数=24;
        for(int i=0;i<数;i++) {
            double 相=秒*.64+i*.61803398875;
            double 进=相-floor(相),纬=1-2*(i+.5)/数;
            double 角=i*黄金角+秒*.13;
            var 径向=new Vec3(cos(角)*sqrt(1-纬*纬),纬,sin(角)*sqrt(1-纬*纬));
            var 切=new Vec3(-sin(角),0,cos(角));
            列 前=null;
            for(int j=0;j<=6;j++) {
                double u=j/6.,t=clamp(进+(u-.5)*.25,0,1);
                double 长=范围*(1-t)+径*.18*t;
                var 点=心.add(径向.scale(长)).add(切.scale(sin(PI*t)*长*.21));
                var 边=径向.cross(点).normalize().scale(径*.23);
                var 本=new 列(点,边,(float)u,0,(float)(sin(PI*进)),色);
                if(前!=null) 星纱绘制.接(图,矩阵,前,本,光);
                前=本;
            }
        }
    }
}
