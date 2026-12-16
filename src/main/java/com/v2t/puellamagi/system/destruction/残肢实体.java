// 文件路径: src/main/java/com/v2t/puellamagi/system/destruction/残肢实体.java

package com.v2t.puellamagi.system.destruction;

import com.v2t.puellamagi.core.registry.ModEntities;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 残肢实体——被切落的身体部件（通用肢体破坏系统，阶段3）
 *
 * 设计（见 plans/肢体布娃娃系统-设计.md §4）：
 * - 掉落件由客户端按"模型树连通 + 几何邻接"推导、经 C2S 请求在服务端【物化】成真实实体：
 *   服务端校验（目标存在、cutId 在案、该件未物化）后生成，此后它就是世界状态（可广播、可交互）。
 * - 身份数据（来源生物类型、来源实体ID、cutId、部件名单）由 Forge 出生数据一次性下发，
 *   实体字段即唯一真相——不再有"同步数据 vs 实体字段"两条路。
 *   客户端据 (来源实体ID, cutId, 部件名单) 反查 残肢碎块缓存 得到"刀真正切下来的那块"几何。
 * - 物理：完全复用原版 {@link Entity#move}（碰撞、落地、方块落地回调），不自造地面标准。
 * - 生命周期：限时消失；不随存档保存——它的视觉几何活在客户端碎块缓存里，
 *   重载后无法还原，保存下来只会得到"看不见的残肢"（历史上就出现过）。
 *   将来若要做可持久化的尸体，几何来源要另行设计，不是把这具碎片存盘。
 */
public class 残肢实体 extends Entity implements IEntityWithComplexSpawn {

    /** 残肢存活 tick 数。 */
    private static final int 残肢存活tick = 20 * 30;

    /** 重力加速度（每 tick²，与物品下落手感接近）。 */
    private static final double 重力 = 0.04;

    /** 落地弹跳保留率（垂直）。 */
    private static final double 弹跳保留 = 0.4;

    /** 落地水平摩擦（每 tick 乘数）。 */
    private static final double 地面摩擦 = 0.7;

    /** 低于此下落速度视为贴地，不再弹跳（否则会永远抖动）。 */
    private static final double 停止阈值 = 0.08;

    /** 自旋角速度（度/tick）。 */
    private static final double 自旋速度 = 6.0;

    private EntityType<?> 来源类型 = EntityType.PIG;
    private int 来源实体ID = -1;
    private int cutId = -1;
    private final List<String> 部件名s = new ArrayList<>();
    private int 已存活tick = 0;

    // ==================== 构造 ====================

    /** 注册用构造（EntityType.Builder 需要 (EntityType, Level)）。 */
    public 残肢实体(EntityType<? extends 残肢实体> type, Level level) {
        super(type, level);
    }

    /**
     * 业务构造：服务端物化掉落件时调用。
     *
     * @param level      世界
     * @param 来源类型   被切生物的类型（渲染取源模型与贴图）
     * @param 来源实体ID 被切生物的网络ID（客户端据此反查碎块几何）
     * @param cutId      这次破坏的标识（同上）
     * @param 部件名s    本掉落件的部件名单（组合映射中的唯一名）
     * @param 出生位置   掉落件出生位置（世界空间）
     * @param 初速度     沿刀面丢弃侧的初速（客户端推导）
     */
    public 残肢实体(Level level, EntityType<?> 来源类型, int 来源实体ID, int cutId,
                    List<String> 部件名s, Vec3 出生位置, Vec3 初速度) {
        this(ModEntities.残肢.get(), level);
        this.来源类型 = 来源类型;
        this.来源实体ID = 来源实体ID;
        this.cutId = cutId;
        this.部件名s.addAll(部件名s);
        this.setPos(出生位置.x, 出生位置.y, 出生位置.z);
        this.setDeltaMovement(初速度);
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        // 身份数据走出生数据（一次性、有序、无需逐字段同步器）。
    }

    // ==================== 每 tick ====================

    @Override
    public void tick() {
        super.tick();

        // 物理两端同跑（与原版掉落方块/掉落物同构）：
        // 客户端不跑物理的话，位置只能靠 20Hz 网络包跳变，而渲染插值依赖
        // xOld→getX 的逐 tick 连续位移——那正是"运动过程中像掉帧"的根因。
        Vec3 入射 = this.getDeltaMovement().add(0.0, -重力, 0.0);
        this.setDeltaMovement(入射);
        // 落地判定完全交给原版 move（碰撞盒推进 + onGround + 方块落地回调），不自造标准。
        this.move(MoverType.SELF, 入射);

        Vec3 出射 = this.getDeltaMovement();
        if (this.onGround()) {
            double 反弹 = 入射.y < -停止阈值 ? -入射.y * 弹跳保留 : 0.0;
            出射 = new Vec3(出射.x * 地面摩擦, 反弹, 出射.z * 地面摩擦);
        }
        this.setDeltaMovement(出射);

        // 刚体自旋。绝不手写 yRotO——它由 Level.tickNonPassenger 的 setOldPosAndRot
        // 在每 tick 开头统一记录，渲染据此插值；手写成"未来值"会让画面每 tick 倒转一次。
        this.setYRot(this.getYRot() + (float) 自旋速度);

        if (!this.level().isClientSide && ++已存活tick >= 残肢存活tick) {
            this.discard();
        }
    }

    // ==================== 数据访问 ====================

    /** 来源生物类型（渲染取模型与贴图）。 */
    public EntityType<?> 获取来源类型() {
        return 来源类型;
    }

    /** 被切生物的网络ID（客户端反查碎块几何的键之一）。 */
    public int 获取来源实体ID() {
        return 来源实体ID;
    }

    /** 这次破坏的标识（客户端反查碎块几何的键之一）。 */
    public int 获取cutId() {
        return cutId;
    }

    /** 本掉落件的部件名单（只读）。 */
    public List<String> 获取部件名s() {
        return Collections.unmodifiableList(部件名s);
    }

    // ==================== 持久化 ====================

    /**
     * 不入存档：残肢的视觉几何来自客户端碎块缓存（切割时产出），
     * 重载后无从还原，存盘只会留下看不见的空壳实体。
     */
    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        // 不入存档（见 shouldBeSaved）。
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        // 不入存档（见 shouldBeSaved）。
    }

    // ==================== 网络（出生数据 = 身份唯一真相） ====================


    @Override
    public void writeSpawnData(RegistryFriendlyByteBuf buf) {
        buf.writeUtf(BuiltInRegistries.ENTITY_TYPE.getKey(来源类型).toString());
        buf.writeVarInt(来源实体ID);
        buf.writeVarInt(cutId);
        buf.writeVarInt(部件名s.size());
        for (String 名 : 部件名s) {
            buf.writeUtf(名);
        }
    }

    @Override
    public void readSpawnData(RegistryFriendlyByteBuf buf) {
        EntityType<?> 类型 = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(buf.readUtf()));
        if (类型 != null) {
            来源类型 = 类型;
        }
        来源实体ID = buf.readVarInt();
        cutId = buf.readVarInt();
        部件名s.clear();
        int 数量 = buf.readVarInt();
        for (int i = 0; i < 数量; i++) {
            部件名s.add(buf.readUtf());
        }
    }
}
