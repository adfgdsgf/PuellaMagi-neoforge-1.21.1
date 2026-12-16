package com.v2t.puellamagi.system.replay.snapshot;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/**
 * 实体完整快照
 *
 * 使用NBT保存实体的完整状态，用于回滚恢复
 * 与实体帧数据的区别：帧数据只保存渲染/物理信息，快照保存一切
 *
 * 复用场景：世界回滚、时间倒流、存档点
 */
public class 实体快照 {

    private static final Logger LOGGER = LoggerFactory.getLogger("PuellaMagi/EntitySnapshot");

    private final UUID 实体UUID;
    private final CompoundTag 完整NBT;
    private final double x, y, z;
    private final float yRot, xRot;

    // ==================== 构造 ====================

    public 实体快照(UUID uuid, CompoundTag nbt, double x, double y, double z,float yRot, float xRot) {
        this.实体UUID = uuid;
        this.完整NBT = nbt;
        this.x = x;
        this.y = y;
        this.z = z;
        this.yRot = yRot;
        this.xRot = xRot;
    }

    // ==================== 从实体采集 ====================

    /**
     * 从实体创建完整快照
     *
     * 注意：saveWithoutId 不写入实体类型ID（"id"字段），
     * 而 EntityType.loadEntityRecursive 复活实体时必须读取 "id" 才能确定实体类型。
     * 因此这里手动补上 "id"，否则回滚/时删结算的"复活被杀实体"会因拿不到类型而失败。
     *
     * 玩家的 "id" = "minecraft:player"，loadEntityRecursive 对其返回 null，
     * 天然不会误复活玩家，符合预期。
     */
    public static 实体快照 从实体创建(Entity entity) {
        CompoundTag nbt = new CompoundTag();
        entity.saveWithoutId(nbt);

        // 补上实体类型ID（复活实体时 loadEntityRecursive 需要）
        net.minecraft.resources.ResourceLocation 类型键 =
                EntityType.getKey(entity.getType());
        nbt.putString("id", 类型键.toString());

        return new 实体快照(
                entity.getUUID(),
                nbt,
                entity.getX(), entity.getY(), entity.getZ(),
                entity.getYRot(), entity.getXRot()
        );
    }

    // ==================== 恢复 ====================

    /**
     * 将快照恢复到目标实体
     * 实体必须是同一个UUID
     */
    public boolean 恢复到(Entity entity) {
        if (!entity.getUUID().equals(实体UUID)) {LOGGER.warn("实体UUID不匹配：快照={}, 目标={}", 实体UUID, entity.getUUID());
            return false;
        }

        try {
            //玩家使用teleportTo（会同步给客户端，防止位置被C2S包覆盖）
            if (entity instanceof ServerPlayer player) {
                player.teleportTo(x, y, z);
                player.setYRot(yRot);
                player.setXRot(xRot);
                // 从NBT恢复血量
                if (完整NBT.contains("Health")) {
                    player.setHealth(完整NBT.getFloat("Health"));
                }
            } else {
                // 非玩家实体完整恢复
                entity.load(完整NBT);
                entity.setPos(x, y, z);
                entity.setYRot(yRot);
                entity.setXRot(xRot);
            }

            // ======== 旧值对齐（治"回放结束那一下抖一拍"）========
            // 恢复快照是<b>瞬移</b>语义：实体应当直接出现在快照位置，而不是"从原处滑过去"。
            //
            // 但渲染的位移是"从旧值插到当前值"算出来的。上面只改了当前值，旧值还留着
            // 恢复之前的位置——于是恢复后的第一帧被画成"从回放最后位置平滑滑向快照位置"，
            // 也就是看到的滑一拍 / 复位一下。骑乘时相机挂在载具上，载具滑一拍等于整个画面抖，
            // 所以同一个问题在骑乘时才明显、平时只是远处的怪物动一下、几乎注意不到。
            //
            // 把旧值刷成当前值即消除这段插值（起点=终点 → 位移为零 → 直接出现在新位置）。
            // 用原版这个方法而不是手动逐个赋值：位置与朝向各有两组旧值字段，
            // 手写容易漏（原先就漏了其中一组），且将来版本增删字段不必跟着改。
            entity.setOldPosAndRot();

            return true;
        } catch (Exception e) {
            LOGGER.error("恢复实体快照失败: UUID={}", 实体UUID, e);
            return false;
        }
    }

    // ==================== Getter ====================

    public UUID 获取UUID() { return 实体UUID; }
    public CompoundTag 获取NBT() { return 完整NBT.copy(); }
    public double 获取X() { return x; }
    public double 获取Y() { return y; }
    public double 获取Z() { return z; }
    public float 获取YRot() { return yRot; }
    public float 获取XRot() { return xRot; }
}
