package com.v2t.puellamagi.system.replay.frame;

import com.v2t.puellamagi.api.access.ILivingEntityAccess;
import com.v2t.puellamagi.mixin.timestop.WalkAnimationStateAccessor;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.WalkAnimationState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * 实体单帧数据（精简版）
 *
 * 三层存储策略：
 * - 插值提示：位置/朝向/速度/地面状态 — NBT中不精确的渲染关键字段
 * - 状态NBT：实体的完整状态 — 每帧都存储，不再差分
 * - 渲染驱动：由MC自己的动画计算器处理（不再手动管理walkDist/bob等）
 *
 * 精简前30+个手动字段 → 精简后12个核心字段
 * 生命值/受击/死亡/装备/使用物品/挥手/姿态/潜行/冲刺等全部从NBT恢复
 * 新增实体状态自动被覆盖，无需手动添加字段
 *
 * 应用顺序（极其重要）：
 * 1. 如果有状态NBT → entity.load(nbt) → 恢复一切状态
 * 2. 手动设旧值 = 上一帧 → 给渲染插值用
 * 3. 手动设当前值 = 当前帧 → 覆盖NBT中的位置/朝向（NBT的位置不准确）
 * 4. 调用MC原生动画计算 → 不再手动管理walkDist/bob
 *
 * 网络同步：
 * - 服务端每tick通过复刻帧同步包发给客户端
 * - 客户端收到后应用到本地实体（取代connection.teleport）
 * - 客户端和服务端都cancel实体tick，全部由帧数据驱动
 *
 * 动作动画（§17 AI分身回放专用）：
 * - 挥手/攻击进度/受击/死亡/使用物品等是<b>瞬态渲染字段</b>，saveWithoutId 不保存，
 *   也不随 load(nbt) 恢复；怪物靠服务端 帧驱动器.广播动画事件 补这条链。
 * - 但 AI 分身是<b>纯客户端实体</b>，服务端不知道它存在 → 广播链对分身断了。
 * - 故每帧额外采集这些动作字段（{@link 动作动画}），分身应用时直接硬设 → 不依赖任何服务端广播。
 * - 怪物驱动<b>不读</b>这些字段（只有分身分支调 {@link #应用动作动画}）→ 怪物行为零变化。
 */
public class 实体帧数据 {

    // ==================== 身份 ====================

    private final UUID 实体UUID;

    // ==================== 插值提示（每帧必有） ====================

    private final double x, y, z;
    private final float yRot, xRot;
    private final float yBodyRot;
    private final float yHeadRot;
    private final double velX, velY, velZ;
    private final boolean 在地面上;

    // ==================== 状态NBT（每帧都有） ====================

    /**
     * 实体的完整状态
     * 排除了Pos/Rotation/Motion（由手动字段管理）
     * 不再差分 — 每帧都存储完整NBT
     *
     * 包含：生命值、受击时间、死亡时间、装备、使用物品、
     *       挥手、攻击动画、姿态、潜行、冲刺、药水效果等
     */
    @Nullable
    private final CompoundTag 状态NBT;

    // ==================== 动作动画（§17 分身专用，瞬态字段，怪物不读） ====================

    /**
     * 瞬态动作动画状态（挥手/攻击/受击/死亡/使用物品）。
     * 仅供 AI 分身回放使用，怪物驱动不读取。可能为 null（旧数据/非活体）。
     */
    @Nullable
    private final 动作动画 动作;

    // ==================== 姿态语义（NBT 管不到，与动作动画同类的独立通道） ====================

    /**
     * 本帧身体姿态（潜行/冲刺/姿态）。
     *
     * <p>为什么不能靠 {@link #状态NBT} 恢复：这些是 SynchedEntityData，
     * {@code saveWithoutId} 不保存、{@code load} 也恢复不出来。详见 {@link 姿态语义} 类注释。</p>
     *
     * <p>可能为 null（非活体实体，如投射物/掉落物——它们没有姿态可言）。</p>
     */
    @Nullable
    private final 姿态语义 姿态;

    // ==================== 构造器 ====================

    private 实体帧数据(Builder builder) {
        this.实体UUID = builder.实体UUID;
        this.x = builder.x;
        this.y = builder.y;
        this.z = builder.z;
        this.yRot = builder.yRot;
        this.xRot = builder.xRot;
        this.yBodyRot = builder.yBodyRot;
        this.yHeadRot = builder.yHeadRot;
        this.velX = builder.velX;
        this.velY = builder.velY;
        this.velZ = builder.velZ;
        this.在地面上 = builder.在地面上;
        this.状态NBT = builder.状态NBT;
        this.动作 = builder.动作;
        this.姿态 = builder.姿态;
    }

    // ==================== NBT工具方法 ====================

    /**
     * 从实体采集状态NBT（排除位置/朝向/速度相关tag，保留实体类型id）
     *
     * 排除的tag：
     * - Pos, Rotation, Motion → 由手动字段管理（手动字段更精确）
     * - UUID → 生成实体时手动设回，保证一致
     *
     * 保留 id（实体类型）的原因（§15 世界状态轨·录制期新生实体重现）：
     *   回放期"录制中途才出现的实体"（箭矢/掉落物/经验球等）在世界回滚后并不存在，
     *   需要在它出现的那一帧按本NBT用 EntityType.loadEntityRecursive **生成**出来。
     *   生成必须知道实体类型，故保留 id。
     *   对"已存在实体"调 entity.load(nbt) 时 id 键被忽略，无副作用；
     *   每帧 id 相同，不影响 NBT 差异检测。
     *
     * @return 状态NBT（含类型id，可用于生成实体，也可用于 load 已存在实体）
     */
    public static CompoundTag 采集状态NBT(Entity entity) {
        CompoundTag full = new CompoundTag();
        entity.saveWithoutId(full);

        // 补上实体类型id（saveWithoutId 不写 id），供回放期生成实体用
        net.minecraft.resources.ResourceLocation typeKey =
                net.minecraft.world.entity.EntityType.getKey(entity.getType());
        full.putString("id", typeKey.toString());

        // 移除由手动字段管理的tag（手动字段更精确）
        full.remove("Pos");
        full.remove("Rotation");
        full.remove("Motion");
        full.remove("UUID");

        return full;
    }

    /**
     * 比较两个状态NBT是否相同
     */
    public static boolean NBT相同(@Nullable CompoundTag a, @Nullable CompoundTag b) {
        if (a == null && b == null) return true;
        if (a == null || b == null) return false;
        return a.equals(b);
    }

    // ==================== 从实体采集 ====================

    /**
     * 从活体实体采集一帧数据（插值提示 + 完整NBT + 动作动画）
     *
     * 不再需要手动采集20+个动画字段
     * NBT包含一切持久状态；瞬态动作动画单独采集（供分身用）
     */
    public static 实体帧数据 从实体采集(LivingEntity entity) {
        return new Builder(entity.getUUID())
                .位置(entity.getX(), entity.getY(), entity.getZ())
                .朝向(entity.getYRot(), entity.getXRot())
                .身体朝向(entity.yBodyRot, entity.yHeadRot)
                .速度(entity.getDeltaMovement())
                .在地面(entity.onGround())
                .状态NBT(采集状态NBT(entity))
                .动作(动作动画.采集(entity))
                .姿态(姿态语义.采集(entity))
                .构建();
    }

    /**
     * 从非活体实体采集一帧数据（投射物、掉落物等）
     * 只记录位置/朝向/速度 + NBT
     */
    public static 实体帧数据 从普通实体采集(Entity entity) {
        return new Builder(entity.getUUID())
                .位置(entity.getX(), entity.getY(), entity.getZ())
                .朝向(entity.getYRot(), entity.getXRot())
                .身体朝向(entity.getYRot(), entity.getYRot())
                .速度(entity.getDeltaMovement())
                .在地面(entity.onGround())
                .状态NBT(采集状态NBT(entity))
                .构建();
    }

    // ==================== Getter ====================

    public UUID 获取UUID() { return 实体UUID; }

    // 位置
    public double 获取X() { return x; }
    public double 获取Y() { return y; }
    public double 获取Z() { return z; }
    public Vec3 获取位置() { return new Vec3(x, y, z); }

    // 朝向
    public float 获取YRot() { return yRot; }
    public float 获取XRot() { return xRot; }
    public float 获取身体YRot() { return yBodyRot; }
    public float 获取头部YRot() { return yHeadRot; }

    // 速度
    public Vec3 获取速度() { return new Vec3(velX, velY, velZ); }

    // 其他
    public boolean 是否在地面() { return 在地面上; }

    // NBT
    public boolean 有状态NBT() { return 状态NBT != null; }
    @Nullable
    public CompoundTag 获取状态NBT() { return 状态NBT; }

    /** 本帧姿态语义；非活体实体为 null（调用方据此跳过） */
    @Nullable
    public 姿态语义 获取姿态语义() { return 姿态; }

    // ==================== 网络序列化 ====================

    /**
     * 写入网络包
     * 精简后只序列化12个字段 + NBT + 动作动画
     */
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(实体UUID);

        // 位置朝向
        buf.writeDouble(x);
        buf.writeDouble(y);
        buf.writeDouble(z);
        buf.writeFloat(yRot);
        buf.writeFloat(xRot);
        buf.writeFloat(yBodyRot);
        buf.writeFloat(yHeadRot);

        // 速度
        buf.writeDouble(velX);
        buf.writeDouble(velY);
        buf.writeDouble(velZ);

        // 状态
        buf.writeBoolean(在地面上);

        // 状态NBT（每帧都有）
        buf.writeBoolean(状态NBT != null);
        if (状态NBT != null) {
            buf.writeNbt(状态NBT);
        }

        // 动作动画（分身用，可能为null）
        buf.writeBoolean(动作 != null);
        if (动作 != null) {
            动作.encode(buf);
        }

        // 姿态语义（活体才有，非活体为null）
        buf.writeBoolean(姿态 != null);
        if (姿态 != null) {
            姿态.encode(buf);
        }
    }

    /**
     * 从网络包读取
     */
    public static 实体帧数据 decode(FriendlyByteBuf buf) {
        UUID uuid = buf.readUUID();

        Builder builder = new Builder(uuid)
                .位置(buf.readDouble(), buf.readDouble(), buf.readDouble())
                .朝向(buf.readFloat(), buf.readFloat())
                .身体朝向(buf.readFloat(), buf.readFloat())
                .速度(new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()))
                .在地面(buf.readBoolean());

        // 状态NBT
        boolean hasNBT = buf.readBoolean();
        if (hasNBT) {
            builder.状态NBT(buf.readNbt());
        }

        // 动作动画
        boolean has动作 = buf.readBoolean();
        if (has动作) {
            builder.动作(动作动画.decode(buf));
        }

        // 姿态语义（读写顺序须与 encode 一致）
        boolean has姿态 = buf.readBoolean();
        if (has姿态) {
            builder.姿态(姿态语义.decode(buf));
        }

        return builder.构建();
    }

    // ==================== 应用到实体 ====================

    /**
     * 将帧数据应用到活体实体（服务端 + 客户端通用）
     *
     * 应用顺序：
     * 1. load状态NBT（恢复一切状态：血量/受击/死亡/装备/使用物品/挥手/药水等）
     * 2. 设旧值 = 上一帧 → 给渲染插值用
     * 3. 设当前值 = 当前帧 → 覆盖NBT中的位置/朝向
     * 4. 驱动动画系统 → 调用MC原生方法
     *
     * 不再手动设20+个动画字段 — 全部由NBT恢复
     * 新增的动画状态自动被覆盖
     *
     * 注意：本方法<b>不</b>应用动作动画（{@link #应用动作动画}），保持怪物路径行为不变。
     *
     * @param entity 目标实体
     * @param 上一帧 上一tick的帧数据（用于旧值），首帧传null
     */
    public void 应用到活体(LivingEntity entity, @Nullable 实体帧数据 上一帧) {

        // ======== 第1步：load状态NBT ========
        // 恢复一切状态：生命值、受击时间、死亡时间、装备、使用物品、挥手、
        // 攻击动画、姿态、潜行、冲刺、药水效果、着火等
        if (状态NBT != null) {
            entity.load(状态NBT);
        }

        // ======== 第2步：旧值（插值起点） ========
        if (上一帧 != null) {
            // 位置旧值（两组）
            entity.xo = 上一帧.x;
            entity.yo = 上一帧.y;
            entity.zo = 上一帧.z;
            entity.xOld = 上一帧.x;
            entity.yOld = 上一帧.y;
            entity.zOld = 上一帧.z;

            // 朝向旧值
            entity.yRotO = 上一帧.yRot;
            entity.xRotO = 上一帧.xRot;
            entity.yBodyRotO = 上一帧.yBodyRot;
            entity.yHeadRotO = 上一帧.yHeadRot;

            // 攻击动画旧值（从NBT恢复后entity.attackAnim是当前值）
            // 旧值需要设为上一帧NBT恢复后的值
            // 但上一帧的attackAnim在NBT恢复时已经被覆盖了
            // 所以这里不设oAttackAnim — MC自己在tick中管理
        } else {
            // 首帧：旧值 = 当前值（无插值，静止一帧）
            entity.xo = x;
            entity.yo = y;
            entity.zo = z;
            entity.xOld = x;
            entity.yOld = y;
            entity.zOld = z;

            entity.yRotO = yRot;
            entity.xRotO = xRot;
            entity.yBodyRotO = yBodyRot;
            entity.yHeadRotO = yHeadRot;
        }

        // ======== 第3步：当前值（覆盖NBT） ========

        // 位置与朝向（NBT中的值不精确，用手动字段覆盖）
        entity.setPos(x, y, z);
        entity.setYRot(yRot);
        entity.setXRot(xRot);
        entity.yBodyRot = yBodyRot;
        entity.yHeadRot = yHeadRot;
        entity.setYHeadRot(yHeadRot);

        // 速度
        entity.setDeltaMovement(velX, velY, velZ);

        // 地面状态
        entity.setOnGround(在地面上);

        // ======== 第4步：驱动动画系统 ========

        // 计算本tick移动量（用于walkDist和bob）
        double prevX = (上一帧 != null) ? 上一帧.x : x;
        double prevZ = (上一帧 != null) ? 上一帧.z : z;
        float dx = (float) (x - prevX);
        float dz = (float) (z - prevZ);
        float horizontalDist = (float) Math.sqrt(dx * dx + dz * dz);

        // walkDist：手部左右摇摆幅度（旧版兼容字段）
        entity.walkDistO = entity.walkDist;
        entity.walkDist += Math.min(horizontalDist * 0.6f, 1.0f);

        // WalkAnimationState：MC1.20.1中真正驱动走路动画的系统
        // cancel tick后MC不会调用WalkAnimationState.update()
        // 需要手动更新speed和position，否则腿不会动
        if (entity instanceof ILivingEntityAccess access) {
            WalkAnimationState walkAnim = access.puellamagi$getWalkAnimation();
            WalkAnimationStateAccessor walkAccessor = (WalkAnimationStateAccessor) (Object) walkAnim;
            // speedOld = 上一帧的speed（用于插值）
            walkAccessor.setSpeedOld(walkAccessor.getSpeed());
            // speed：根据水平移动距离计算，和MC原生LivingEntity.calculateEntityAnimation一致
            float speedTarget = Math.min(horizontalDist * 4.0f, 1.0f);
            walkAccessor.setSpeed(walkAccessor.getSpeed() + (speedTarget - walkAccessor.getSpeed()) * 0.4f);
            // position：累加speed，驱动腿部摆动周期
            walkAccessor.setPosition(walkAccessor.getPosition() + walkAccessor.getSpeed());
        }

        // bob：第一人称镜头/手部上下晃动
        if (entity instanceof net.minecraft.world.entity.player.Player player) {
            player.oBob = player.bob;
            float bobTarget = (在地面上 && entity.deathTime == 0)
                    ? Math.min(0.1f, horizontalDist) : 0.0f;
            player.bob += (bobTarget - player.bob) * 0.4f;
        }
    }

    /**
     * 将帧数据应用到普通实体（投射物、掉落物等）
     */
    public void 应用到普通实体(Entity entity, @Nullable 实体帧数据 上一帧) {
        // NBT
        if (状态NBT != null) {
            entity.load(状态NBT);
        }

        // 旧值 — 两组都要设
        if (上一帧 != null) {
            entity.xo = 上一帧.x;
            entity.yo = 上一帧.y;
            entity.zo = 上一帧.z;

            entity.xOld = 上一帧.x;
            entity.yOld = 上一帧.y;
            entity.zOld = 上一帧.z;

            entity.yRotO = 上一帧.yRot;
            entity.xRotO = 上一帧.xRot;
        } else {
            entity.xo = x;
            entity.yo = y;
            entity.zo = z;

            entity.xOld = x;
            entity.yOld = y;
            entity.zOld = z;

            entity.yRotO = yRot;
            entity.xRotO = xRot;
        }

        // 当前值
        entity.setPos(x, y, z);
        entity.setYRot(yRot);
        entity.setXRot(xRot);
        entity.setDeltaMovement(velX, velY, velZ);
        entity.setOnGround(在地面上);
    }

    /**
     * 平滑驱动普通实体（投射物/掉落物等）——客户端专用，复用 §19 分身 lerpTo 手法消除掉帧。
     *
     * <p><b>为什么不再"每 tick 硬设位置 + cancel tick"</b>：帧是 20Hz、画面 60+Hz，硬设法靠
     * {@code xOld→x} 在 tick 间插值，但客户端收帧包的时机与 tick 边界不对齐（包抖动）——
     * 某 tick 没新帧就重复设同一对 → 渲染插值卡在终点 → 下一 tick 跳两步 = 掉帧。</p>
     *
     * <p><b>本方法（与分身同源）</b>：客户端投射物 tick 在 {@code lerpSteps>0} 时走 lerp 平滑插值、
     * <b>跳过自身物理</b>。故<b>不 cancel tick</b>、每 tick 用 {@code lerpTo} 喂精确帧目标（steps=3，
     * 原版画其他实体同款手感）：</p>
     * <ul>
     *   <li><b>结果精准</b>：lerp 目标每 tick 都是帧数据的精确值；</li>
     *   <li><b>过程平滑</b>：MC 原生 lerp 专为"位置包不定期到达"设计 → 天然吸收包抖动，不掉帧；</li>
     *   <li><b>不自飞</b>：每 tick 重喂使 lerpSteps 常驻 &gt;0 → 投射物永远走 lerp、绝不跑自身物理偏离录制。</li>
     * </ul>
     *
     * <p>⚠ 不每帧 load(状态NBT)：load 是整体重置、会冲掉 lerp 进度（同分身教训）。
     * 持久态(发光/暴击等)由该实体"出现那一帧"的首帧 {@link #应用到普通实体}（含 load）设好，之后只 lerp 位置。
     * 调用方据"上一帧是否为 null"区分首帧(走应用到普通实体) / 后续帧(走本方法)。</p>
     *
     * @param entity 客户端被控制的投射物 / 掉落物（非 LivingEntity）
     */
    public void 平滑驱动普通实体(Entity entity) {
        entity.lerpTo(x, y, z, yRot, xRot, 3);
    }

    /**
     * 把瞬态动作动画硬设到分身（§17 分身专用）。
     *
     * <p>仅在 AI 分身分支调用，怪物驱动不调 → 不改变怪物行为。
     * 在 {@link #应用到活体} 之后调用：load NBT 不会恢复这些瞬态字段，由本方法补齐。</p>
     *
     * @param 分身 AI 分身实体
     */
    public void 驱动动作边沿(LivingEntity 活体, @Nullable 实体帧数据 上一帧) {
        if (动作 != null) {
            动作.边沿触发(活体, 上一帧 != null ? 上一帧.动作 : null);
        }
    }

    /**
     * 本体专用·精确驱动动作（本体 useItem 每帧对齐，避免边沿触发与本体原生 tick 打架）。
     *
     * <p>与 {@link #驱动动作边沿}（分身用）区别：本体不 cancel tick、原版每帧维护 useItem，
     * 故 useItem 这类连续量必须每帧精确对齐而非只在翻转时触发。详见 {@link 动作动画#精确驱动}。</p>
     *
     * @param 本体   LocalPlayer 本体
     * @param 上一帧 上一 tick 帧（瞬态动作边沿检测用）
     */
    public void 驱动动作精确(LivingEntity 本体, @Nullable 实体帧数据 上一帧) {
        if (动作 != null) {
            动作.精确驱动(本体, 上一帧 != null ? 上一帧.动作 : null);
        }
    }

    /**
     * 平滑驱动分身（§19 修正·像真实玩家一样丝滑）。
     *
     * <p>不再"每 tick 硬掰位置 + cancel tick"（那样 MC 维护插值的字段全停了，每秒20次硬掰，
     * 镜头怼着看就一顿一顿）。改用 MC 渲染其他真实玩家的方式：</p>
     * <ol>
     *   <li>load 持久状态（血量/装备/姿态，NBT 已移除 Pos/Rotation/Motion，不碰位置）；</li>
     *   <li>{@code lerpTo} 喂插值目标，分身 tick 时平滑滑过去（steps=3，与原版其他玩家同款手感）；</li>
     *   <li>动作走<b>边沿触发</b>，让分身自己 tick 推进 swing/拉弓动画，而非每帧硬设被 tick 覆盖。</li>
     * </ol>
     * <p>调用方<b>不要 cancel 分身 tick</b>——让 RemotePlayer.tick 自己消费 lerp、算走路动画，
     * 所有插值字段由 MC 维护，绝对丝滑。</p>
     *
     * @param 分身   AI 分身
     * @param 上一帧 镜像玩家上一 tick 帧（用于动作边沿检测），首帧传 null
     */
    public void 驱动分身平滑(LivingEntity 分身, @Nullable 实体帧数据 上一帧) {
        // ⚠ 绝不每帧 load(状态NBT)：load 是"整体重置实体"的重操作，会冲掉 RemotePlayer 的
        //   lerp 插值进度（lerpX/lerpY/lerpSteps）→ 分身位置每帧乱跳 → 相机锁它则镜头乱飞、钻进方块。
        //   持久状态（装备等）改由调用方每帧从镜像玩家轻量 copy（见 Mixin 分身分支），不经 load、不碰 lerp。

        // 位置/朝向：steps=3 平滑插值（与原版其他玩家同款手感）
        驱动分身位置朝向(分身);

        // 动作边沿触发：让分身自己 tick 推进 swing/拉弓动画，而非每帧硬设
        if (动作 != null) {
            动作.边沿触发(分身, 上一帧 != null ? 上一帧.动作 : null);
        }
    }

    /**
     * 分身专用·lerp 平滑驱动位置/朝向（steps=3，原版其他玩家手感）。
     *
     * <p>⚠ 仅 RemotePlayer（分身）可用。LocalPlayer（本体）<b>不能</b>用 lerp：
     * 实测证伪——{@code LivingEntity.aiStep()} 对"本地控制实体"会先执行 {@code lerpSteps=0}，
     * 把 lerp 目标当帧清空 → 本体纹丝不动。本体精确驱动改用 {@link #驱动本体精确}。</p>
     *
     * @param 分身 RemotePlayer 分身
     */
    private void 驱动分身位置朝向(LivingEntity 分身) {
        分身.lerpTo(x, y, z, yRot, xRot, 3);
        分身.lerpHeadTo(yHeadRot, 3);
    }

    /**
     * 本体专用·精确驱动位置/朝向（尝试I 定稿，在 {@code LocalPlayer.aiStep} TAIL 调用）。
     *
     * <p><b>为什么必须在 aiStep TAIL、且成对设旧值+当前值</b>（三次失败的总结）：</p>
     * <ul>
     *   <li>lerp 路线：本体 aiStep 会 {@code lerpSteps=0} 清空 → 不动。死路，已弃。</li>
     *   <li>tick 前手动设旧值：tick 开头 {@code setOldPosAndRot}/{@code baseTick} 把旧值覆盖成当前值
     *       → 旧值=当前值 → 不插值 → 镜头/位置每tick硬跳（掉帧感）。</li>
     * </ul>
     * <p>本方法在 aiStep <b>TAIL</b> 执行：此刻 travel 已被 {@link com.v2t.puellamagi.mixin.epitaph.client.EpitaphReplayTravelMixin}
     * 挡掉、输入已清零，本体位置/朝向还是上一 tick 设的"当前帧"=本次的上一帧。于是：</p>
     * <ol>
     *   <li>先把旧值设成"现在的当前值"（=上一帧）：{@code xOld/xo=getX()}、{@code xRotO=getXRot()} 等；</li>
     *   <li>再把当前值设成本帧目标：{@code setPos(x,y,z)}、{@code setYRot/setXRot}。</li>
     * </ol>
     * <p>旧值与当前值在同一处成对设定，<b>self-contained</b>，不依赖 MC 别处何时维护旧值 →
     * 渲染插值正好"上一帧→当前帧"=平滑；当帧直达目标=精确（准星/坐标准）。
     * 之后 {@code calculateEntityAnimation} 用 {@code getX()-xo}=真实位移 → 走路动画也对。</p>
     *
     * @param 本体 LocalPlayer 本体
     */
    public void 驱动本体精确(LivingEntity 本体, @Nullable 实体帧数据 上一帧) {
        // ======== 【路线2·数据定向同步】不走 load、不重建实体，状态各回各盒 ========
        //   load 的罪：对本体(=第一人称相机载体)，entity.load(NBT) 会把整个实体<b>重建</b>一遍——
        //   连 attributes/abilities/FOV/SynchedEntityData 这些渲染相机态也一起重置 → <b>单次调用就闪一帧</b>。
        //   黑名单/差分只能压低 load 次数=少闪，<b>跨不过"单次也闪"这个天花板</b>（两轮实测铁证）。
        //   ⇒ 凡基于 load 的方案对本体从架构上就是错的。换通道：
        //   路线2 只把"数据"定向写进<b>各自容器/字段</b>(背包/食物/经验/数值)，全程<b>不碰</b>实体重建、
        //   不碰 attributes/abilities/FOV → <b>结构上无闪源</b>。因不闪，故无需差分/黑名单，每帧直接写、永远对齐。
        //   （怪物仍走 应用到活体 的 load：它被 cancel tick、不是相机载体、重建无所谓。两条路各自正确。）
        if (本体 instanceof net.minecraft.world.entity.player.Player 玩家) {
            同步玩家可见状态(玩家);
        }

        // 位移基准：此刻(setPos前) 本体.getX() = 上一 tick 设的"当前帧" = 本次的上一帧。
        // 留作走路动画的位移计算（必须在 setPos 之前取）。
        double 上一帧X = 本体.getX();
        double 上一帧Z = 本体.getZ();

        // 1) 位置旧值 = 当前值（即上一帧）——渲染插值的起点
        本体.xOld = 本体.getX();
        本体.yOld = 本体.getY();
        本体.zOld = 本体.getZ();
        本体.xo = 本体.getX();
        本体.yo = 本体.getY();
        本体.zo = 本体.getZ();
        本体.yRotO = 本体.getYRot();
        本体.xRotO = 本体.getXRot();
        // 注：身体/头朝向(yBodyRot/yHeadRot)<b>不在此设</b>(I-h 回退)。
        //   I-h 曾在此每 tick 硬设头/身朝向，导致【第一人称手复位 + 第三人称飞一下】——
        //   位置可硬设(不影响 MC 后续逻辑)，但 yHeadRot 被 LocalPlayer tick 后续逻辑连贯维护，
        //   每 tick 打断重置 → 第一人称手臂/视角连续性被破坏。故朝向交回 MC 原生维护。
        //   此处只管位置 + 判定朝向(xRot/yRot，准星读它) + 走路动画。

        // 2) 当前值 = 本帧目标——渲染插值的终点（当帧直达=精确）
        本体.setPos(x, y, z);
        本体.setYRot(yRot);
        本体.setXRot(xRot);
        本体.setDeltaMovement(velX, velY, velZ);
        本体.setOnGround(在地面上);

        // 3) 走路动画（第三人称腿部摆动）——与怪物 应用到活体 第4步同款、已验证可用。
        // 为何需要：本体不 cancel tick，MC 原生 calculateEntityAnimation 在 aiStep 内、
        // 本方法(TAIL)设位置之前就跑了→拿到 0 位移→把走路速度压到 0→腿不摆(第三人称"平移僵硬")。
        // 故在此用"本帧目标 - 上一帧"的真实位移手动驱动 WalkAnimationState，覆盖那次 0 位移的结果。
        //
        // 注：曾用 if(false) 跳过整段验证"移动+转镜头时手臂甩一下"是否来自走路动画 →
        //   用户实测【甩依旧】→ <b>排除走路动画(walkDist/WalkAnimationState)</b>。已恢复。
        float dx = (float) (x - 上一帧X);
        float dz = (float) (z - 上一帧Z);
        float horizontalDist = (float) Math.sqrt(dx * dx + dz * dz);

        // walkDist：旧版兼容字段（部分模型/手臂摆动仍读它）
        本体.walkDistO = 本体.walkDist;
        本体.walkDist += Math.min(horizontalDist * 0.6f, 1.0f);

        // WalkAnimationState：MC1.20.1 真正驱动走路动画的系统，需手动推进 speed/position
        if (本体 instanceof ILivingEntityAccess access) {
            WalkAnimationState walkAnim = access.puellamagi$getWalkAnimation();
            WalkAnimationStateAccessor walkAccessor = (WalkAnimationStateAccessor) (Object) walkAnim;
            walkAccessor.setSpeedOld(walkAccessor.getSpeed());
            float speedTarget = Math.min(horizontalDist * 4.0f, 1.0f);
            walkAccessor.setSpeed(walkAccessor.getSpeed() + (speedTarget - walkAccessor.getSpeed()) * 0.4f);
            walkAccessor.setPosition(walkAccessor.getPosition() + walkAccessor.getSpeed());
        }

    }

    /**
     * 【路线2·定向同步】把帧 {@code 状态NBT} 里的玩家状态<b>定向</b>写进各自容器/字段——
     * 不走 {@code entity.load}、不重建实体、不碰 attributes/abilities/FOV → 结构上无闪源。
     *
     * <p><b>三类通道</b>（各自独立、互不干扰）：</p>
     * <ul>
     *   <li><b>背包</b>：{@code Inventory.load} 清空重填快捷栏/主背包/装备/副手。
     *       武器的子弹数、耐久等几乎都存在<b>物品自身 NBT</b> 里，随物品一起带回，无需单独处理。</li>
     *   <li><b>选中槽位</b>：手持第几格，直接赋值。</li>
     *   <li><b>vanilla 可见数值</b>（血量/着火/饥饿/经验）：固定集合、不随 mod 增长，各自 setter/read。</li>
     * </ul>
     *
     * <p><b>未覆盖（待后续通道补，明确告知不靠"快照兜底"）</b>：①玩家级 capability（蓝条/能量条等
     * 用 {@code neoforge:attachments} 存的自定义状态）需 capability 反序列化通道；②药水效果（影响 FOV/渲染，需谨慎）。
     * 本方法是可扩展骨架，新通道按同样"定向写、不重建"原则追加即可。</p>
     *
     * @param 玩家 回放本体（LocalPlayer）
     */
    private void 同步玩家可见状态(net.minecraft.world.entity.player.Player 玩家) {
        if (状态NBT == null) return;

        // —— 背包（含快捷栏/主背包/装备/副手）：Inventory.load 清空重填，物品 NBT 里的子弹数/耐久随之带回 ——
        //    9 = TAG_LIST，10 = TAG_COMPOUND（NBT 类型常量）。
        if (状态NBT.contains("Inventory", 9)) {
            玩家.getInventory().load(状态NBT.getList("Inventory", 10));
        }

        // —— 选中槽位（手持快捷栏第几格） ——
        if (状态NBT.contains("SelectedItemSlot")) {
            int 槽位 = 状态NBT.getInt("SelectedItemSlot");
            if (槽位 >= 0 && 槽位 < 9) {  // 9=快捷栏格数，MC 协议级固定常量
                玩家.getInventory().selected = 槽位;
            }
        }

        // —— vanilla 可见数值（固定集合、不随 mod 增长）：纯数据 setter，不碰渲染相机态 ——
        if (状态NBT.contains("Health")) {
            玩家.setHealth(状态NBT.getFloat("Health"));
        }
        玩家.setRemainingFireTicks(状态NBT.getShort("Fire"));
        玩家.getFoodData().readAdditionalSaveData(状态NBT);  // 读 foodLevel/饱食度/疲劳等
        if (状态NBT.contains("XpLevel")) 玩家.experienceLevel = 状态NBT.getInt("XpLevel");
        if (状态NBT.contains("XpP")) 玩家.experienceProgress = 状态NBT.getFloat("XpP");
        if (状态NBT.contains("XpTotal")) 玩家.totalExperience = 状态NBT.getInt("XpTotal");

        // —— Capability（通用兼容任意 mod 的玩家状态：蓝条/能量条/枪械冷却等）——
        //    neoforge:attachments 是 saveWithoutId 写出的所有 capability 序列化结果（采集端未 remove，每帧已带）。
        //    deserializeAttachments 会遍历本玩家所有已注册 capability、逐个 deserializeNBT → 不需知道是哪个 mod，
        //    装多少 mod 全自动覆盖。只反序列化数据、不重建实体、不碰 attributes/abilities/FOV → 不闪。
        //    这是回放"通用兼容"的核心，区别于 entity.load（重建实体=对本体相机=闪源）。
        if (状态NBT.contains(net.neoforged.neoforge.attachment.AttachmentHolder.ATTACHMENTS_NBT_KEY, 10) && 玩家 instanceof ILivingEntityAccess access) {  // 10=TAG_COMPOUND
            access.puellamagi$restoreAttachments(状态NBT.getCompound(net.neoforged.neoforge.attachment.AttachmentHolder.ATTACHMENTS_NBT_KEY));
        }
    }

    // ==================== 内部类：动作动画（瞬态渲染字段） ====================

    /**
     * 瞬态动作动画状态。
     *
     * <p>封装挥手/攻击进度/受击/死亡/使用物品这些<b>不写NBT、不随load恢复</b>的瞬态渲染字段，
     * 供 AI 分身"自带动画、不依赖服务端广播"使用。自带采集/序列化/应用，职责内聚。</p>
     */
    public static class 动作动画 {

        /** 是否正在挥手 */
        public final boolean 挥手中;
        /** 挥手计时（驱动摆臂周期） */
        public final int 挥手计时;
        /** 挥手的手序数：-1=无，0=主手，1=副手 */
        public final int 挥手手序数;
        /** 攻击动画进度（渲染直接用，决定摆臂幅度） */
        public final float 攻击动画;
        /** 攻击动画上一tick值（用于渲染插值） */
        public final float 攻击动画旧;
        /** 受击红闪剩余tick */
        public final int 受击时间;
        /** 受击红闪总时长 */
        public final int 受击时长;
        /** 死亡动画tick */
        public final int 死亡时间;
        /** 是否正在使用物品（拉弓/吃东西/格挡等） */
        public final boolean 使用物品中;
        /** 使用物品的手序数：0=主手，1=副手 */
        public final int 使用物品手序数;
        /** 使用物品剩余tick（决定拉弓进度等） */
        public final int 使用物品剩余;

        public 动作动画(boolean 挥手中, int 挥手计时, int 挥手手序数,
                        float 攻击动画, float 攻击动画旧,
                        int 受击时间, int 受击时长, int 死亡时间,
                        boolean 使用物品中, int 使用物品手序数, int 使用物品剩余) {
            this.挥手中 = 挥手中;
            this.挥手计时 = 挥手计时;
            this.挥手手序数 = 挥手手序数;
            this.攻击动画 = 攻击动画;
            this.攻击动画旧 = 攻击动画旧;
            this.受击时间 = 受击时间;
            this.受击时长 = 受击时长;
            this.死亡时间 = 死亡时间;
            this.使用物品中 = 使用物品中;
            this.使用物品手序数 = 使用物品手序数;
            this.使用物品剩余 = 使用物品剩余;
        }

        /**
         * 从活体实体采集当前瞬态动作动画。
         */
        public static 动作动画 采集(LivingEntity e) {
            InteractionHand 挥手 = e.swingingArm;
            boolean 用物品 = e.isUsingItem();
            InteractionHand 用手 = e.getUsedItemHand();
            int 用物品剩余 = (e instanceof ILivingEntityAccess access)
                    ? access.puellamagi$getUseItemRemaining() : 0;

            return new 动作动画(
                    e.swinging,
                    e.swingTime,
                    挥手 == null ? -1 : 挥手.ordinal(),
                    e.attackAnim,
                    e.oAttackAnim,
                    e.hurtTime,
                    e.hurtDuration,
                    e.deathTime,
                    用物品,
                    用手.ordinal(),
                    用物品剩余
            );
        }

        public void encode(FriendlyByteBuf buf) {
            buf.writeBoolean(挥手中);
            buf.writeVarInt(挥手计时);
            buf.writeVarInt(挥手手序数);
            buf.writeFloat(攻击动画);
            buf.writeFloat(攻击动画旧);
            buf.writeVarInt(受击时间);
            buf.writeVarInt(受击时长);
            buf.writeVarInt(死亡时间);
            buf.writeBoolean(使用物品中);
            buf.writeVarInt(使用物品手序数);
            buf.writeVarInt(使用物品剩余);
        }

        public static 动作动画 decode(FriendlyByteBuf buf) {
            return new 动作动画(
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readVarInt()
            );
        }

        /**
         * 边沿触发动作（§19 平滑版）：只在"状态翻转的那一刻"调用分身原生动作方法，
         * 让分身<b>自己 tick 推进</b>挥手/拉弓动画，而非每帧硬设（硬设会与 lerp 打架、抖动）。
         *
         * <p>挥手：上一帧没挥、这一帧挥 → swing()；
         * 拉弓/进食：上一帧没用、这一帧用 → startUsingItem()；反之 stopUsingItem()；
         * 受击：hurtTime 从 0 跳正 → hurt 动画（直接写 hurtTime/hurtDuration，渲染器读这个）。</p>
         *
         * @param 分身   AI 分身
         * @param 上一帧动作 上一 tick 的动作（首帧传 null，视为"什么都没发生"）
         */
        public void 边沿触发(LivingEntity 分身, @javax.annotation.Nullable 动作动画 上一帧动作) {
            boolean 上次挥手 = 上一帧动作 != null && 上一帧动作.挥手中;
            boolean 上次用物品 = 上一帧动作 != null && 上一帧动作.使用物品中;
            int 上次受击 = 上一帧动作 != null ? 上一帧动作.受击时间 : 0;

            InteractionHand 挥手手 = (挥手手序数 < 0) ? InteractionHand.MAIN_HAND
                    : InteractionHand.values()[挥手手序数];
            InteractionHand 用物品手 = InteractionHand.values()[使用物品手序数];

            // 挥手边沿：没挥→挥 → 触发一次原生挥手（分身 tick 自己推进 swingTime/attackAnim）
            if (挥手中 && !上次挥手) {
                分身.swing(挥手手);
            }

            // 使用物品边沿
            if (使用物品中 && !上次用物品) {
                分身.startUsingItem(用物品手);
            } else if (!使用物品中 && 上次用物品) {
                分身.stopUsingItem();
            }

            // 受击边沿：0→正 → 触发受击红闪（渲染器读 hurtTime/hurtDuration）
            if (受击时间 > 0 && 上次受击 == 0) {
                分身.hurtTime = 受击时间;
                分身.hurtDuration = 受击时长;
            }

            // 死亡（直接写，渲染器读 deathTime）
            分身.deathTime = 死亡时间;
        }

        /**
         * 本体专用·精确驱动动作（与分身的 {@link #边沿触发} 区别开）。
         *
         * <p><b>为什么本体不能用边沿触发</b>：边沿触发是给分身(RemotePlayer)设计的——只在状态翻转那一刻
         * start/stop 一次，靠实体自己 tick 推进。但<b>本体(LocalPlayer)不 cancel tick</b>，原版 aiStep
         * 每帧都在维护 useItem(递减 useItemRemaining、条件不满足就 stop)。边沿只 start 不每帧补 →
         * 与原版每帧维护<b>打架</b>：三叉戟 start 后被原版停掉(前摇后断)；吃东西帧数据 使用物品中 在
         * true/false 抖动时反复 start("拿-啃-拿-啃"循环)。</p>
         *
         * <p><b>本方法</b>：对 useItem 这类<b>连续量</b>改成<b>每帧精确驱动</b>(与位置/速度同思路)——
         * 帧说在用就确保 start 并<b>每帧强制设回 useItemRemaining</b>(覆盖原版递减/停止)；帧说不用就 stop。
         * 挥手/受击/死亡是<b>瞬态</b>，仍走边沿(每帧 swing 反而会重置 swingTime)。
         * 在 aiStep TAIL 调用，故对 useItemRemaining 的设值在原版 updateUsingItem 之后、能覆盖它。</p>
         *
         * @param 本体        LocalPlayer 本体
         * @param 上一帧动作  上一 tick 动作（首帧 null）；仅瞬态(挥手/受击)用它做边沿
         */
        public void 精确驱动(LivingEntity 本体, @javax.annotation.Nullable 动作动画 上一帧动作) {
            boolean 上次挥手 = 上一帧动作 != null && 上一帧动作.挥手中;
            int 上次受击 = 上一帧动作 != null ? 上一帧动作.受击时间 : 0;

            InteractionHand 挥手手 = (挥手手序数 < 0) ? InteractionHand.MAIN_HAND
                    : InteractionHand.values()[挥手手序数];
            InteractionHand 用物品手 = InteractionHand.values()[使用物品手序数];

            // 挥手：瞬态，走边沿（每帧 swing 会重置 swingTime → 错）
            if (挥手中 && !上次挥手) {
                本体.swing(挥手手);
            }

            // 使用物品：连续量，每帧精确对齐（不用边沿，避免与本体原生 aiStep 维护打架）
            if (使用物品中) {
                // 没在用 或 手不对 → 开始用（取本体手中物品，回放期背包已是录制态故物品正确）
                if (!本体.isUsingItem() || 本体.getUsedItemHand() != 用物品手) {
                    本体.startUsingItem(用物品手);
                }
                // 每帧强制对齐剩余 tick：覆盖原版 updateUsingItem 的递减/提前停止 → 蓄力/进食不中断
                if (本体 instanceof ILivingEntityAccess access) {
                    access.puellamagi$setUseItemRemaining(使用物品剩余);
                }
            } else {
                // 帧说不在用 → 若本体还在用则停（只停动画，不 release：投掷等后果由帧实体重现，不在此触发）
                if (本体.isUsingItem()) {
                    本体.stopUsingItem();
                }
            }

            // 受击红闪：瞬态边沿
            if (受击时间 > 0 && 上次受击 == 0) {
                本体.hurtTime = 受击时间;
                本体.hurtDuration = 受击时长;
            }

            // 死亡（直接写，渲染器读 deathTime）
            本体.deathTime = 死亡时间;
        }
    }

    // ==================== Builder ====================

    public static class Builder {
        private final UUID 实体UUID;

        // 插值提示
        private double x, y, z;
        private float yRot, xRot;
        private float yBodyRot, yHeadRot;
        private double velX, velY, velZ;
        private boolean 在地面上;

        // NBT
        @Nullable
        private CompoundTag 状态NBT;

        // 动作动画（分身用，可能为null）
        @Nullable
        private 动作动画 动作;

        // 姿态语义（活体才有，可能为null）
        @Nullable
        private 姿态语义 姿态;

        public Builder(UUID uuid) {
            this.实体UUID = uuid;
        }

        public Builder 位置(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
            return this;
        }

        public Builder 朝向(float yRot, float xRot) {
            this.yRot = yRot;
            this.xRot = xRot;
            return this;
        }

        public Builder 身体朝向(float yBodyRot, float yHeadRot) {
            this.yBodyRot = yBodyRot;
            this.yHeadRot = yHeadRot;
            return this;
        }

        public Builder 速度(Vec3 vel) {
            this.velX = vel.x;
            this.velY = vel.y;
            this.velZ = vel.z;
            return this;
        }

        public Builder 在地面(boolean onGround) {
            this.在地面上 = onGround;
            return this;
        }

        /**
         * 设置状态NBT
         * 精简后每帧都传入完整NBT，不再差分
         */
        public Builder 状态NBT(@Nullable CompoundTag nbt) {
            this.状态NBT = nbt;
            return this;
        }

        /**
         * 设置瞬态动作动画（§17 分身用）
         */
        public Builder 动作(@Nullable 动作动画 动作) {
            this.动作 = 动作;
            return this;
        }

        /**
         * 设置本帧姿态语义（潜行/冲刺/姿态）
         */
        public Builder 姿态(@Nullable 姿态语义 姿态) {
            this.姿态 = 姿态;
            return this;
        }

        public 实体帧数据 构建() {
            return new 实体帧数据(this);
        }
    }
}
