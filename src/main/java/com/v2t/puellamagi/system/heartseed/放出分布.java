package com.v2t.puellamagi.system.heartseed;

import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;
import static java.lang.Math.*;

/** 星位选择轴线和权重。每道在等立体角扇区内各取一个方向，星位之间的份额不变。 */
public final class 放出分布 {
    private 放出分布() {}
    private static final double 基准满蓄半径=7.5;

    public static List<魔力弹道.分支> 齐射(List<魔力弹道.分支> 轴线,放出节奏 规则,DoubleSupplier 随机) {
        int 数=规则.每道弹数();
        if(数==1) return 轴线;
        if(轴线.size()*数>放出阵列.最大分支) throw new IllegalArgumentException("每发弹道过多");
        double 步长=2*PI/数,边界=cos(toRadians(规则.散角()));
        var 各支=new ArrayList<魔力弹道.分支>(轴线.size()*数);
        for(var 轴:轴线) {
            var 前=轴.方向().normalize();
            var 横=前.cross(abs(前.y)>.99?new Vec3(1,0,0):new Vec3(0,1,0)).normalize();
            var 纵=前.cross(横);
            double 相位=随机.getAsDouble()*2*PI;
            for(int i=0;i<数;i++) {
                double 角=相位+步长*(i+随机.getAsDouble());
                double 正=1-随机.getAsDouble()*(1-边界),侧=sqrt(max(0,1-正*正));
                var 方向=前.scale(正).add(横.scale(侧*cos(角))).add(纵.scale(侧*sin(角)));
                各支.add(new 魔力弹道.分支(方向,轴.权重()));
            }
        }
        return 各支;
    }

    /** 每枚弹按到达时的实际份量求范围。超过基础弹的部分决定铺开的面积，伤害仍共用整枚弹的份量。 */
    public static double 扩散半径(double 到达份量) {
        double 基准=放出供给.即发.份量();
        double 额外份量=到达份量-基准;
        // 逐刻累加再均分可能略高于整份。按受击与网络使用的浮点精度消除尾差。
        if(额外份量<=Math.ulp((float)基准)) return 0;
        return 基准满蓄半径*sqrt(额外份量/放出供给.基准满蓄增量);
    }

    /** 边缘只获得一部分，多个目标合计最多取得本次送达的全部魔力。 */
    static <T> void 分配(java.util.Map<T,Double> 权重,double 总量,java.util.function.BiConsumer<T,Double> 交付) {
        double 单份=总量/max(1,权重.values().stream().mapToDouble(Double::doubleValue).sum());
        权重.forEach((目标,权)->交付.accept(目标,权*单份));
    }

    static double 权重(double 距离平方,double 半径) {
        if(半径<=0) return 0;
        double 余=max(0,1-距离平方/(半径*半径));
        return 余*余;
    }
}
