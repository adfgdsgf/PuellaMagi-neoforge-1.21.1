package com.v2t.puellamagi.system.heartseed.weave.anchor;

import com.v2t.puellamagi.foundation.animation.操作手位;
import com.v2t.puellamagi.system.interaction.牵动规则;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/** 身份只在服务端解析。静态支点不接受冲量，实体锚点随目标移动。 */
public sealed interface 线端 permits 方块锚点, 实体锚点 {
    record 落点(Vec3 位置, Optional<Entity> 实体) {
        public static 落点 固定(Vec3 pos) { return new 落点(pos, Optional.empty()); }
        public static 落点 手持(ServerPlayer p) { return new 落点(操作手位.出线(p,1), Optional.of(p)); }
    }

    static void 写入(net.minecraft.network.FriendlyByteBuf b, 线端 端) {
        b.writeBoolean(端 instanceof 方块锚点);
        if (端 instanceof 方块锚点 块) {
            b.writeBlockPos(块.方块());
            b.writeVec3(块.位置());
            b.writeVec3(块.法线());
        } else {
            b.writeUUID(((实体锚点)端).目标());
            b.writeVec3(端.局部());
        }
    }

    static 线端 读取(net.minecraft.network.FriendlyByteBuf b,boolean 带挂点) {
        return b.readBoolean() ? new 方块锚点(b.readBlockPos(),b.readVec3(),b.readVec3()) : new 实体锚点(b.readUUID(),带挂点 ? b.readVec3() : Vec3.ZERO);
    }

    static boolean 可连接(ServerPlayer p, Entity entity) { return 牵动规则.可牵动(p,entity); }

    static 线端 附着(Entity entity,Vec3 局部) { return new 实体锚点(entity.getUUID(),局部); }

    default Vec3 局部() { return Vec3.ZERO; }
    /** 连接的身份含落点，汇总同一受力物体时只看主体。 */
    default 线端 主体() { return this; }
    default boolean 同体(线端 other) { return 主体().equals(other.主体()); }

    static boolean 可甩动(Entity e) {
        return e instanceof net.minecraft.world.entity.LivingEntity
                || e instanceof net.minecraft.world.entity.item.FallingBlockEntity;
    }

    /** 未加载或临时不可牵引只能暂停。只有确认挂点消失才能解开材料约束。 */
    boolean 已消失(ServerPlayer owner,Entity previous);
    Optional<落点> 解析(ServerPlayer owner);
}
