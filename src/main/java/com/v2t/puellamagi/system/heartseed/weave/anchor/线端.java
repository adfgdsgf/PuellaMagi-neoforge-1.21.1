package com.v2t.puellamagi.system.heartseed.weave.anchor;

import com.v2t.puellamagi.system.interaction.牵动规则;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** 身份只在服务端解析。静态支点不接受冲量，实体锚点随目标移动。 */
public sealed interface 线端 permits 方块锚点, 实体锚点 {
    record 落点(Vec3 位置, Optional<Entity> 实体) {
        public static 落点 固定(Vec3 pos) { return new 落点(pos, Optional.empty()); }
        public static 落点 手持(ServerPlayer p) { return new 落点(p.getEyePosition(), Optional.of(p)); }
    }

    static boolean 可连接(ServerPlayer p, Entity entity) { return 牵动规则.可牵动(p,entity); }

    static 线端 附着(Entity entity) { return new 实体锚点(entity.getUUID()); }

    static boolean 可甩动(Entity e) {
        return e instanceof net.minecraft.world.entity.LivingEntity
                || e instanceof net.minecraft.world.entity.item.FallingBlockEntity;
    }

    Optional<落点> 解析(ServerPlayer owner);
}
