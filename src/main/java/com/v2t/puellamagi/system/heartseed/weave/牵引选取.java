package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.core.registry.模组附件;
import com.v2t.puellamagi.foundation.geometry.路径扫掠;
import com.v2t.puellamagi.foundation.rope.弧长路径;
import com.v2t.puellamagi.foundation.rope.绕线路径;
import com.v2t.puellamagi.foundation.world.交互工具;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import java.util.OptionalInt;
import java.util.function.Predicate;

/** 先拾取准星下的生物，再处理方块结与沿途线段。鼠标预览和服务端编辑共用同一套排序。 */
public final class 牵引选取 {
    public static final double 选线半径 = .15;

    private 牵引选取() {}

    public static double 距离(Player p) {
        return p.getExistingData(模组附件.丝线显现).filter(线组快照::操纵中).isPresent() ? 丝线.最长() : 0;
    }

    public static 命中 高亮(Player p, 线组快照 group, 交互工具.视线 ray) {
        if (!group.操纵中()) return 命中.无;
        var tails=p.getExistingData(模组附件.连线悬丝).orElse(垂线快照.空);
        return 选取(p,group,frame -> true,ray.限制(丝线.最长()),tails);
    }

    static 命中 解除目标(Player p) {
        var group=p.getExistingData(模组附件.丝线显现).orElse(线组快照.准备);
        return 高亮(p,group,交互工具.准星(p,丝线.最长(),e -> true));
    }

    static OptionalInt 瞄准(Player p, 线组快照 group) {
        var ray = 交互工具.准星(p,丝线.最长(),e -> true);
        // 手势抓的是准星下的物体。多个支点共同控制它时，新增的下游连接不能抢走这个操作。
        if (ray.生物() != 0 && 线端.可甩动(p.level().getEntity(ray.生物()))) {
            for (var entry : group.各线().reversed()) {
                if (entry.多支点() && entry.轨迹().目标实体() == ray.生物()) return OptionalInt.of(entry.编号());
            }
        }
        return 选择(p,group,frame -> {
            if (frame.目标实体() == 0) return frame.手持() && frame.固定点().isPresent();
            var e = p.level().getEntity(frame.目标实体());
            return 线端.可甩动(e) && e != p && e.isAlive() && !e.isSpectator();
        },ray).线号();
    }

    public record 命中(int 编号, boolean 靠根,垂线快照.标识 残段) {
        命中(int id,boolean root) { this(id,root,null); }
        public static final 命中 无 = new 命中(0,false);
        OptionalInt 线号() { return 编号 == 0 ? OptionalInt.empty() : OptionalInt.of(编号); }
    }

    static 命中 选择(Player p, 线组快照 group, Predicate<丝线快照> eligible) {
        return 选择(p,group,eligible,交互工具.准星(p,丝线.最长(),e -> true));
    }

    private static 命中 选择(Player p, 线组快照 group, Predicate<丝线快照> eligible, 交互工具.视线 ray) {
        var hit = 选取(p,group,eligible,ray);
        if (hit.编号() != 0 || ray.生物() != 0 || group.各线().size() != 1) return hit;
        var only = group.各线().getFirst();
        return eligible.test(only.轨迹()) ? new 命中(only.编号(),false) : 命中.无;
    }

    static 命中 选取(Player p, 线组快照 group, Predicate<丝线快照> eligible, 交互工具.视线 ray) {
        return 选取(p,group,eligible,ray,垂线快照.空);
    }

    static 命中 选取(Player p,线组快照 group,Predicate<丝线快照> eligible,交互工具.视线 ray,垂线快照 tails) {
        var eye = ray.起点();
        var stop = ray.终点();
        var anchor = new 最近();
        var body = new 最近();
        var block = ray.方块() == null ? null : new AABB(ray.方块()).inflate(选线半径);
        // 共用生物时优先手中的线，同类取最近接上的一根。准星挪到线段上可直接指定其他线。
        for (var entry : group.各线().reversed()) {
            var frame = entry.轨迹();
            int id = entry.编号();
            if (id == 0 || !eligible.test(frame)) continue;
            if (ray.生物() != 0) {
                if (frame.目标实体() == ray.生物() || frame.根实体() == ray.生物()) {
                    var hit = new 命中(id,frame.根实体() == ray.生物());
                    if (frame.手持()) return hit;
                    body.记录(hit,0);
                }
                continue;
            }
            if (frame.目标实体() != 0) {
                var e = p.level().getEntity(frame.目标实体());
                if (e != null && !(e instanceof LivingEntity))
                    e.getBoundingBox().inflate(e.getPickRadius()).clip(eye,stop)
                            .ifPresent(point -> body.记录(new 命中(id,false),eye.distanceToSqr(point)));
            }
            if (block != null) {
                frame.固定点().filter(block::contains).ifPresent(point -> anchor.记录(new 命中(id,false),point.distanceToSqr(stop)));
                frame.线根().filter(block::contains).ifPresent(point -> anchor.记录(new 命中(id,true),point.distanceToSqr(stop)));
            }
        }
        var wire = new 最近();
        for(var segment:tails.各段().reversed()) {
            var key=segment.来源();
            var pick=new 命中(key.编号(),false,key);
            var mount=segment.固定();
            if(ray.生物()!=0 && mount.类型值()==悬丝.类型.实体 && mount.实体号()==ray.生物()) body.记录(pick,0);
            if(block!=null && mount.类型值()==悬丝.类型.方块 && block.contains(mount.位置()))
                anchor.记录(pick,mount.位置().distanceToSqr(stop));
            路径扫掠.首次(eye,stop,Math.max(选线半径,segment.半径()),segment.形状().点())
                    .ifPresent(hit -> wire.记录(pick,hit.时刻()));
        }
        if (body.选中.编号() != 0) return body.选中;
        if (anchor.选中.编号() != 0) return anchor.选中;

        var terrain = new 方块碰撞(p);
        for (var entry : group.各线().reversed()) {
            var frame = entry.轨迹();
            if (entry.编号() == 0 || !eligible.test(frame)) continue;
            var a = frame.起点(p,1).orElse(null);
            var b = frame.终点(p,1).orElse(null);
            if (a == null || b == null) continue;
            var world = entry.场景(p,1).加入(terrain,a,b);
            var path = frame.重建(a,b,frame.接触(),id -> {
                var other = p.level().getEntity(id);
                return other == null ? null : other.getBoundingBox();
            },world);
            var pivots = 绕线路径.补齐(a,b,path.支点(),world,entry.半径()).orElse(null);
            if (pivots == null) continue;
            var inside = entry.展开(a,b,pivots,entry.松弛长度(p.level().getGameTime(),a,b),world,entry.下落());
            var points = path.点列(inside);
            路径扫掠.首次(eye,stop,Math.max(选线半径,entry.半径()),points).ifPresent(hit -> wire.记录(
                    new 命中(entry.编号(),hit.里程() <= new 弧长路径(points).长度()*.5),hit.时刻()));
        }
        return wire.选中;
    }

    private static final class 最近 {
        private double 距离 = Double.POSITIVE_INFINITY;
        private 命中 选中 = 命中.无;

        void 记录(命中 hit, double distance) {
            if (distance < 距离) {
                距离 = distance;
                选中 = hit;
            }
        }
    }
}
