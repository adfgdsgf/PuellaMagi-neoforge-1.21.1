// 文件路径: src/main/java/com/v2t/puellamagi/system/resource/impl/污浊度资源.java

package com.v2t.puellamagi.system.resource.impl;

import com.v2t.puellamagi.system.resource.资源管理器;
import com.v2t.puellamagi.api.resource.I资源类型;
import com.v2t.puellamagi.api.resource.资源极性;
import com.v2t.puellamagi.foundation.data.本地化工具;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * 污浊度 —— 通用资源体系里的<b>逆向</b>资源（灵魂宝石系专属）
 *
 * <h2>为什么它能放进通用资源体系</h2>
 * 污浊度与魔力值在<b>存储层面</b>是同一种东西：一个有上限的数值、会因行动变化、会随时间回落。
 * 区别只在<b>方向</b>——魔力从满往空花，污浊从空往满攒。既然方向已被
 * {@link 资源极性} 表达成底座的一等概念，污浊度就不再需要自己的 Capability、
 * 自己的同步包、自己的客户端缓存，而是复用同一套基础设施。
 *
 * <h2>上限固定 100 的含义</h2>
 * 用户明确指出："污浊度比起常规资源，它是按百分比算的，所以有 100% 这一说"。
 * 这正是逆向资源的本质：它的上限就是<b>天花板</b>（魔女化临界），而不像魔力值的上限是"钱包容量"。
 * 故上限取 100 并非随意的量纲选择，而是让"当前值"直接读作百分数——
 * 配置里的"空血增加 5 点""悲叹之种减少 50 点"因此都能按直觉理解为 5% 与 50%。
 *
 * <p>上限之所以不做成配置项：它是<b>百分制的定义</b>而非可调平衡参数。
 * 若允许改成 200，则所有既有配置项（空血增加、悲叹之种减少）的语义会全部漂移，
 * 而那些才是真正该调的旋钮。</p>
 *
 * <h2>为什么这里不写自然恢复</h2>
 * 污浊度的自然回落有一堆<b>灵魂宝石系列专属的前置条件</b>：持续技能进行中不恢复、
 * 距离效果异常时暂停恢复、睡眠时大幅恢复。这些是系列的<b>玩法规则</b>，不是"这池数的固有性质"，
 * 故不能塞进本类的 {@code 获取每秒恢复量}——底座的通用 tick 不认识"悲叹之种"或"假死"。
 *
 * <p>因此本类<b>声明为不自然恢复</b>（返回 0），把恢复完全交还给
 * {@code 污浊度管理器.自然恢复Tick}，由它在判完全部系列条件后显式调资源 API 扣减。
 * 这条界线是整合能"变干净"而非"把业务塞进底座"的关键。</p>
 *
 * 创造模式遵循通用资源配置的无限资源开关，逆向资源不另设例外。
 */
public class 污浊度资源 implements I资源类型 {

    /** 注册名。同时用于本地化键与 NBT/网络键，发布后不应更改。 */
    public static final String 注册名 = "corruption";

    /** 资源ID：{@code puellamagi:corruption}。 */
    public static final ResourceLocation ID = 资源工具.本mod(注册名);

    /**
     * 上限固定 100，使"当前值"可直接读作百分数（见类注释）。
     */
    public static final float 上限 = 100f;

    /** 全局唯一实例（规则无状态，玩家各自的余额存在资源池里）。 */
    public static final 污浊度资源 INSTANCE = new 污浊度资源();

    public static float 当前百分比(Player player) {
        return 资源管理器.获取百分比(player, ID);
    }

    private 污浊度资源() {}

    // ==================== 基础信息 ====================

    @Override
    public ResourceLocation 获取ID() {
        return ID;
    }

    @Override
    public Component 获取名称() {
        return 本地化工具.翻译("resource.puellamagi." + 注册名);
    }

    // ==================== 极性 ====================

    /**
     * 逆向：0 = 纯净（最佳状态），上限 = 完全污浊（魔女化边缘）。
     *
     * <p>底座据此把"消耗"解释为朝上限累积、"恢复"解释为朝 0 回落，
     * 于是 {@code 尝试消耗} 的失败条件自动变成"会突破天花板"而非"余额不足"。</p>
     */
    @Override
    public 资源极性 获取极性() {
        return 资源极性.逆向;
    }

    // ==================== 上限与初始值 ====================

    @Override
    public float 求上限(Player player) {
        return 上限;
    }

    /**
     * 初始比例 0：契约成立时污浊度为 0（纯净），之后靠行动累积。
     *
     * <p>与魔力值的初始比例 1（满魔上线）正好相反，这也是极性的直观体现。</p>
     */
    @Override
    public float 获取初始比例() {
        return 0f;
    }

    // ==================== 恢复 ====================

    /**
     * 返回 0：污浊度<b>不由底座自然恢复</b>。
     *
     * <p>恢复由 {@code 污浊度管理器.自然恢复Tick} 在判完系列专属条件
     * （持续技能中 / 距离效果暂停 / 是否本系玩家）后显式执行。
     * 详见类注释"为什么这里不写自然恢复"。</p>
     */
    @Override
    public float 获取每秒恢复量(Player player) {
        return 0f;
    }

    /**
     * 恢复延迟对本资源无意义（底座不驱动其恢复），返回 0。
     */
    @Override
    public int 获取恢复延迟tick(Player player) {
        return 0;
    }

    // ==================== 后门 ====================

    /**
     * 与其他资源统一遵守创造模式无限资源设置。
     */
    @Override
    public boolean 受创造后门影响() {
        return true;
    }
}
