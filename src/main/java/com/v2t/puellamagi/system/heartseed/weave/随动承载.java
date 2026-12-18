package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.system.heartseed.cost.魔力观测;
import com.v2t.puellamagi.system.heartseed.cost.魔力观测.指标;
import com.v2t.puellamagi.system.heartseed.weave.anchor.线端;
import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.foundation.rope.承力线;
import com.v2t.puellamagi.foundation.rope.随动接触;
import com.v2t.puellamagi.foundation.rope.联合张力;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.system.heartseed.weave.physics.丝线切入;
import com.v2t.puellamagi.system.heartseed.weave.physics.丝线承载;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import java.util.List;

final class 随动承载 {
    private 随动承载() {}

    /** 随动路径没有固定锚点求解器。只在实际展开的范围内收集目标，所有笔画一起求解。 */
    static void 求解(ServerPlayer owner,List<实线> lines,List<承力线> previous) {
        if (lines.isEmpty()) return;
        var bounds=lines.getFirst().线体().范围();
        for (int i=0;i<lines.size();i++)
            bounds=bounds.minmax(lines.get(i).线体().范围()).minmax(previous.get(i).范围());
        double reach=心之种配置.接触扫掠距离.get();
        var world = owner.serverLevel();
        var targets = new java.util.LinkedHashMap<Mob,net.minecraft.world.phys.Vec3>();
        丝线承载.快速经过(world,bounds,(e,motion) -> {
            if (e instanceof Mob mob) targets.put(mob,motion);
        });
        for (var body : world.getEntitiesOfClass(Mob.class,bounds.inflate(reach),丝线承载::可承载)) {
            var motion=body.position().subtract(body.xo,body.yo,body.zo);
            if (motion.lengthSqr()<=reach*reach) targets.putIfAbsent(body,motion);
        }
        if (targets.isEmpty()) return;
        var batch=new 联合张力();
        var done=new java.util.ArrayList<Runnable>();
        var forces = new 实体动力.合力();
        for (var entry : targets.entrySet()) {
            var body=entry.getKey();
            var motion=entry.getValue();
            double inv=实体动力.逆质量(body);
            if (inv<=0) continue;
            var swept=body.getBoundingBox().expandTowards(motion.reverse());
            for (int i=0;i<lines.size();i++) {
                var live=lines.get(i);
                var old=previous.get(i);
                var current=live.线体();
                var rope=current.材料();
                if (!old.范围().minmax(current.范围()).intersects(swept)) continue;
                var hit=随动接触.首次(old.路径(),current.路径(),body.getBoundingBox(),motion,rope.半径()).orElse(null);
                if (hit==null) continue;
                var point=hit.表面().subtract(hit.法向().scale(hit.压入()));
                var support=current.截取(point,body.getBbWidth()*.5);
                if (support.有效跨度()<=0) continue;
                var spring=rope.约束(心之种配置.牵引限速.get()).已延展(live.永久应变());
                var sample=hit.采样(spring,support.有效跨度(),body.getId(),inv);
                var ticket=batch.登记(sample,current.拉力(),hit.时刻());
                done.add(() -> {
                    if (live.已断()) return;
                    var result=ticket.结果();
                    魔力观测.记录(owner, 指标.张力, result.拉力());
                    丝线掌控.反馈(owner,rope,sample,result.拉力(),null);
                    for (var c : result.接触()) {
                        forces.加入(body,c.增速());
                        丝线切入.结算(owner,body,c,rope);
                    }
                    if (result.断裂()) live.击断(hit,point,body.getBbWidth()*.5);
                    else live.延展(sample.永久应变());
                });
            }
        }
        if (!done.isEmpty()) {
            batch.求解();
            done.forEach(Runnable::run);
            forces.施加(owner,心之种配置.牵引破坏方块,线端::可连接);
        }
    }
}
