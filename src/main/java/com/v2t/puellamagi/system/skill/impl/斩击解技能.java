// 文件路径: src/main/java/com/v2t/puellamagi/system/skill/impl/斩击解技能.java

package com.v2t.puellamagi.system.skill.impl;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.system.skill.抽象基类技能;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * 解（远程斩击）技能
 *
 * 类型：引导式（按住）
 * - 按住技能键 → 甩动触发器激活 → 甩鼠标触发斩击
 * - 松开技能键 → 甩动触发器关闭 → 复位鼠标不会触发
 *
 * 重要：甩动触发器的激活/关闭不在这里控制
 * 因为技能管理器在服务端运行，而甩动触发器在客户端
 * 甩动触发器的激活由客户端事件直接控制（监听技能按键按住/松开状态）
 *
 * 本技能在服务端只做：
 * 1. 标记开启/关闭状态（通过全局Set）
 * 2. 提供技能基础信息
 *
 * 原型阶段：无冷却、无消耗
 */
public class 斩击解技能 extends 抽象基类技能 {

    /**
     * 服务端开启状态记录
     * key = 玩家UUID的hashCode
     * 技能管理器每次创建新实例，所以状态必须是static的
     */
    private static final java.util.Set<java.util.UUID> 开启的玩家 = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 技能注册名，供客户端事件用来识别 */
    public static final String 注册名 = "slash_kai";

    public 斩击解技能() {
        super(注册名);
    }

    // ==================== 基础属性 ====================

    @Override
    public 按键类型 获取按键类型() {
        return 按键类型.引导;
    }

    @Override
    public int 获取冷却时间() {
        return 0;
    }

    @Override
    public boolean 可以使用(Player player) {
        return true;
    }

    // ==================== 切换状态 ====================

    /**
     * 查询服务端全局状态
     */
    @Override
    public boolean 是否开启(Player player) {
        return 开启的玩家.contains(player.getUUID());
    }

    @Override
    public void 开启时(Player player, Level level) {
        开启的玩家.add(player.getUUID());
        PuellaMagi.LOGGER.debug("解（斩击）开启 - 玩家: {}", player.getName().getString());
    }

    @Override
    public void 关闭时(Player player, Level level) {
        开启的玩家.remove(player.getUUID());
        PuellaMagi.LOGGER.debug("解（斩击）关闭 - 玩家: {}", player.getName().getString());
    }

    /**
     * 玩家下线时清理状态
     */
    public static void 玩家下线(java.util.UUID uuid) {
        开启的玩家.remove(uuid);
    }

    /**
     * 检查某玩家是否开启了解
     */
    public static boolean 是否已开启(java.util.UUID uuid) {
        return 开启的玩家.contains(uuid);
    }

    // ==================== 不使用的方法 ====================

    @Override
    public void 执行(Player player, Level level) {
        // 切换类技能不使用执行()
    }
}
