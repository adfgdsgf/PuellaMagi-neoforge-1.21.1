// 文件路径: src/main/java/com/v2t/puellamagi/system/resource/资源数据.java

package com.v2t.puellamagi.system.resource;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

/**
 * 资源数据 —— <b>单一种</b>资源在<b>单个玩家</b>身上的余额（纯 POJO）
 *
 * <h2>为什么要三个量而不是两个</h2>
 * 常规资源只需"当前值 / 上限"两个量。本类多出第三个 {@link #预留额度}，是为了支撑
 * "出力档位"这类<b>暂时冻结上限</b>的机制：
 * <pre>有效上限 = 基础上限 − 预留额度</pre>
 *
 * <p>为什么不能直接改基础上限来实现冻结：一旦冻结期间发生成长/装备变动（基础上限本身变了），
 * 就再也分不清"当前上限"与"当初冻结了多少"，释放时会把玩家的真实上限一起改错。
 * 三个量彼此独立，任何一个变化都不污染另外两个。</p>
 *
 * <h2>防白嫖的核心不变式（在本类内保证，调用方无需小心）</h2>
 * <ul>
 *     <li><b>降低预留只抬上限，绝不增加当前值</b>。见 {@link #设置预留额度}。
 *         否则"低魔力时开高出力 → 立刻降档"就等于凭空回蓝。</li>
 *     <li><b>当前值恒不超过有效上限</b>。任何一个量变化后都立即重新夹紧。</li>
 * </ul>
 *
 * <h2>上次消耗时刻</h2>
 * 只由"消耗"更新，<b>恢复与预留变动都不更新它</b>。因为它的唯一用途是回答
 * "玩家停手多久了"——若恢复也刷新它，恢复延迟就永远无法满足（自我循环）。
 *
 * <p>不含任何 Minecraft 世界引用，可安全序列化、双端复用同一结构。</p>
 */
public class 资源数据 {

    // ==================== NBT 键 ====================

    private static final String KEY_当前值 = "Current";
    private static final String KEY_基础上限 = "BaseMax";
    private static final String KEY_预留额度 = "Reserved";
    private static final String KEY_上次消耗时刻 = "LastSpendTime";

    // ==================== 字段 ====================

    /** 当前可用量，恒被夹在 [0, 有效上限]。 */
    private float 当前值 = 0f;

    /** 这种资源本来能存多少（不含预留扣减）。 */
    private float 基础上限 = 100f;

    /** 被暂时冻结的上限额度（出力档位等机制使用）。 */
    private float 预留额度 = 0f;

    /** 上一次消耗的游戏时刻；从未消耗过为 {@link Long#MIN_VALUE}。 */
    private long 上次消耗时刻 = Long.MIN_VALUE;

    // ==================== 构造 ====================

    public 资源数据() {}

    /**
     * 按初始上限与初始比例创建。
     *
     * @param 初始上限 基础上限
     * @param 初始比例 当前值占上限的比例 0~1（魔力值这类通常为 1=满，怒气这类为 0=空）
     */
    public 资源数据(float 初始上限, float 初始比例) {
        this.基础上限 = Math.max(0f, 初始上限);
        this.当前值 = Mth.clamp(this.基础上限 * Mth.clamp(初始比例, 0f, 1f), 0f, this.基础上限);
    }

    // ==================== 读取 ====================

    public float 获取当前值() {
        return 当前值;
    }

    public float 获取基础上限() {
        return 基础上限;
    }

    public float 获取预留额度() {
        return 预留额度;
    }

    /** 有效上限 = 基础上限 − 预留额度（下限夹到 0）。 */
    public float 获取有效上限() {
        return Math.max(0f, 基础上限 - 预留额度);
    }

    /** 当前值占<b>有效</b>上限的比例；有效上限为 0 时返回 0。 */
    public float 获取百分比() {
        float 有效 = 获取有效上限();
        if (有效 <= 0f) {
            return 0f;
        }
        return Mth.clamp(当前值 / 有效, 0f, 1f);
    }

    public long 获取上次消耗时刻() {
        return 上次消耗时刻;
    }

    /** 当前值是否已达有效上限（满）。 */
    public boolean 是否已满() {
        return 当前值 >= 获取有效上限();
    }

    /** 当前值是否为 0（耗尽）。 */
    public boolean 是否为空() {
        return 当前值 <= 0f;
    }

    // ==================== 写入 ====================

    /** 设置当前值（自动夹到 [0, 有效上限]）。 */
    public void 设置当前值(float 值) {
        当前值 = Mth.clamp(值, 0f, 获取有效上限());
    }

    /**
     * 设置基础上限（成长/装备变动时调用）。
     *
     * <p>当前值若超出新的有效上限会被夹回；不会因上限提高而自动补满
     * （提高上限不等于赠送资源）。</p>
     */
    public void 设置基础上限(float 值) {
        基础上限 = Math.max(0f, 值);
        重新夹紧();
    }

    /**
     * 设置预留额度（自动夹到 [0, 基础上限]）。
     *
     * <p><b>提高预留</b>（冻结更多）：有效上限下降，当前值超出部分被<b>削掉</b>——
     * 这正是"开高出力立刻占用魔力上限"的表现。</p>
     *
     * <p><b>降低预留</b>（释放冻结）：只抬高有效上限，<b>当前值原封不动</b>。
     * 这是防白嫖的关键：若把释放出的额度加进当前值，玩家就能靠反复
     * "升档→降档"凭空获得资源。真正的"未用完部分返还"由
     * {@code 资源管理器} 在预留时机上处理（预留本身不扣当前值，
     * 只是压低上限），而非在这里凭空加值。</p>
     */
    public void 设置预留额度(float 值) {
        预留额度 = Mth.clamp(值, 0f, 基础上限);
        重新夹紧();
    }

    /**
     * 增加当前值（恢复/道具补充）。不更新"上次消耗时刻"。
     *
     * @param 量 增加量（非正数直接忽略）
     * @return 实际增加的量（受上限限制，可能小于请求量）
     */
    public float 增加(float 量) {
        if (量 <= 0f) {
            return 0f;
        }
        float 旧值 = 当前值;
        设置当前值(当前值 + 量);
        return 当前值 - 旧值;
    }

    /**
     * 扣减当前值。<b>不</b>在此更新消耗时刻——时刻由
     * {@code 资源管理器} 在确认"这是一次真实消耗"后显式标记，
     * 避免内部整理性质的扣减（如夹紧）被误判成玩家消耗。
     *
     * @param 量 扣减量（非正数直接忽略）
     * @return 实际扣减的量（余额不足时小于请求量）
     */
    public float 扣减(float 量) {
        if (量 <= 0f) {
            return 0f;
        }
        float 实际 = Math.min(量, 当前值);
        当前值 -= 实际;
        return 实际;
    }

    /** 记录消耗时刻（供恢复延迟计时）。 */
    public void 标记消耗时刻(long 游戏时刻) {
        上次消耗时刻 = 游戏时刻;
    }

    /**
     * 清除消耗记录（视为"从未消耗过"）。
     *
     * <p>用途：跨存档/换服后 gameTime 基准完全不同，旧时刻会让"停手多久"算出荒谬结果
     * （可能是几百万 tick，也可能因新世界 gameTime 更小而算出负数 → 恢复延迟永不满足）。
     * 故加载时若判定时刻不可信，直接清成"从未消耗"，让恢复立即可用。</p>
     */
    public void 清除消耗记录() {
        上次消耗时刻 = Long.MIN_VALUE;
    }

    /**
     * 重置为"满额且无预留"的初始状态。
     *
     * @param 上限 重置后的基础上限
     * @param 比例 重置后当前值占上限的比例
     */
    public void 重置(float 上限, float 比例) {
        基础上限 = Math.max(0f, 上限);
        预留额度 = 0f;
        当前值 = Mth.clamp(基础上限 * Mth.clamp(比例, 0f, 1f), 0f, 基础上限);
        上次消耗时刻 = Long.MIN_VALUE;
    }

    /** 任一量变化后重新保证"当前值 ≤ 有效上限"。 */
    private void 重新夹紧() {
        当前值 = Mth.clamp(当前值, 0f, 获取有效上限());
    }

    // ==================== 序列化 ====================

    public CompoundTag 写入NBT() {
        CompoundTag tag = new CompoundTag();
        tag.putFloat(KEY_当前值, 当前值);
        tag.putFloat(KEY_基础上限, 基础上限);
        tag.putFloat(KEY_预留额度, 预留额度);
        tag.putLong(KEY_上次消耗时刻, 上次消耗时刻);
        return tag;
    }

    public void 从NBT读取(CompoundTag tag) {
        if (tag == null) {
            return;
        }
        基础上限 = Math.max(0f, tag.getFloat(KEY_基础上限));
        预留额度 = Mth.clamp(tag.getFloat(KEY_预留额度), 0f, 基础上限);
        当前值 = Mth.clamp(tag.getFloat(KEY_当前值), 0f, 获取有效上限());
        上次消耗时刻 = tag.contains(KEY_上次消耗时刻)
                ? tag.getLong(KEY_上次消耗时刻)
                : Long.MIN_VALUE;
    }

    /** 复制另一份数据（玩家克隆/重生时用）。 */
    public void 复制自(资源数据 其他) {
        if (其他 == null) {
            return;
        }
        this.当前值 = 其他.当前值;
        this.基础上限 = 其他.基础上限;
        this.预留额度 = 其他.预留额度;
        this.上次消耗时刻 = 其他.上次消耗时刻;
    }
}
