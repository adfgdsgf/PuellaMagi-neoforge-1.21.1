package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.弧长路径;
import com.v2t.puellamagi.foundation.rope.松弛线;
import com.v2t.puellamagi.foundation.rope.线体分割.原端;
import com.v2t.puellamagi.foundation.world.方块碰撞;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.EnumMap;
import java.util.List;

/** 每根线的残段由服务端逐刻求解。收掉一截不会重播另一截的落地过程。 */
final class 垂线跟踪 {
    private final EnumMap<原端,运动> 各段=new EnumMap<>(原端.class);

    void 更新(连线 line,List<Vec3> previous) {
        各段.keySet().removeIf(end -> line.垂线().stream().noneMatch(s -> s.原端()==end));
        var arc=previous.size()<2 ? null : new 弧长路径(previous);
        double total=line.垂线().stream().mapToDouble(悬丝::线长).sum();
        for(var tail:line.垂线()) {
            if(各段.containsKey(tail.原端())) continue;
            List<Vec3> before=List.of();
            if(arc!=null && total>0) {
                double amount=arc.长度()*tail.线长()/total;
                before=tail.原端()==原端.起点 ? arc.截取(0,amount) : arc.截取(arc.长度(),arc.长度()-amount);
            }
            各段.put(tail.原端(),new 运动(line,tail,before));
        }
    }

    java.util.Optional<连线> 检查支撑(ServerPlayer p,连线 line,线端支撑 supports) {
        var lost=supports.脱落(p,line);
        if(lost.isEmpty()) return java.util.Optional.of(line);
        for(var tail:line.垂线()) {
            if(!lost.contains(tail.原端())) continue;
            var state=各段.get(tail.原端());
            var path=state.帧==null ? tail.初形() : state.帧.形状().点();
            实线.下落(p,List.of(new 悬丝.落段(path,false)),tail.股数(),线端支撑.离体初速(line));
        }
        return line.保留(line.垂线().stream().filter(t -> !lost.contains(t.原端())).toList());
    }

    void 采样(ServerPlayer owner,连线 line,List<垂线快照.残段> output) {
        for(var tail:line.垂线()) {
            var at=line.解析(owner,tail.原端()).orElse(null);
            if(at==null) continue;
            var state=各段.get(tail.原端());
            long tick=owner.level().getGameTime();
            if(state.时刻!=tick) {
                var world=new 方块碰撞(owner).包含(owner.getBoundingBox());
                var e=at.实体().orElse(null);
                if(e!=null && e!=owner) world=world.包含(e.getBoundingBox());
                boolean first=state.帧==null;
                if(first) state.线.定位(at.位置(),world);
                var anchor=e==null || e==owner ? tail.固定() : 悬丝.挂点.实体(e.getId(),tail.固定().位置());
                if(first || state.线.推进(at.位置(),world) || !anchor.equals(state.帧.固定())) {
                    var points=state.线.插值(1,at.位置(),world);
                    state.帧=new 垂线快照.残段(state.来源,anchor,tail.股数(),line.材料().物性().半径(),材料帧.采样(points));
                }
                state.时刻=tick;
            }
            output.add(state.帧);
        }
    }

    private static final class 运动 {
        final 垂线快照.标识 来源;
        final 松弛线 线;
        long 时刻=Long.MIN_VALUE;
        垂线快照.残段 帧;
        运动(连线 line,悬丝 part,List<Vec3> before) {
            来源=new 垂线快照.标识(line.编号(),part.原端(),part.起始刻());
            线=new 松弛线(part.初形(),part.线长(),松弛线.首端.挂点,part.初速(),line.材料().物性().半径(),before);
        }
    }
}
