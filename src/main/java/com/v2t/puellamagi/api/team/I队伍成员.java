// 文件路径: src/main/java/com/v2t/puellamagi/api/team/I队伍成员.java

package com.v2t.puellamagi.api.team;

import java.util.UUID;

/**
 * 队伍成员接口
 *
 * 定义成员的基本信息（UUID、加入时间、职位）。
 *
 * 注意：个人配置（友伤/觉醒等）已迁出队伍系统，改由"玩家个人设置"Capability 承载
 * （与队伍解耦，独狼也有），不再属于队伍成员接口。
 */
public interface I队伍成员 {

    /**
     * 获取玩家UUID
     */
    UUID 获取UUID();

    /**
     * 获取加入时间（游戏tick）
     */
    long 获取加入时间();

    /**
     * 获取职位ID字符串
     * 用于外部系统查询，不依赖具体枚举类型
     */
    String 获取职位ID();
}
