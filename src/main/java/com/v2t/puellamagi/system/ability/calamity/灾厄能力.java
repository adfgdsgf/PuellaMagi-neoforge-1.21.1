// 文件路径: src/main/java/com/v2t/puellamagi/system/calamity/灾厄能力.java

package com.v2t.puellamagi.system.ability.calamity;

import com.v2t.puellamagi.PuellaMagi;
import com.v2t.puellamagi.api.I能力;
import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.system.skill.技能注册表;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.foundation.data.本地化工具;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * 灾厄之理能力（neta JOJO "奇迹于你"）
 *
 * 核心机制：两层判定模型
 * - 第一层（长期身份）：目标被打上"灾厄标记"（嫌疑值/手动/幻象/领域多种来源）
 * - 第二层（即时开关）：被标记 且 距使用者足够近 才会触发灾厄发作，强度随距离平方衰减
 *
 * 架构说明：
 * - 灾厄的实际发作由全局的 灾厄调度器 驱动（基于全局标记表），
 *   不挂在本能力的 per-玩家 tick 上——因为标记表是跨玩家的全局数据
 * - 本能力只负责"能力的激活/失效生命周期"与"派生技能暴露"
 *
 * 派生技能：
 * - 灾厄标记技能（手动标记/取消目标）——步骤4加入
 * - 幻象标记技能（无视距离处刑）——后续可选加入
 */
public class 灾厄能力 implements I能力 {

    private static final ResourceLocation ID = 资源工具.本mod("calamity");

    private boolean 已激活 = false;

    // 派生技能缓存（按需创建一次）
    private List<I技能> 派生技能缓存 = null;

    // ==================== 基础信息 ====================

    @Override
    public ResourceLocation 获取ID() {
        return ID;
    }

    @Override
    public Component 获取名称() {
        return 本地化工具.能力名("calamity");
    }

    @Override
    public Component 获取描述() {
        return 本地化工具.提示("ability.calamity.desc");
    }

    // ==================== 生命周期 ====================

    @Override
    public void 激活时(Player player) {
        已激活 = true;
        PuellaMagi.LOGGER.info("灾厄之理能力激活 - 玩家: {}", player.getName().getString());
    }

    @Override
    public void 失效时(Player player) {
        已激活 = false;
        // 注意：解除变身时不清除标记，只"暂停发作"。
        // 暂停由 灾厄调度器 在发作前检查"来源使用者是否仍在变身中"实现，
        // 标记本身持续到目标死亡才移除（见设计文档 §⑦ 标记生命周期）。
        PuellaMagi.LOGGER.info("灾厄之理能力失效 - 玩家: {}", player.getName().getString());
    }

    @Override
    public void tick(Player player) {
        // 灾厄发作由全局 灾厄调度器 驱动，本能力 tick 无需处理
    }

    @Override
    public boolean 是否激活() {
        return 已激活;
    }

    // ==================== 派生技能 ====================

    @Override
    public List<I技能> 获取派生技能() {
        if (派生技能缓存 == null) {
            派生技能缓存 = new ArrayList<>();
            // 通过注册表按ID创建实例，避免 calamity 包直接依赖 skill.impl 实现类
            添加派生技能("calamity_mark");
            // 后续可选：添加派生技能("calamity_illusion"); // 幻象标记技能
        }
        return 派生技能缓存;
    }

    /**
     * 按技能注册名从注册表创建实例并加入派生列表（解耦，不直接引用技能实现类）
     */
    private void 添加派生技能(String 技能注册名) {
        技能注册表.创建实例(资源工具.本mod(技能注册名)).ifPresentOrElse(
                派生技能缓存::add,
                () -> PuellaMagi.LOGGER.warn("灾厄能力无法加载派生技能: {}", 技能注册名)
        );
    }

    // ==================== 数据持久化 ====================

    @Override
    public CompoundTag 保存数据() {
        // 灾厄标记数据存于全局世界数据，不随能力实例持久化
        return new CompoundTag();
    }

    @Override
    public void 加载数据(CompoundTag tag) {
        // 无能力专属数据需要加载
    }
}
