// 文件路径: src/main/java/com/v2t/puellamagi/system/team/队伍成员数据.java

package com.v2t.puellamagi.system.team;

import com.v2t.puellamagi.api.team.I队伍成员;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/**
 * 队伍成员数据
 *
 * 存储单个成员的信息：UUID、加入时间、职位。
 *
 * 注意：个人配置（友伤/觉醒/HUD显示等）已迁出队伍系统，改由"玩家个人设置"Capability
 * 承载（与队伍解耦，独狼也有），本类不再持有配置。旧存档里残留的 "config" 子标签
 * 在 {@link #从NBT读取} 中被忽略，不影响读档。
 */
public class 队伍成员数据 implements I队伍成员 {

    private final UUID 玩家UUID;
    private final long 加入时间;
    private 队伍职位 职位;

    /**
     * 创建新成员（默认队员职位）
     */
    public 队伍成员数据(UUID playerUUID, long joinTime) {
        this(playerUUID, joinTime, 队伍职位.队员);
    }

    /**
     * 创建新成员（指定职位）
     */
    public 队伍成员数据(UUID playerUUID, long joinTime, 队伍职位 role) {
        this.玩家UUID = playerUUID;
        this.加入时间 = joinTime;
        this.职位 = role;
    }

    // ==================== 接口实现 ====================

    @Override
    public UUID 获取UUID() {
        return 玩家UUID;
    }

    @Override
    public long 获取加入时间() {
        return 加入时间;
    }

    @Override
    public String 获取职位ID() {
        return 职位.获取ID();
    }

    // ==================== 职位 ====================

    public 队伍职位 获取职位() {
        return 职位;
    }

    public void 设置职位(队伍职位 role) {
        this.职位 = role;
    }

    /**
     * 判断该成员是否拥有指定权限
     * 直接委托给职位判断
     */
    public boolean 有权限(队伍权限 permission) {
        return 职位.有权限(permission);
    }

    // ==================== NBT序列化 ====================

    public CompoundTag 写入NBT() {
        CompoundTag tag = new CompoundTag();
        tag.putUUID("uuid", 玩家UUID);
        tag.putLong("joinTime", 加入时间);
        tag.putString("role", 职位.获取ID());
        return tag;
    }

    public static 队伍成员数据 从NBT读取(CompoundTag tag) {
        UUID uuid = tag.getUUID("uuid");
        long joinTime = tag.getLong("joinTime");

        队伍职位 role = 队伍职位.队员;
        if (tag.contains("role")) {
            role = 队伍职位.从ID获取(tag.getString("role"));
        }
        // 旧档可能存在 "config" 子标签（个人配置已迁出），此处忽略，不影响读档。

        return new 队伍成员数据(uuid, joinTime, role);
    }

    // ==================== 网络包序列化 ====================

    public void 写入Buffer(FriendlyByteBuf buf) {
        buf.writeUUID(玩家UUID);
        buf.writeLong(加入时间);
        buf.writeUtf(职位.获取ID());
    }

    public static 队伍成员数据 从Buffer读取(FriendlyByteBuf buf) {
        UUID uuid = buf.readUUID();
        long joinTime = buf.readLong();
        队伍职位 role = 队伍职位.从ID获取(buf.readUtf());
        return new 队伍成员数据(uuid, joinTime, role);
    }
}
