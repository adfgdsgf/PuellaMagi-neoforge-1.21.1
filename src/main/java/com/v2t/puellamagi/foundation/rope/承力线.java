package com.v2t.puellamagi.foundation.rope;

import com.v2t.puellamagi.foundation.physics.拉伸曲线;
import com.v2t.puellamagi.foundation.geometry.路径扫掠;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;

/** 沿路径计算同一接触位置的独立过线次数。已有的张力占用同一份材料强度。 */
public final class 承力线 {
    private final List<Vec3> 路径;
    private final AABB 范围;
    private final double 半径, 张力, 线长;
    private final 绳材 材料;

    private final 拉伸曲线.历史 历史;
    public 承力线(List<Vec3> path, 绳材 material, double tension) {
        this(path,material,tension,new 拉伸曲线.历史());
    }
    public 承力线(List<Vec3> path, 绳材 material, double tension, 拉伸曲线.历史 history) {
        历史 = history;
        路径 = List.copyOf(path);
        材料 = material;
        半径 = material.半径();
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
    public AABB 范围() { return 范围; }
    public 绳材 材料() { return 材料; }
    public double 拉力() { return 张力; }
    public List<Vec3> 路径() { return 路径; }
    public Optional<路径扫掠.命中> 相交(Vec3 from, Vec3 to, double radius) {
        if (!范围.intersects(new AABB(from,to).inflate(radius))) return Optional.empty();
        return 路径扫掠.首次(from,to,radius + 半径,路径);
    }

    /** 接触几何同时决定分担的截面和参与冲击的线长，和笔画编号无关。 */
    public record 承载(double 面积, double 余力, double 有效跨度) {}

    public 承载 截取(Vec3 center, double radius) {
        var hit = 接触跨度.测量(路径,center,radius + 半径);
        var 截面 = 材料.截面();
        return new 承载(截面.面积() * hit.股数(), Math.max(0,截面.极限拉力() - 张力) * hit.股数(),
                Math.min(线长,hit.合计()));
    }

    public List<线体分割.残段> 断开(路径扫掠.命中 hit,double radius) {
        var cuts = 接触跨度.测量(路径,hit.截面中心(),radius+半径).接触里程();
        if (cuts.isEmpty()) cuts=List.of(Math.clamp(hit.里程(),0,线长));
        return 线体分割.断开(路径,cuts);
    }

    public 断裂运动 断裂响应(路径扫掠.命中 hit,double radius,double maxSpeed) {
        return 断裂运动.释放(材料.截面(),张力,材料.弹性模量(),maxSpeed,hit.压入方向(),2*(radius+半径));
    }

    public double 剩余功(承载 contact) {
        double length = contact.有效跨度();
        return length > 0 ? 材料.曲线().剩余功(length,张力,历史.永久应变()) : 0;
    }

    void 承力(承载 contact,double force) {
        double count = contact.面积()/材料.截面().面积();
        历史.提交(材料.曲线().受力(张力 + force/count,历史.永久应变()));
    }

    /** 返回法向能量中可参与反弹的比例。 */
    double 受冲(承载 contact,double energy) {
        if (energy <= 0) return 1;
        var hit = 材料.曲线().吸收(contact.有效跨度(),张力,历史.永久应变(),energy);
        历史.提交(hit.永久应变());
        return Math.clamp(1-hit.塑性功()/energy,0,1);
    }
}
