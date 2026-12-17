package com.v2t.puellamagi.client.clone;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * 分身实体（客户端假玩家）。
 *
 * <p>职责：作为「AI分身回放」方案里在客户端被生成、被状态帧驱动的玩家形态实体。
 * 之所以继承 {@link RemotePlayer}（而非自定义实体），是因为所有外观/模型mod
 * （原版皮肤、YSM、第一人称、披风等）都挂在玩家渲染管线 {@code AbstractClientPlayer}/{@code PlayerRenderer} 上，
 * 只有"玩家"形态的实体才能被它们自动接管渲染。</p>
 *
 * <p>关键冲突与对策：客户端世界按 UUID 去重，分身不能与本体共用同一 UUID（否则会被拒绝加入世界、不渲染）。
 * 因此分身使用全新随机 UUID 入场，但通过重写 {@link #getPlayerInfo()} 去查"真实玩家"的 PlayerInfo，
 * 让原版皮肤/披风照常解析。模型mod是否认得，取决于其按 UUID 还是按名字索引模型——已由第0步验证通过。</p>
 */
@OnlyIn(Dist.CLIENT)
public class 分身实体 extends RemotePlayer {

    /**
     * 皮肤/外观信息的来源玩家 UUID。
     * 分身自身的 UUID 是随机的，但外观要跟着这个真实玩家走。
     */
    private final UUID 皮肤来源UUID;

    /**
     * 虚影绘制透明度（0=全透明，1=不透明）。
     *
     * <p>公开为常量：渲染侧（{@code PhantomTranslucentMixin}）需要它，
     * 而"虚影长什么样"属于载体自身的属性，故定义在此、渲染侧只读取，不各持一份。</p>
     */
    public static final float 虚影透明度 = 0.35f;

    /**
     * 虚影模式：以半透明呈现（用于"已作废的命运态"这类需要一眼看出不真实的载体）。
     *
     * <p><b>本字段只是标记</b>，真正的半透明由 {@code PhantomTranslucentMixin} 在渲染入口
     * 把绘制缓冲包一层实现（见该类说明）。此处不重写 {@code isInvisible()} 之类的可见性方法。</p>
     *
     * <h3>为什么不用"报告隐身"那条原版捷径（已废弃的做法）</h3>
     * <p>原版 {@code LivingEntityRenderer.render} 里有
     * {@code translucent = !isBodyVisible(entity) && !entity.isInvisibleTo(本地玩家)} 这条分支，
     * 只要报告隐身即可让<b>基础模型</b>半透明，一行不写地拿到效果。但它有个致命副作用：
     * <b>大量 mod 的渲染层写着「实体隐身就不画」</b>——于是其它 mod 给玩家加的犄角/尾巴/饰品
     * 会<b>直接消失</b>，而不是变半透明。而且盔甲层也不吃这条路径的透明度。</p>
     *
     * <p>故改为在渲染入口统一包缓冲：所有层（基础模型、盔甲、任何 mod 加的层）
     * 都从同一入口取绘制缓冲，一视同仁地被换成半透明版，<b>不需要为任何 mod 写适配</b>。</p>
     *
     * <p>默认 false → 分身原有行为（正常不透明）<b>完全不变</b>。</p>
     */
    private boolean 虚影模式 = false;

    /**
     * 缓存查到的玩家信息，避免每帧重复查询连接列表。
     */
    @Nullable
    private PlayerInfo 缓存玩家信息;

    /**
     * @param level       客户端世界
     * @param profile     分身使用的档案（随机 UUID + 真实玩家名 + 复制过来的材质属性）
     * @param 皮肤来源UUID 真实玩家的 UUID，用于解析原版皮肤/披风
     */
    public 分身实体(ClientLevel level, GameProfile profile, UUID 皮肤来源UUID) {
        super(level, profile);
        this.皮肤来源UUID = 皮肤来源UUID;
        // 分身不参与物理、不受重力：位置/姿态完全由状态帧逐帧覆盖（与怪物帧驱动同理）
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    /**
     * 创建一个"镜像指定玩家"的分身：随机 UUID + 该玩家名/材质 + 照搬当前装备 + 初始位姿对齐。
     *
     * <p>这是分身的唯一构造入口，被正式回放（{@link 分身驱动器}）与渲染验证（{@link 分身渲染验证}）共用，
     * 避免"造分身"逻辑散落多处腐化。</p>
     *
     * @param 源玩家 外观/装备/初始位姿的来源（通常是本地玩家）
     * @param level  客户端世界
     * @return 已设置好外观与装备、但尚未加入世界的分身（加入世界由调用方负责）
     */
    public static 分身实体 创建镜像(AbstractClientPlayer 源玩家, ClientLevel level) {
        // 构造分身档案：全新随机 UUID（保证能加入客户端世界）+ 真实玩家名 + 复制材质属性
        GameProfile 源档案 = 源玩家.getGameProfile();
        GameProfile 分身档案 = new GameProfile(UUID.randomUUID(), 源档案.getName());
        for (Property 属性 : 源档案.getProperties().values()) {
            分身档案.getProperties().put(属性.name(), 属性);
        }

        // 外观跟随真实玩家 UUID（用于解析原版皮肤/披风）
        分身实体 分身 = new 分身实体(level, 分身档案, 源玩家.getUUID());

        // 初始位姿对齐源玩家（随后由帧驱动逐帧覆盖）
        分身.moveTo(源玩家.getX(), 源玩家.getY(), 源玩家.getZ(), 源玩家.getYRot(), 源玩家.getXRot());
        分身.setYBodyRot(源玩家.yBodyRot);
        分身.setYHeadRot(源玩家.getYHeadRot());

        // 照搬全部装备（主手/副手/盔甲）——模型mod常依赖这些做外观判断
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            分身.setItemSlot(slot, 源玩家.getItemBySlot(slot).copy());
        }

        return 分身;
    }

    /**
     * 重写皮肤信息查询：分身自身 UUID 是随机的，查不到外观，
     * 这里改为去查"真实玩家"的 PlayerInfo，从而让原版皮肤/披风正确显示。
     */
    @Nullable
    @Override
    protected PlayerInfo getPlayerInfo() {
        if (缓存玩家信息 == null) {
            var connection = Minecraft.getInstance().getConnection();
            if (connection != null) {
                缓存玩家信息 = connection.getPlayerInfo(皮肤来源UUID);
            }
        }
        return 缓存玩家信息;
    }

    /** 客户端本地解析外观。镜像保留独立的世界身份、装备和回放姿势。 */
    public AbstractClientPlayer 外观来源() {
        var owner = level().getPlayerByUUID(皮肤来源UUID);
        return owner instanceof AbstractClientPlayer source ? source : this;
    }

    @Override public PlayerSkin getSkin() {
        var owner = 外观来源();
        return owner == this ? super.getSkin() : owner.getSkin();
    }

    // ==================== 虚影模式 ====================

    /**
     * 设为虚影：此后本载体以半透明绘制（详见 虚影模式 字段注释）。
     * 单向开关——虚影载体的用途在创建时已确定，无需切回不透明。
     */
    public void 设为虚影() {
        this.虚影模式 = true;
    }

    public boolean 是否虚影() {
        return this.虚影模式;
    }

    /**
     * 走 RemotePlayer 原生 tick（§19 平滑版）。
     *
     * <p>RemotePlayer.tick 会消费 lerpTo 喂入的插值目标、平滑滑向目标位置/朝向，
     * 并自动计算走路动画（WalkAnimationState）、推进 swing/拉弓等动作 tick——
     * 这正是 MC 渲染"其他真实玩家"的丝滑管线。分身按真实玩家方式被带动，绝对丝滑、不抖。</p>
     *
     * <p>noPhysics + noGravity 已在构造时设置：分身不受重力/碰撞，位置完全由 lerp 目标决定，
     * 不会自己乱走，又能享受原生插值平滑。</p>
     */
    @Override
    public void tick() {
        super.tick();
    }
}
