package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.geometry.路径扫掠;
import com.v2t.puellamagi.foundation.physics.受拉材料;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/** 沿路径计算同一接触位置的独立过线次数。已有的张力占用同一份材料强度。 */
public final class 承力线 {
    private final List<Vec3> 路径;
    private final AABB 范围;
    private final double 半径, 张力, 线长;
    private final 受拉材料.截面 截面;

    public 承力线(List<Vec3> path, 受拉材料.截面 section, double radius, double tension) {
        路径 = List.copyOf(path);
        截面 = section;
        半径 = section.半径(radius);
        张力 = Math.max(0, tension);
        var bounds = new AABB(path.getFirst(), path.getLast());
        double length = 0;
        for (int i = 1; i < path.size(); i++) {
            var point = path.get(i);
            bounds = bounds.minmax(new AABB(point,point));
            length += path.get(i-1).distanceTo(point);
        }
        线长 = length;
        范围 = bounds.inflate(半径);
    }

    public boolean 可能接触(AABB bounds) { return 范围.intersects(bounds); }
    public double 拉力() { return 张力; }
    public List<Vec3> 路径() { return 路径; }
    public Optional<路径扫掠.命中> 相交(Vec3 from, Vec3 to, double radius) {
        if (!范围.intersects(new AABB(from,to).inflate(radius))) return Optional.empty();
        return 路径扫掠.首次(from,to,radius + 半径,路径);
    }

    /** 接触几何同时决定分担的截面和参与冲击的线长，和笔画编号无关。 */
    public record 承载(double 面积, double 余力, double 有效跨度) {
        double 临界压强() { return 余力 / 面积; }
    }

    public 承载 截取(Vec3 center, double radius) {
        var hit = 接触跨度.测量(路径,center,radius + 半径);
        return new 承载(截面.面积() * hit.股数(), Math.max(0,截面.极限拉力() - 张力) * hit.股数(),
                Math.min(线长,hit.合计()));
    }

    public List<线体分割.残段> 断开(路径扫掠.命中 hit,double radius) {
        var cuts = 接触跨度.测量(路径,hit.截面中心(),radius+半径).接触里程();
        if (cuts.isEmpty()) cuts=List.of(Math.clamp(hit.里程(),0,线长));
        return 线体分割.断开(路径,cuts);
    }

    public 断裂运动 断裂响应(路径扫掠.命中 hit,double radius,double modulus,double maxSpeed) {
        return 断裂运动.释放(截面,张力,modulus,maxSpeed,hit.压入方向(),2*(radius+半径));
    }

    public double 剩余功(承载 contact,double modulus) {
        double length = contact.有效跨度();
        return length > 0 ? 截面.剩余弹性功(modulus,length,张力) : 0;
    }
}
