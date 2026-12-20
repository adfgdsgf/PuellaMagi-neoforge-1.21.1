package com.v2t.puellamagi.foundation.geometry;

import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.function.Function;

/** 只在可见线段内比较命中。相等时保留先提交者，目标归属与类别优先级由调用者决定。 */
public final class 准星选取<T> {
    private final Vec3 从,到;
    private double 最近=Double.POSITIVE_INFINITY;
    private T 选中;

    public 准星选取(Vec3 从,Vec3 到,T 未命中) {
        this.从=从;
        this.到=到;
        选中=未命中;
    }

    public T 结果() {return 选中;}

    public void 记录(T 对象,double 距离) {
        if(距离>=0 && 距离<最近) {
            最近=距离;
            选中=对象;
        }
    }

    public void 路径(List<Vec3> 点,double 径,Function<路径扫掠.命中,T> 解析) {
        路径扫掠.首次(从,到,径,点).ifPresent(碰->{
            if(碰.时刻()<最近) 记录(解析.apply(碰),碰.时刻());
        });
    }

    public void 体积(Vec3 心,球组 形,Function<Vec3,T> 解析) {
        var 碰=形.首碰(心,从,到,0);
        if(碰.相交() && 碰.参数t()<最近) 记录(解析.apply(碰.交点()),碰.参数t());
    }
}
