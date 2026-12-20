package com.v2t.puellamagi.system.heartseed.flow;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.v2t.puellamagi.foundation.geometry.球组;
import net.minecraft.world.phys.Vec3;
import java.util.List;

/** 只保存创作参数。首点是空间摆放的支点，其余都是相对支点的局部偏移。 */
public record 魔力造型(List<球组.球> 截点, double 展幅, Vec3 法向, boolean 沿面) {
    public static final double 初始半径=.36f;
    public static final double 最细=初始半径/6,最粗=初始半径*2,面厚=初始半径/2;
    public static final double 最大展幅=初始半径*5,最大跨度=最大展幅*2;
    // 自制作品和旧自由笔迹有编辑范围。世界中的两点直段只保存两个端点，落地时另验空间和资源。
    public static final int 最大点数=32;
    public static final double 最大行程=最大跨度*4;

    public enum 种类 { 点,线,面 }
    public static final 魔力造型 初始=点(初始半径);
    public 魔力造型 { 截点=List.copyOf(截点); }
    public static 魔力造型 点(double 径) {
        return new 魔力造型(List.of(new 球组.球(Vec3.ZERO,径)),0,Vec3.ZERO,false);
    }
    public static 魔力造型 路径(List<球组.球> 点) {
        return new 魔力造型(点,0,Vec3.ZERO,false);
    }
    public static 魔力造型 面(double 展幅,Vec3 法向,boolean 沿面) {
        return new 魔力造型(List.of(new 球组.球(Vec3.ZERO,面厚)),展幅,法向,沿面);
    }

    public 种类 类别() {return 展幅>0 ? 种类.面 : 截点.size()>1 ? 种类.线 : 种类.点;}
    public boolean 直段或点() {return 截点.size()<=2 && 类别()!=种类.面;}
    public double 半径() {return 截点.getFirst().半径();}

    public double 路径长度() {
        double 长=0;
        for(int i=1;i<截点.size();i++) 长+=截点.get(i).偏移().distanceTo(截点.get(i-1).偏移());
        return 长;
    }

    public boolean 有效() {
        if(展幅==0 && 截点.size()==2) {
            return !沿面 && 法向.lengthSqr()==0 && 截点.getFirst().偏移().lengthSqr()==0
                    && 截点.stream().allMatch(v->v.半径()>=最细 && v.半径()<=最粗 && Double.isFinite(v.偏移().lengthSqr()));
        }
        return 适合构思();
    }

    public boolean 适合构思() {
        if (截点.isEmpty() || 截点.size()>最大点数 || 截点.getFirst().偏移().lengthSqr()!=0) return false;
        double 总长=0;
        Vec3 前=Vec3.ZERO;
        for(var 点:截点) {
            if (!(点.半径()>=最细 && 点.半径()<=最粗 && 点.偏移().length()<=最大跨度+1e-7)) return false;
            总长+=前.distanceTo(点.偏移());
            前=点.偏移();
        }
        if (总长>最大行程) return false;
        if (展幅==0) return !沿面 && 法向.lengthSqr()==0;
        return 截点.size()==1 && 半径()==面厚 && 展幅>=面厚 && 展幅<=最大展幅
                && Math.abs(法向.lengthSqr()-1)<1e-5;
    }

    private static final Codec<Vec3> 有限点=Vec3.CODEC.validate(v->Double.isFinite(v.lengthSqr())
            ? DataResult.success(v) : DataResult.error(()->"不合法的造型坐标"));
    private static final Codec<球组.球> 节点=RecordCodecBuilder.create(i->i.group(
            有限点.fieldOf("offset").forGetter(球组.球::偏移),
            Codec.doubleRange(最细,最粗).fieldOf("radius").forGetter(球组.球::半径)).apply(i,球组.球::new));
    public static final Codec<魔力造型> 编码=RecordCodecBuilder.<魔力造型>create(i->i.group(
            节点.listOf(1,最大点数).fieldOf("nodes").forGetter(魔力造型::截点),
            Codec.doubleRange(0,最大展幅).fieldOf("spread").forGetter(魔力造型::展幅),
            有限点.fieldOf("normal").forGetter(魔力造型::法向),
            Codec.BOOL.fieldOf("wrap").forGetter(魔力造型::沿面)).apply(i,魔力造型::new))
            .validate(v->v.有效()?DataResult.success(v):DataResult.error(()->"无效魔力造型"));
}
