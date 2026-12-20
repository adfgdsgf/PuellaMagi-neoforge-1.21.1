package com.v2t.puellamagi.system.heartseed.weave;

import com.v2t.puellamagi.foundation.rope.断裂运动;
import com.v2t.puellamagi.foundation.rope.线体分割;
import com.v2t.puellamagi.foundation.rope.线体分割.原端;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import java.lang.ref.WeakReference;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

/** 弱引用只用于读取上次实体的移除原因，不能让已卸载实体常驻。 */
final class 线端支撑 {
    private WeakReference<Entity> 起,止;

    void 清空() { 起=止=null; }

    void 跟踪(连线.两端 ends) {
        起=跟踪(起,ends.起().实体().orElse(null));
        止=跟踪(止,ends.止().实体().orElse(null));
    }

    private static WeakReference<Entity> 跟踪(WeakReference<Entity> old,Entity current) {
        if(current==null) return null;
        return old!=null && old.get()==current ? old : new WeakReference<>(current);
    }

    EnumSet<原端> 脱落(ServerPlayer p,连线 line) {
        var lost=EnumSet.noneOf(原端.class);
        if(line.线根().isPresent() && line.线根().get().已消失(p,起==null ? null : 起.get())) lost.add(原端.起点);
        if(line.线头().已消失(p,止==null ? null : 止.get())) lost.add(原端.终点);
        if(line.已断()) lost.removeIf(end -> line.垂线().stream().noneMatch(t -> t.原端()==end));
        return lost;
    }

    static 断裂运动 离体初速(连线 line) {
        return new 断裂运动(0,Vec3.ZERO,0,Optional.of(line.材料().物性()));
    }

    Optional<连线> 解开(ServerPlayer owner,连线 line,EnumSet<原端> lost,丝线快照 frame,double length,List<Vec3> points) {
        if(points.size()<2) return Optional.empty();
        var material=线体分割.解除约束(points,!lost.contains(原端.起点),!lost.contains(原端.终点));
        var release=离体初速(line);
        var parts=悬丝.约束.连线(frame,length).分配(List.of(material),line.材料().股数(),owner.level().getGameTime(),release);
        实线.下落(owner,parts.脱落(),line.材料().股数(),release);
        return line.保留(parts.挂住());
    }
}
