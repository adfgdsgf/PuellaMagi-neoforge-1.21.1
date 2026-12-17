package com.v2t.puellamagi.system.ability.slash;

import com.v2t.puellamagi.api.destruction.破坏意图;
import com.v2t.puellamagi.system.destruction.破坏服务;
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
        var center = blade.投影(box.getCenter());
        boolean touched = false;
        for (var segment : visible.有效段()) {
            var part = hit.get().交集(front.展开(segment));
            if (part.isEmpty()) continue;
            if (!touched && !target.hurt(斩击伤害类型.创建(target.level(), owner), damage)) return true;
            touched = true;
            破坏服务.提交(new 破坏意图(target, center, blade.法线(), blade.覆盖(box, part.get()), "slash"));
        }
        return touched;
    }
}
