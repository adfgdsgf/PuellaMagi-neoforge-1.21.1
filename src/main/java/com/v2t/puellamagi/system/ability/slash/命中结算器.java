package com.v2t.puellamagi.system.ability.slash;

import com.v2t.puellamagi.system.destruction.切割结算;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

final class 命中结算器 {
    private 命中结算器() {}

    static boolean 命中(ServerPlayer owner, LivingEntity target, float damage, 斩击体积.波前 front, 波有效区间 visible) {
        if (target instanceof Player p && (p.isCreative() || !owner.canHarmPlayer(p))) return false;
        var box = target.getBoundingBox();
        var blade = front.刀面();
        var hit = blade.扫过(box, front.跨度());
        if (hit.isEmpty()) return false;
        var cut = new 切割结算(target,blade,"slash",front.起点());
        boolean touched = false;
        for (var segment : visible.有效段()) {
            var part = hit.get().交集(front.展开(segment));
            if (part.isEmpty()) continue;
            if (!touched && !cut.受伤(owner,damage)) return true;
            touched = true;
            cut.提交(part.get());
        }
        return touched;
    }
}
