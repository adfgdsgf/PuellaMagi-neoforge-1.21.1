package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.client.transformation.model.悬物渲染;
import com.v2t.puellamagi.core.registry.模组附件;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.Optional;

/** 拾取期间沿用丝线的持握状态，悬浮托物时才使用丝束出口。 */
public record 丝线挂点(Player player, int side, boolean floating) {
    public static Optional<丝线挂点> 接续(Player p, int targetId) {
        return p.getExistingData(模组附件.丝线显现)
                .flatMap(group -> group.各线().stream().map(entry -> entry.轨迹())
                        .filter(state -> state.目标实体() == targetId && state.手持()).findFirst())
                .map(state -> {
                    var pose = 丝线手位.读取(p);
                    return new 丝线挂点(p, pose.方向(), pose.悬浮());
                });
    }

    public Vec3 位置(Camera camera, float partial) {
        var frame = 手部挂点.取景(player, camera, partial);
        return floating ? 悬浮(frame).出口(side,丝线过渡.尾部(player)) : frame.手掌(side);
    }

    static 悬浮丝束 悬浮(手部挂点.视角 视) {
        return new 悬浮丝束(视.origin(),视.right(),视.up(),视.forward(),视.p().tickCount+视.partial(),
                视.local(),悬物渲染.托物点(视.p(),视.camera()));
    }
}
