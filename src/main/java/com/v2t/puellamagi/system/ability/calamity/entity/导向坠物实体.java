// 文件路径: src/main/java/com/v2t/puellamagi/system/ability/calamity/entity/导向坠物实体.java

package com.v2t.puellamagi.system.ability.calamity.entity;

import com.v2t.puellamagi.core.registry.ModEntities;
import com.v2t.puellamagi.system.ability.calamity.灾厄伤害归属;
import com.v2t.puellamagi.foundation.world.原版坠落伤害工具;
import com.v2t.puellamagi.foundation.world.方块破坏工具;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * 导向坠物实体（自定义下落方块）
 *
 * <h2>纯因果生命周期（无特判分支）</h2>
 * 实体只有一个核心状态 {@code 穿墙中}，其余行为全部由因果自然推导：
 * <pre>
 * 出生 → 穿墙中=true（noPhysics，无视方块、追着目标飞）
 *   │
 *   ├─ 飞行中撞到目标   ─┐
 *   ├─ 穿到目标高度未撞  ─┼─→ 失去穿墙（穿墙中=false）   ← 命中与落空是"同一个果"的两个因
 *   │                     │
 *   │                （交还原版重力，自然继续下落）
 *   │                     │
 *   │                 撞到方块→落地→炸碗坑→消失
 *   │
 *   └─ 累计下落超过绝对上限 → 强制消失（物理兜底，防虚空无限穿）
 * </pre>
 * "命中即停"曾需要"容差"补丁让坑不悬空；改为"命中→失去穿墙→自然落地"后，坑天然落在地面，
 * 容差概念被自然消解，少一个硬编码。
 *
 * <h2>不耦合</h2>
 * 实体只管"穿墙/撞到/落地/炸坑"，不知道自己是灾厄、不知道目标是谁（仅 UUID）、
 * 不直接读任何能力配置——破坏开关、绝对下落上限、伤害值等都由生成方作为参数塞入。
 * 破坏方块的执行委托给通用的 {@link 方块破坏工具}，闸门判定也在那里完成。
 */
public class 导向坠物实体 extends FallingBlockEntity {

    /** 导向强度（0~1），通过 EntityData 同步，便于客户端如需也能读取 */
    private static final EntityDataAccessor<Float> 数据_导向强度 =
            SynchedEntityData.defineId(导向坠物实体.class, EntityDataSerializers.FLOAT);

    // ==================== 调参常量（纯手感，写死） ====================

    /** 基础导向力（方块/tick²）。实际每 tick 修正量 = 基础导向力 × 导向强度 */
    private static final double 基础导向力 = 0.18;

    /** 水平速度上限（方块/tick），避免追得过猛绕飞 */
    private static final double 水平速度上限 = 0.6;

    /**
     * 落点碗坑各层水平半径（从碗口/落点向下）。{2,1,0} = 碗口5×5（与落点齐平）/ 下层3×3 / 最底1×1。
     * 碗口在地表、向下收窄，符合"铁砧砸地接触面最大、越往下越尖"的弹坑直觉。
     * 这是固定的"砸击弹坑"形状，属本灾厄美术意图，写死在此。
     */
    private static final int[] 碗坑各层半径 = {2, 1, 0};

    // ==================== 服务端状态 ====================

    /** 追踪的目标 UUID（仅服务端使用，不参与同步） */
    @Nullable
    private UUID 目标UUID;

    /** 是否处于穿墙状态。出生即 true；命中或穿到目标高度后置 false，交还原版物理 */
    private boolean 穿墙中 = true;

    /** 是否破坏沿途/落点方块（由生成方传入，已是"全局总闸 AND 能力开关"的最终结果） */
    private boolean 破坏方块 = false;

    /** 目标所在高度（Y）。穿到此高度仍未命中 → 判定为落空，失去穿墙。生成方设置 */
    private double 目标高度Y = Double.NEGATIVE_INFINITY;

    /** 生成时的 Y，用于计算累计下落距离 */
    private double 生成Y;

    /** 绝对下落距离上限（方块）。累计下落超过则强制消失（物理兜底）。生成方传入 */
    private double 绝对下落上限 = Double.MAX_VALUE;

    /**
     * 命中附加伤害（魔法部分：动态倍率×技能倍率×攻击力×易损）。
     * 由生成方（灾厄）在发作瞬间经 {@code 灾厄伤害计算.计算附加伤害} 算好塞入，实体不参与该公式。
     * 命中时的"基础坠落伤害"由实体自己按真实飞行距离动态算（见 {@link #造成砸击伤害}），二者相加。
     */
    private float 附加伤害 = 0f;

    /** 每有效下落格的基础伤害（原版铁砧 2.0），生成方从配置传入。用于命中时按真实飞行距离算基础伤害 */
    private double 每格伤害 = 0.0;

    /** 坠落基础伤害上限（原版铁砧 40），生成方从配置传入 */
    private double 坠落伤害上限 = 0.0;

    /** 来源使用者（元灾厄能力者）UUID。命中施加伤害时用它盖章，供易损放大在"仅使用者来源"档识别归属 */
    @Nullable
    private UUID 来源使用者UUID;

    // ==================== 构造 ====================

    /** 引擎反序列化/客户端生成用的标准构造器 */
    public 导向坠物实体(EntityType<? extends FallingBlockEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(数据_导向强度, 0.0f);
    }

    // ==================== 配置（服务端生成后调用） ====================

    public void 设置目标(@Nullable UUID 目标UUID) {
        this.目标UUID = 目标UUID;
    }

    public void 设置导向强度(float 强度) {
        this.entityData.set(数据_导向强度, Math.max(0f, Math.min(1f, 强度)));
    }

    public float 获取导向强度() {
        return this.entityData.get(数据_导向强度);
    }

    public void 设置破坏方块(boolean 破坏) {
        this.破坏方块 = 破坏;
    }

    public void 设置目标高度(double y) {
        this.目标高度Y = y;
    }

    public void 设置绝对下落上限(double 上限) {
        this.绝对下落上限 = 上限;
    }

    /** 设置命中附加伤害（魔法部分，由灾厄经 计算附加伤害 算好后传入；基础坠落伤害由实体按飞行距离自算） */
    public void 设置附加伤害(float 伤害) {
        this.附加伤害 = Math.max(0f, 伤害);
    }

    /** 设置坠落伤害参数（每格伤害 / 上限，来自配置），用于命中时按真实飞行距离算基础伤害 */
    public void 设置坠落伤害参数(double 每格伤害, double 上限) {
        this.每格伤害 = Math.max(0.0, 每格伤害);
        this.坠落伤害上限 = Math.max(0.0, 上限);
    }

    /** 设置来源使用者UUID（元灾厄能力者），命中施加伤害时盖章用 */
    public void 设置来源使用者(@Nullable UUID 使用者UUID) {
        this.来源使用者UUID = 使用者UUID;
    }

    // ==================== 核心：穿墙物理切换 ====================

    /**
     * 进入穿墙态：无视方块碰撞，可自由穿过墙体追向目标
     */
    private void 进入穿墙() {
        穿墙中 = true;
        this.noPhysics = true;
    }

    /**
     * 失去穿墙 = 立即结算落点
     *
     * <p>命中目标 或 穿到目标高度，都触发本方法。不再交还原版物理等待"某帧 onGround"——
     * 因为铁砧速度极快，下一帧会一次性跨过脚下地面、嵌进方块导致触地漏判（坑炸不出来）。
     * 改为：从当前位置向下射线找到第一个固体方块顶面作为落点，把铁砧定位到落点并<b>立即</b>
     * 落地结算（炸坑+消失）。无论速度多快都不漏判，命中必炸坑，因果干净。</p>
     */
    private void 失去穿墙() {
        if (!穿墙中) return;
        穿墙中 = false;
        this.noPhysics = false;

        BlockPos 落点 = 向下寻找落点();
        落地处理(落点);
    }

    /**
     * 从当前水平位置、当前 Y 开始向下逐格寻找第一个"上表面可作落点"的固体方块。
     *
     * <p>返回的 BlockPos 是"碗坑底部中心"应所在的方块位置（即第一个固体方块的位置）。
     * 找不到（一路到世界底）则返回世界最低处，交由绝对兜底处理。</p>
     */
    private BlockPos 向下寻找落点() {
        int x = Mth_floor(this.getX());
        int z = Mth_floor(this.getZ());
        int 起始Y = Mth_floor(this.getY());
        int 最低Y = this.level().getMinBuildHeight();

        for (int y = 起始Y; y >= 最低Y; y--) {
            BlockPos pos = new BlockPos(x, y, z);
            if (!this.level().getBlockState(pos).isAir()) {
                return pos; // 第一个非空气方块 = 落点（碗坑底部中心）
            }
        }
        return new BlockPos(x, 最低Y, z);
    }

    // ==================== tick 主逻辑 ====================

    @Override
    public void tick() {
        if (this.level().isClientSide) {
            super.tick();
            return;
        }

        if (生成Y == 0 && this.tickCount == 0) {
            生成Y = this.getY(); // 记录出生高度（首 tick）
        }

        // 穿墙态：先施加导向（改速度），再交给原版物理实际移动，最后用"移动前后"做破坏与检测。
        // 关键顺序——破坏/命中必须在 super.tick() 移动之后做，用 移动前Y → 移动后Y 破坏整段穿过的方块，
        // 否则会出现"每帧只破坏脚下一格、中间跨过的格子漏掉"的断续/随机破坏。
        if (穿墙中) {
            施加导向();
            double 移动前Y = this.getY();
            int 列X = Mth_floor(this.getX());
            int 列Z = Mth_floor(this.getZ());

            super.tick();
            if (this.isRemoved()) return;

            穿墙移动后处理(移动前Y, 列X, 列Z);
            return;
        }

        // 非穿墙态（理论上不会进入：失去穿墙即同帧立即结算落点）。保底走原版物理。
        super.tick();
        if (this.isRemoved()) return;

        if (超过落空兜底()) {
            this.discard();
        }
    }

    /**
     * 穿墙移动之后处理：沿途破坏（整段）+ 命中检测 + 到顶检测 + 兜底
     *
     * @param 移动前Y 本帧移动前的 Y（用于和移动后 Y 组成破坏区间）
     * @param 列X     移动前所在列的 X（穿墙基本竖直，水平位移很小，用单列破坏足够）
     * @param 列Z     移动前所在列的 Z
     */
    private void 穿墙移动后处理(double 移动前Y, int 列X, int 列Z) {
        // 沿途破坏：破坏本帧"移动前Y → 移动后Y"整段经过的方块列（高速也不漏）
        if (破坏方块) {
            ServerLevel level = (ServerLevel) this.level();
            int y1 = Mth_floor(移动前Y);
            int y2 = Mth_floor(this.getY());
            方块破坏工具.破坏竖直路径(level, 列X, 列Z, y1, y2);
        }

        // 命中检测：撞到目标 → 立即结算落点（炸坑+消失）
        LivingEntity 命中目标 = 检测命中();
        if (命中目标 != null) {
            造成砸击伤害(命中目标);
            失去穿墙();
            return;
        }

        // 到顶检测：已穿到目标高度仍未命中 → 落空，同样立即结算落点
        if (this.getY() <= 目标高度Y) {
            失去穿墙();
            return;
        }

        // 绝对兜底：穿过目标高度后又多掉了超过上限（真·落空、目标也丢了）→ 防虚空无限穿
        if (超过落空兜底()) {
            this.discard();
        }
    }

    /**
     * 是否已"落空"且多掉超过绝对上限 —— 物理兜底判据
     *
     * <p><b>关键：以"目标高度"为参照，而非"生成高度"。</b>绝对上限的本意只是"防虚空无限下落"，
     * 该只衡量<b>穿过目标高度后</b>继续多掉的距离，与生成高度无关。
     * 旧实现用 {@code 生成Y − 当前Y}，把"生成点→目标"这段必经之路也算了进去——一旦
     * 生成高度 &gt; 绝对上限，铁砧会在到达目标前就被误删（飞一半消失）。改用
     * {@code 目标高度Y − 当前Y}：飞向目标途中恒为负（不触发），穿过目标后才转正并增长，
     * 超过上限才删，与生成高度彻底解耦，调多高都不会误删。</p>
     *
     * <p>{@code 目标高度Y} 未设置（无穷小）时该式恒为负、不触发；此时铁砧已脱离穿墙交还原版
     * 物理，会自然落地，无需本兜底。</p>
     */
    private boolean 超过落空兜底() {
        if (!Double.isFinite(目标高度Y)) return false;
        return 目标高度Y - this.getY() > 绝对下落上限;
    }

    // ==================== 导向 ====================

    private void 施加导向() {
        Entity 目标 = 解析目标();
        if (目标 == null) {
            目标UUID = null; // 目标消失 → 停止导向，退化为普通穿墙下落
            return;
        }

        float 强度 = 获取导向强度();
        if (强度 <= 0f) return;

        double dx = 目标.getX() - this.getX();
        double dz = 目标.getZ() - this.getZ();
        double 水平距离 = Math.sqrt(dx * dx + dz * dz);
        if (水平距离 < 1.0E-4) return;

        double 修正量 = 基础导向力 * 强度;
        double 修正x = dx / 水平距离 * 修正量;
        double 修正z = dz / 水平距离 * 修正量;

        Vec3 速度 = this.getDeltaMovement();
        double 新vx = 速度.x + 修正x;
        double 新vz = 速度.z + 修正z;

        double 新水平速度 = Math.sqrt(新vx * 新vx + 新vz * 新vz);
        if (新水平速度 > 水平速度上限) {
            double 缩放 = 水平速度上限 / 新水平速度;
            新vx *= 缩放;
            新vz *= 缩放;
        }

        this.setDeltaMovement(新vx, 速度.y, 新vz);
        this.hasImpulse = true;
    }

    // ==================== 命中 ====================

    /**
     * 检测当前是否撞到目标（AABB 相交）。仅检测追踪的那个目标，避免误伤旁人
     */
    @Nullable
    private LivingEntity 检测命中() {
        Entity 目标 = 解析目标();
        if (!(目标 instanceof LivingEntity 生物)) return null;

        // 用自身碰撞箱稍微膨胀，做连续帧的相交判断（防高速穿过的漏检）
        AABB 自身 = this.getBoundingBox().inflate(0.1);
        if (自身.intersects(生物.getBoundingBox())) {
            return 生物;
        }

        // 高速下落补充：检测从上一位置到当前位置这一段是否扫过目标
        List<LivingEntity> 命中列表 = this.level().getEntitiesOfClass(
                LivingEntity.class,
                自身.expandTowards(0, this.yo - this.getY(), 0),
                e -> e == 生物);
        return 命中列表.isEmpty() ? null : 命中列表.get(0);
    }

    /**
     * 造成砸击伤害。穿墙后铁砧不会触发原版"落地砸击"，故飞行命中时主动造成一次伤害。
     *
     * <p>最终伤害 = <b>基础坠落伤害</b>（命中瞬间按真实飞行距离 {@code 生成Y − 当前Y} 经
     * {@link 原版坠落伤害工具} 动态算，掉得越高越疼）+ <b>附加伤害</b>（魔法部分，由灾厄在发作时
     * 经统一公式算好塞入）。公式仍只在 灾厄伤害计算 / 原版坠落伤害工具 实现，实体只负责相加与施加。</p>
     */
    private void 造成砸击伤害(LivingEntity 目标) {
        // 基础坠落伤害：用真实飞行距离（出生高度 − 当前高度），拟真"掉多高砸多疼"
        double 飞行距离 = 生成Y - this.getY();
        float 基础伤害 = 原版坠落伤害工具.计算坠落伤害(飞行距离, 每格伤害, 坠落伤害上限);

        float 最终伤害 = 基础伤害 + 附加伤害;
        if (最终伤害 <= 0f) return;
        // 以来源使用者身份施加：伤害源虽是环境(fallingBlock)，但本次是"该使用者通过灾厄造成"，
        // 盖章后受伤拦截才能在"仅使用者来源"档下识别归属、正确放大易损（见 灾厄伤害归属）。
        灾厄伤害归属.以使用者施加(来源使用者UUID,
                () -> 目标.hurt(this.damageSources().fallingBlock(this), 最终伤害));
    }

    // ==================== 沿途破坏 ====================

    /**
     * 破坏从上一 tick 高度到当前高度、本实体所在 x/z 列的方块（穿墙竖直隧道）
     */
    private void 破坏沿途(double 上一格Y) {
        ServerLevel level = (ServerLevel) this.level();
        int x = Mth_floor(this.getX());
        int z = Mth_floor(this.getZ());
        int y1 = Mth_floor(上一格Y);
        int y2 = Mth_floor(this.getY());
        方块破坏工具.破坏竖直路径(level, x, z, y1, y2);
    }

    // ==================== 落地 → 炸碗坑 ====================

    /**
     * 落地结算：以给定落点为碗坑底部中心，（若允许）炸碗状坑，然后消失。
     *
     * @param 落点 碗坑底部中心方块位置（由 {@link #向下寻找落点()} 给出）
     */
    private void 落地处理(BlockPos 落点) {
        if (破坏方块) {
            ServerLevel level = (ServerLevel) this.level();
            方块破坏工具.破坏碗状坑(level, 落点, 碗坑各层半径);
        }
        this.discard();
    }

    // ==================== 工具 ====================

    @Nullable
    private Entity 解析目标() {
        if (目标UUID == null) return null;
        return ((ServerLevel) this.level()).getEntity(目标UUID);
    }

    private static int Mth_floor(double v) {
        return net.minecraft.util.Mth.floor(v);
    }

    // ==================== 持久化 ====================

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (目标UUID != null) {
            tag.putUUID("CalamityTarget", 目标UUID);
        }
        tag.putFloat("CalamityGuide", 获取导向强度());
        tag.putBoolean("CalamityPhase", 穿墙中);
        tag.putBoolean("CalamityBreak", 破坏方块);
        tag.putDouble("CalamityTargetY", 目标高度Y);
        tag.putDouble("CalamitySpawnY", 生成Y);
        tag.putDouble("CalamityMaxFall", 绝对下落上限);
        tag.putFloat("CalamityExtraDmg", 附加伤害);
        tag.putDouble("CalamityDmgPerBlock", 每格伤害);
        tag.putDouble("CalamityMaxFallDmg", 坠落伤害上限);
        if (来源使用者UUID != null) {
            tag.putUUID("CalamitySourceUser", 来源使用者UUID);
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("CalamityTarget")) {
            目标UUID = tag.getUUID("CalamityTarget");
        }
        设置导向强度(tag.getFloat("CalamityGuide"));
        穿墙中 = tag.getBoolean("CalamityPhase");
        破坏方块 = tag.getBoolean("CalamityBreak");
        目标高度Y = tag.getDouble("CalamityTargetY");
        生成Y = tag.getDouble("CalamitySpawnY");
        绝对下落上限 = tag.contains("CalamityMaxFall") ? tag.getDouble("CalamityMaxFall") : Double.MAX_VALUE;
        附加伤害 = tag.getFloat("CalamityExtraDmg");
        每格伤害 = tag.getDouble("CalamityDmgPerBlock");
        坠落伤害上限 = tag.getDouble("CalamityMaxFallDmg");
        if (tag.hasUUID("CalamitySourceUser")) {
            来源使用者UUID = tag.getUUID("CalamitySourceUser");
        }
        // 还原物理状态
        this.noPhysics = 穿墙中;
    }

    // ==================== 类型 ====================

    @Override
    public EntityType<?> getType() {
        return ModEntities.GUIDED_FALLING_BLOCK.get();
    }

    // ==================== 静态工厂 ====================

    /**
     * 在指定位置生成一个导向坠物并加入世界（出生即穿墙态）
     *
     * 封装：创建实体、设置外观方块、初始位置、落地无原版残留、进入穿墙、加入世界。
     * 生成后调用方继续设置目标/导向强度/破坏开关/目标高度/绝对上限/初速等。
     *
     * @param level    服务端维度
     * @param 位置     生成位置（坠物起点）
     * @param 方块状态 坠物外观（如铁砧）
     * @return 已加入世界的导向坠物实体
     */
    public static 导向坠物实体 生成(ServerLevel level,
                                  Vec3 位置,
                                  net.minecraft.world.level.block.state.BlockState 方块状态) {
        导向坠物实体 坠物 = new 导向坠物实体(ModEntities.GUIDED_FALLING_BLOCK.get(), level);

        // 设置外观方块（私有字段，经 Accessor 写入，保证客户端正确渲染）
        ((com.v2t.puellamagi.mixin.access.FallingBlockEntityAccessor) 坠物)
                .puellamagi$setBlockState(方块状态);

        坠物.setPos(位置.x, 位置.y, 位置.z);
        坠物.setDeltaMovement(Vec3.ZERO);
        坠物.xo = 位置.x;
        坠物.yo = 位置.y;
        坠物.zo = 位置.z;
        坠物.setStartPos(坠物.blockPosition());
        坠物.生成Y = 位置.y;

        // 落地无原版残留：不放方块、不掉原方块物品（破坏沿途/碗坑由我方逻辑处理）
        ((com.v2t.puellamagi.mixin.access.FallingBlockEntityAccessor) 坠物)
                .puellamagi$setCancelDrop(true);

        // 出生即穿墙
        坠物.进入穿墙();

        level.addFreshEntity(坠物);
        return 坠物;
    }
}
