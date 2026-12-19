package com.v2t.puellamagi.client.heartseed.workspace;

import com.mojang.blaze3d.vertex.*;
import com.v2t.puellamagi.foundation.client.surface.光幕;
import com.v2t.puellamagi.foundation.client.surface.操作表面;
import com.v2t.puellamagi.system.heartseed.workspace.魔力分布;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.Arrays;
import static java.lang.Math.*;

/** 在当前可见表面累加雾层。取样使用落笔的同一表面，和模型、皮肤或背景的配色无关。 */
final class 雾层显影 {
    private 操作表面 上次表面;
    private 魔力分布.参照 上次区域;
    private long 投影版本=-1;
    private 魔力分布 上次;
    private long 过渡版本;
    private final int 横,纵,宽;
    private final float[] 范围,场,已到达;
    private final Vec3[] 采样;
    private final int[] 有面;
    private int 数量;
    private double 近面;
    private boolean 有雾;

    雾层显影(int 横,int 纵) {
        this.横=横;this.纵=纵;
        宽=横*2+1;
        场=new float[宽*(纵*2+1)];
        范围=new float[场.length];
        已到达=new float[场.length];
        采样=new Vec3[场.length];
        有面=new int[场.length];
    }

    /** 遮挡只决定每条观察射线落在哪一层，不能裁掉被挡住的雾心对邻近位置的贡献。 */
    private void 取表面(操作表面 面,long 版本) {
        if(面==上次表面 && 版本==投影版本) return;
        近面=Double.NEGATIVE_INFINITY;
        数量=0;
        for(int y=-纵;y<=纵;y++) for(int x=-横;x<=横;x++) {
            var 点=面.落点(new Vec3(x,y,0),0);
            if(点==null) continue;
            int i=(y+纵)*宽+x+横;
            采样[i]=点;
            有面[数量++]=i;
            近面=max(近面,面.投影(点).z);
        }
        上次表面=面;
        投影版本=版本;
    }

    boolean 计算(魔力分布 图,魔力分布.参照 区,操作表面 面,long 版本,雾团过渡 过渡) {
        long 帧=过渡==null?-1:过渡.版本();
        if(上次==图 && 上次表面==面 && 上次区域==区 && 版本==投影版本 && 帧==过渡版本) return 有雾;
        取表面(面,版本);
        上次区域=区;
        上次=图;
        过渡版本=帧;
        有雾=false;
        Arrays.fill(范围,0);
        Arrays.fill(场,0);
        Arrays.fill(已到达,0);
        for(int i=0;i<图.各份().size();i++) {
            var 微=图.各份().get(i);
            if(微.所属()!=区) continue;
            double 比=过渡==null?1:过渡.贴合(i);
            for(int j=0;j<数量;j++) {
                int k=有面[j];
                double 核=微.覆盖(采样[k]);
                if(核<=0) continue;
                范围[k]=max(范围[k],(float)核);
                float 强度=(float)(核*微.相对份量());
                场[k]+=强度;
                已到达[k]+=(float)(强度*比);
                有雾=true;
            }
        }
        return 有雾;
    }

    float 覆盖(int x,int y) {return 范围[(y+纵)*宽+x+横];}
    float 浓淡(int x,int y) {return 场[(y+纵)*宽+x+横];}

    void 显示(RenderLevelStageEvent 事件,光幕 幕,double 时,double 亮) {
        if(亮<.01 || !有雾) return;
        var 眼=幕.局部(事件.getCamera().getPosition());
        if(眼.z<近面+2) return;
        // 沿观察射线移到可见面之前，保持透视下轮廓与取点一致。
        var 轴=幕.矩阵(事件.getPoseStack().last().pose(),事件.getCamera().getPosition());
        float z=(float)近面+1,k=(float)(z/眼.z);
        轴.translate((float)眼.x*k,(float)眼.y*k,z).scale(1-k,1-k,1);
        var 图=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
        for(int y=-纵;y<纵;y++) for(int x=-横;x<横;x++) {
            if(浓淡(x,y)+浓淡(x+1,y)+浓淡(x,y+1)+浓淡(x+1,y+1)==0) continue;
            顶点(图,轴,x,y);
            顶点(图,轴,x,y+1);
            顶点(图,轴,x+1,y+1);
            顶点(图,轴,x+1,y);
        }
        工坊光绘.显影(图,时,亮);
    }

    private void 顶点(BufferBuilder 图,Matrix4f 轴,int x,int y) {
        // 轮廓取决于分布，显现程度取决于抵达的份量，避免过渡中的薄雾被误画成一整片金边。
        int i=(y+纵)*宽+x+横;
        double 进度=场[i]>0?min(1,已到达[i]/场[i]):0;
        图.addVertex(轴,x,y,0).setUv(场[i],(float)(y*.22+sin(x*.22+y*.14)+.7*cos(y*.33-x*.11)))
                .setColor((int)round(255*范围[i]),255,255,(int)round(255*进度));
    }
}
