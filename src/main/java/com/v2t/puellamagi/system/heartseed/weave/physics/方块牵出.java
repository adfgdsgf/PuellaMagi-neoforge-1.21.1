package com.v2t.puellamagi.system.heartseed.weave.physics;

import com.v2t.puellamagi.core.config.心之种配置;
import com.v2t.puellamagi.core.config.通用配置;
import com.v2t.puellamagi.foundation.rope.张力;
import com.v2t.puellamagi.foundation.world.实体动力;
import com.v2t.puellamagi.foundation.world.游离方块;
import com.v2t.puellamagi.system.heartseed.weave.anchor.方块锚点;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** 只在主动甩动时尝试脱离。以这次加载储存的弹性能支付脱离功，余能决定初速。 */
public final class 方块牵出 {
    private 方块牵出() {}

    public static Optional<游离方块> 尝试(ServerPlayer p, 方块锚点 anchor, Vec3 drive, 张力 spring, double rest) {
        var pos = anchor.方块();
        var level = p.serverLevel();
        var state = level.getBlockState(pos);
        if (!心之种配置.允许拔起.get() || !游离方块.可移动(level,pos,state)) return Optional.empty();
        var normal = anchor.法线();
        var outward = drive.subtract(normal.scale(Math.min(0,drive.dot(normal))));
        double energy = outward.lengthSqr() / (2 * spring.截面().刚度(spring.弹性模量(),rest));
        double remaining = energy - state.getDestroySpeed(level,pos) * 通用配置.单位硬度破坏功.get();
        if (remaining <= 0) return Optional.empty();
        var lifted = 游离方块.拔起(p,pos,state,心之种配置.允许拔起.get());
        lifted.ifPresent(e -> {
            double speed = Math.min(spring.限速(),Math.sqrt(2*remaining/实体动力.质量(e)));
            var direction = outward.normalize().add(normal).normalize();
            实体动力.施加增速(p,e,direction.scale(speed),心之种配置.牵引破坏方块);
        });
        return lifted;
    }
}
