package com.v2t.puellamagi.system.replay.frame;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;

/**
 * 姿态语义 —— 回放期回答「这一帧，这个角色的身体是什么姿态」
 *
 * <h3>治的是什么病</h3>
 * <p>回放期角色不蹲下。根因与「贴地平移」<b>同源</b>：都是<b>过程量未还原</b>——
 * 位置（结果）被逐帧硬设，但「他正蹲着」这件事没有任何地方写着。
 * 上一轮只补了「往哪边移动」，漏了「身体处于什么姿态」。</p>
 *
 * <h3>为什么 NBT 帧里没有它（一条错注释造成的盲区）</h3>
 * <p>{@link 实体帧数据} 原类注释断言「姿态/潜行/冲刺等全部从NBT恢复」，这句话是<b>错的</b>：
 * 潜行标志与姿态存在 {@code SynchedEntityData} 里，{@code saveWithoutId} <b>不保存</b>它们，
 * 故 {@code load(NBT)} 也恢复不出来。注释断言了一件没发生的事，于是没人再去查。</p>
 *
 * <p>按判据分类，它们与 {@link 实体帧数据.动作动画} 完全同类（「瞬态渲染字段，NBT 不存、
 * load 不恢复，必须单独走一条帧通道」），当年只是没一起纳进去。本类即补上这条通道。</p>
 *
 * <h3>为什么独立成类，而不塞进 动作动画</h3>
 * <p>两者虽同属「NBT 管不到」，但概念不同：动作动画是<b>一次性事件的进度</b>
 * （挥了一下、被打了一下、拉弓拉到几分），姿态是<b>持续存在的身体状态</b>。
 * 前者靠边沿触发、后者每帧对齐，应用方式本就不同；混在一处将来必然互相牵连。</p>
 *
 * <h3>为什么姿态用整数序号传</h3>
 * <p>{@code Pose} 是有限枚举，传序号即可，无需字符串。读回时越界一律退化为站立——
 * 这样即便将来枚举增删，旧数据也只是姿态退化，不会崩。</p>
 *
 * <h3>为什么潜行与冲刺一起放这里</h3>
 * <p>它们与姿态是同一件事的三个面：都描述「此刻身体是什么状态」，都由同一份帧数据决定，
 * 也都被动画mod读来选动画。分开传只会多出「三者不同帧」的可能。</p>
 *
 * <p><b>注意</b>：这里的「潜行」指<b>身体处于潜行状态</b>，不是「shift 键被按着」。
 * 二者不等价——低矮空间会强制蹲下而无人按键。故判据取状态、不取按键。</p>
 */
public final class 姿态语义 {

    /** 身体是否处于潜行状态（非「shift 键是否按下」，见类注释） */
    private final boolean 潜行;

    /** 是否处于冲刺状态 */
    private final boolean 冲刺;

    /** 姿态枚举序号（{@code Pose.ordinal()}）；越界时读回为站立 */
    private final int 姿态序数;

    private 姿态语义(boolean 潜行, boolean 冲刺, int 姿态序数) {
        this.潜行 = 潜行;
        this.冲刺 = 冲刺;
        this.姿态序数 = 姿态序数;
    }

    // ==================== 采集 ====================

    /**
     * 从实体采集当前姿态
     *
     * @param 实体 录制期的真实实体
     * @return 本帧姿态语义
     */
    public static 姿态语义 采集(LivingEntity 实体) {
        return new 姿态语义(
                实体.isShiftKeyDown(),
                实体.isSprinting(),
                实体.getPose().ordinal()
        );
    }

    // ==================== 读取 ====================

    public boolean 是否潜行() {
        return 潜行;
    }

    public boolean 是否冲刺() {
        return 冲刺;
    }

    /**
     * 取姿态枚举
     *
     * @return 对应姿态；序号越界（旧数据/枚举变更）时退化为站立而非抛错
     */
    public Pose 获取姿态() {
        Pose[] 全部 = Pose.values();
        if (姿态序数 < 0 || 姿态序数 >= 全部.length) {
            return Pose.STANDING;
        }
        return 全部[姿态序数];
    }

    // ==================== 应用 ====================

    /**
     * 把本帧姿态写到载体上
     *
     * <p>写的是活体通用状态，故本体/AI分身/命运身共用这一处，无需按载体分支。</p>
     *
     * <p>姿态是<b>持续量</b>而非事件，故每帧对齐（而非边沿触发）：
     * 帧说蹲着就保持蹲着，中途丢一帧也不会卡在错误姿态上。</p>
     *
     * @param 载体 被帧数据驱动的活体
     */
    public void 应用到活体(LivingEntity 载体) {
        if (载体 == null) {
            return;
        }
        载体.setShiftKeyDown(潜行);
        载体.setSprinting(冲刺);
        载体.setPose(获取姿态());
    }

    // ==================== 网络序列化 ====================

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(潜行);
        buf.writeBoolean(冲刺);
        buf.writeVarInt(姿态序数);
    }

    public static 姿态语义 decode(FriendlyByteBuf buf) {
        return new 姿态语义(
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readVarInt()
        );
    }
}
