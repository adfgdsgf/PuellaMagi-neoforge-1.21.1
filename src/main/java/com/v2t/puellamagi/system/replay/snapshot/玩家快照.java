package com.v2t.puellamagi.system.replay.snapshot;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.network.protocol.game.ClientboundSetHealthPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 玩家快照（全量 NBT 模式）
 *
 * <h2>职责</h2>
 * 录制开始/结束时给玩家拍一张<b>完整</b>的状态照片，回滚/结果还原时按照片恢复。
 *
 * <h2>为什么用"全量 NBT + 黑名单排除"而非"逐字段白名单"</h2>
 * 旧实现是白名单——手动列举要存的字段（血量/背包/经验/着火/空气/药水…）。它的硬伤是
 * <b>漏一个字段 = 一个"凭空结算"bug</b>（典型：曾漏存 {@code fallDistance}，导致下落途中结束回放、
 * 落地误结算摔伤）。玩家身上"真实世界累积、结束时被读来结算后果"的状态是无穷的（坐骑/记分板/
 * 各种计时器/其他 mod 注入的字段），白名单永远追不全。
 *
 * <p>本实现改用 MC 自带的完整存档机制 {@link ServerPlayer#saveWithoutId}/{@link ServerPlayer#load}：
 * 默认<b>全量</b>序列化玩家所有持久状态，只对少数"不归快照管"的 tag 做<b>黑名单</b>处理。
 * 这样 fallDistance、飞行能力、属性、任何新增/第三方字段都自动涵盖，无需再逐个补。</p>
 *
 * <h2>黑名单（不让快照覆盖，由其它层负责）</h2>
 * <ul>
 *   <li><b>Pos / Rotation / Motion</b>：位置/朝向/速度由<b>位置层</b>（回放结束的 teleport）负责。
 *       恢复时用玩家<b>当前值</b>原样写回这三个 tag，使 {@code load} 不改变位置——
 *       位置归位置层、其余状态归快照，职责分离不打架。</li>
 * </ul>
 * <p>注：{@code FallDistance} <b>保留</b>用快照值（起点采集为 0）→ load 自动设回 → 落地不误伤，
 * 全量方案天然解决了旧白名单漏 fallDistance 的问题。坐骑（Passengers/RootVehicle）属独立实体的
 * 存在性，由世界快照层管，{@code load} 不重建它，天然不冲突。</p>
 *
 * <h2>客户端同步</h2>
 * {@code load} 只写服务端字段、<b>不自动发包</b>，故恢复后必须手动把可见状态刷给客户端
 * （背包/经验/血量/药水/属性）。见 {@link #同步到客户端}。
 *
 * <p>复用场景：预知回滚、时间倒流、存档点技能。</p>
 */
public class 玩家快照 {

    private static final Logger LOGGER = LoggerFactory.getLogger("PuellaMagi/PlayerSnapshot");

    /**
     * 玩家完整状态 NBT（{@code saveWithoutId} 全量结果）。
     * 含背包/血量/饥饿/经验/药水/着火/空气/fallDistance/飞行能力/属性等一切持久状态。
     */
    private final CompoundTag 全量NBT;

    // ==================== 构造 ====================

    private 玩家快照(CompoundTag 全量NBT) {
        this.全量NBT = 全量NBT;
    }

    // ==================== 从玩家采集 ====================

    /**
     * 给玩家当前状态拍一张全量快照。
     *
     * <p>用 {@code saveWithoutId} 一次性序列化玩家所有持久状态，无需逐字段列举。</p>
     */
    public static 玩家快照 从玩家采集(ServerPlayer player) {
        CompoundTag full = new CompoundTag();
        player.saveWithoutId(full);
        return new 玩家快照(full);
    }

    // ==================== 恢复到玩家 ====================

    /**
     * 把快照全量恢复到玩家。
     *
     * <p>流程：①拷贝快照 NBT（不污染原件）②把 Pos/Rotation/Motion 改成玩家当前值
     * （位置归位置层、快照不动位置）③{@code load} 全量恢复 ④手动同步可见状态到客户端。</p>
     *
     * <p>调用约定：若需要先把玩家传送到目标位置（如回放结束传送到结束帧位置），
     * <b>应在调用本方法之前</b>传送；本方法用"当前位置"写回 Pos，故不会覆盖那次传送。</p>
     */
    public void 恢复到(ServerPlayer player) {
        try {
            // ① 拷贝，避免 load 的读取/后续修改污染快照原件（快照可能被多次恢复）
            CompoundTag nbt = 全量NBT.copy();

            // ② 位置/朝向/速度：用玩家当前值原样写回，使 load 不改变位置（位置由位置层 teleport 管）
            覆盖位置朝向速度为当前值(nbt, player);

            // ③ 全量恢复：背包/血量/饥饿/经验/药水/着火/空气/fallDistance/属性… 一次到位
            player.load(nbt);

            // ④ 客户端同步：load 不自动发包，手动刷可见状态
            同步到客户端(player);

            LOGGER.debug("玩家快照恢复成功: {}", player.getName().getString());
        } catch (Exception e) {
            LOGGER.error("玩家快照恢复失败: {}", player.getName().getString(), e);
        }
    }

    // ==================== 内部：位置黑名单 ====================

    /**
     * 把 nbt 里的 Pos/Rotation/Motion 改写成玩家"当前"值。
     *
     * <p>使 {@code load} 读这三个 tag 时拿到的就是玩家此刻位置 → 设回去等于没变 →
     * 位置层（先于本方法执行的 teleport）的结果不被覆盖。</p>
     */
    private static void 覆盖位置朝向速度为当前值(CompoundTag nbt, ServerPlayer player) {
        ListTag pos = new ListTag();
        pos.add(DoubleTag.valueOf(player.getX()));
        pos.add(DoubleTag.valueOf(player.getY()));
        pos.add(DoubleTag.valueOf(player.getZ()));
        nbt.put("Pos", pos);

        Vec3 v = player.getDeltaMovement();
        ListTag motion = new ListTag();
        motion.add(DoubleTag.valueOf(v.x));
        motion.add(DoubleTag.valueOf(v.y));
        motion.add(DoubleTag.valueOf(v.z));
        nbt.put("Motion", motion);

        ListTag rot = new ListTag();
        rot.add(FloatTag.valueOf(player.getYRot()));
        rot.add(FloatTag.valueOf(player.getXRot()));
        nbt.put("Rotation", rot);
    }

    // ==================== 内部：客户端同步 ====================

    /**
     * 把恢复后的可见状态强制刷给客户端。
     *
     * <p>{@code load} 直接写服务端字段、不发任何包，客户端会停在旧显示，故逐项重发：
     * 背包（全量容器包）/经验/血量饥饿/药水效果（逐个）/属性（移动速度等）。</p>
     */
    private static void 同步到客户端(ServerPlayer player) {
        // 背包：强制发全量容器内容（broadcastChanges 可能只发差异）
        player.inventoryMenu.broadcastChanges();
        player.connection.send(new ClientboundContainerSetContentPacket(
                player.inventoryMenu.containerId,
                player.inventoryMenu.incrementStateId(),
                player.inventoryMenu.getItems(),
                player.inventoryMenu.getCarried()
        ));

        // 经验：全量已恢复精确 totalExperience，直接用（不再需要近似反推）
        player.connection.send(new ClientboundSetExperiencePacket(
                player.experienceProgress,
                player.totalExperience,
                player.experienceLevel
        ));

        // 血量 + 饥饿 + 饱食度
        player.connection.send(new ClientboundSetHealthPacket(
                player.getHealth(),
                player.getFoodData().getFoodLevel(),
                player.getFoodData().getSaturationLevel()
        ));

        // 药水效果：load 把效果直接填进 activeEffects、不发包，逐个补发
        for (MobEffectInstance effect : player.getActiveEffects()) {
            player.connection.send(new ClientboundUpdateMobEffectPacket(player.getId(), effect, false));
        }

        // 属性（移动速度/攻击力等）：全量 load 后可能变化，重发可同步属性保险
        player.connection.send(new ClientboundUpdateAttributesPacket(
                player.getId(),
                player.getAttributes().getSyncableAttributes()
        ));
    }
}
