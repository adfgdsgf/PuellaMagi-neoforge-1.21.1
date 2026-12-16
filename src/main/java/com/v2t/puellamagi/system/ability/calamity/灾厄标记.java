// 文件路径: src/main/java/com/v2t/puellamagi/system/calamity/灾厄标记.java

package com.v2t.puellamagi.system.ability.calamity;

import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/**
 * 单条灾厄标记
 *
 * 极简数据：标记只记"谁被谁盯上"，不携带强度/等级。
 * 强度完全由"目标到来源使用者的实时距离"决定（见 灾厄强度计算），标记本身不存。
 *
 * 一个目标可被多个使用者标记，每个来源对应一条独立的本类实例
 * （存储结构见 灾厄标记世界数据：目标UUID → {来源UUID → 灾厄标记}）。
 */
public class 灾厄标记 {

    // ==================== NBT 键名 ====================

    private static final String KEY_来源 = "Source";
    private static final String KEY_无视距离 = "IgnoreDistance";
    private static final String KEY_已躲过首次 = "DodgedFirst";
    private static final String KEY_开始时间 = "StartTime";
    private static final String KEY_上次发作 = "LastTrigger";

    // ==================== 字段 ====================

    /** 标记来源使用者的 UUID；灾厄强度按"目标→此人"的距离计算 */
    private final UUID 来源使用者UUID;

    /** 是否无视距离（幻象打的标记为 true，无视距离强制发作） */
    private final boolean 无视距离;

    /** 是否已躲过首次灾厄（转移机制用，本期暂不消费，仅预留） */
    private boolean 已躲过首次 = false;

    /** 标记建立时的 gameTime */
    private long 标记开始时间;

    /** 上次灾厄发作的 gameTime（控制发作间隔） */
    private long 上次发作时间;

    // ==================== 构造 ====================

    public 灾厄标记(UUID 来源使用者UUID, boolean 无视距离, long 当前gameTime) {
        this.来源使用者UUID = 来源使用者UUID;
        this.无视距离 = 无视距离;
        this.标记开始时间 = 当前gameTime;
        this.上次发作时间 = 当前gameTime;
    }

    // ==================== Getter / Setter ====================

    public UUID 获取来源使用者UUID() {
        return 来源使用者UUID;
    }

    public boolean 是否无视距离() {
        return 无视距离;
    }

    public boolean 是否已躲过首次() {
        return 已躲过首次;
    }

    public void 设置已躲过首次(boolean value) {
        this.已躲过首次 = value;
    }

    public long 获取标记开始时间() {
        return 标记开始时间;
    }

    public long 获取上次发作时间() {
        return 上次发作时间;
    }

    public void 设置上次发作时间(long gameTime) {
        this.上次发作时间 = gameTime;
    }

    // ==================== NBT 序列化 ====================

    public CompoundTag 写入NBT() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID(KEY_来源, 来源使用者UUID);
        tag.putBoolean(KEY_无视距离, 无视距离);
        tag.putBoolean(KEY_已躲过首次, 已躲过首次);
        tag.putLong(KEY_开始时间, 标记开始时间);
        tag.putLong(KEY_上次发作, 上次发作时间);
        return tag;
    }

    /**
     * 从 NBT 还原一条标记
     */
    public static 灾厄标记 从NBT读取(CompoundTag tag) {
        UUID 来源 = tag.getUUID(KEY_来源);
        boolean 无视 = tag.getBoolean(KEY_无视距离);
        long 开始 = tag.getLong(KEY_开始时间);

        灾厄标记 标记 = new 灾厄标记(来源, 无视, 开始);
        标记.已躲过首次 = tag.getBoolean(KEY_已躲过首次);
        标记.上次发作时间 = tag.getLong(KEY_上次发作);
        return 标记;
    }
}
