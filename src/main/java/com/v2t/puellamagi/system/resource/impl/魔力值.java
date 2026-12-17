// 文件路径: src/main/java/com/v2t/puellamagi/system/resource/impl/魔力值.java

package com.v2t.puellamagi.system.resource.impl;

import com.v2t.puellamagi.api.resource.I资源类型;
import com.v2t.puellamagi.core.config.通用资源配置;
import com.v2t.puellamagi.foundation.data.本地化工具;
import com.v2t.puellamagi.foundation.data.资源工具;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * 魔力值 —— 通用资源体系的第一个资源类型
 *
 * <h2>它不属于任何系列</h2>
 * 魔力值<b>不是</b>「某个魔法少女体系的专属资源」，而是一池放在那里、
 * 谁需要谁来取的通用数值。灵魂宝石系用污浊度、心之种系可能用别的，
 * 而任何体系的任何能力只要想按"消耗魔力"来设计，都可以直接申请使用它。
 *
 * <p>故本类<b>不查契约、不查系列、不查变身状态</b>——那些是调用方的判断，
 * 与"魔力值这池数是什么规则"无关。这与 {@code 污浊度管理器} 里到处判
 * {@code 是否灵魂宝石系玩家} 形成对照：那是体系专属资源的写法，本类是通用资源的写法。</p>
 *
 * <h2>为什么所有数值都读配置而不是写成常量</h2>
 * 上限、恢复速率、恢复延迟三者共同决定了"魔力是总量池还是功率上限"这一根本手感
 * （见 {@link 通用资源配置} 的说明），属于玩法作者要反复调的旋钮，
 * 不该由代码替其决定。本类因此只是"把配置翻译成接口形态"的薄适配层。
 *
 * <p>单例：资源类型是无状态的全局定义（规则），玩家各自的余额存在资源池里。</p>
 */
public class 魔力值 implements I资源类型 {

    /** 注册名。同时用于本地化键与 NBT/网络键，发布后不应更改。 */
    public static final String 注册名 = "mana";

    /** 资源ID：{@code puellamagi:mana}。 */
    public static final ResourceLocation ID = 资源工具.本mod(注册名);

    /** 全局唯一实例（规则无状态，无需多份）。 */
    public static final 魔力值 INSTANCE = new 魔力值();

    private 魔力值() {}

    // ==================== 基础信息 ====================

    @Override
    public ResourceLocation 获取ID() {
        return ID;
    }

    @Override
    public Component 获取名称() {
        return 本地化工具.翻译("resource.puellamagi." + 注册名);
    }

    // ==================== 上限 ====================

    /**
     * 当前直接返回配置上限。
     *
     * <p>接口是"按玩家求值"的形态，故将来要加"等级/装备/变身阶段加成"时，
     * 只改本方法即可，所有调用方（含按百分比计算的力场护盾）自动适配。</p>
     */
    @Override
    public float 求上限(Player player) {
        return 通用资源配置.获取魔力值上限();
    }

    @Override
    public float 获取初始比例() {
        return 通用资源配置.获取魔力值初始比例();
    }

    // ==================== 恢复 ====================

    @Override
    public float 获取每秒恢复量(Player player) {
        return 通用资源配置.获取魔力值每秒恢复();
    }

    @Override
    public int 获取恢复延迟tick(Player player) {
        return 通用资源配置.获取魔力值恢复延迟();
    }

    // ==================== 后门 ====================

    /**
     * 是否吃创造模式后门，交由配置决定而非写死 true。
     *
     * <p>调试资源曲线时需要在创造模式下仍然真实消耗，否则看不出数值配得合不合理。</p>
     */
    @Override
    public boolean 受创造后门影响() {
        return 通用资源配置.是否创造模式无限资源();
    }
}
