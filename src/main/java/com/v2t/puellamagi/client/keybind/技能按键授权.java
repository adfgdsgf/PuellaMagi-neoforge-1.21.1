package com.v2t.puellamagi.client.keybind;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 技能按键授权 — 回放期"某个物理键上是否绑着一个当下可用的技能"
 *
 * <p><b>三根正交的线，各答一个问题</b>（不可混为一谈，混了必生补丁）：
 * <ul>
 *   <li>{@link com.v2t.puellamagi.system.replay.input.输入归属判定器}：
 *       这个键是角色行为(戏内)还是玩家操作软件(戏外)。</li>
 *   <li>{@link 技能剧本归属}：戏内的键里，这个动作<b>属不属于剧本</b>
 *       （作用于世界=属于；作用于回放机制本身如预知/时删=不属于）。</li>
 *   <li>本类：属于剧本的键里，<b>能力层是否额外授权放行</b>——
 *       技能自己说"我现在可以用"就放行。</li>
 * </ul></p>
 *
 * <p><b>放行权归技能自己</b>：本类不判断"是哪个技能"，只调 {@code 技能.可以使用()} 取返回值
 * （禁止硬编码原则）。故：改键自动跟随、新技能自动兼容（只要它说可用就放行）。</p>
 *
 * <p>「物理键 → 技能」的查找链归 {@link 技能键解析器}（唯一查询处），本类只做判定。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class 技能按键授权 {

    private 技能按键授权() {}

    /**
     * 这个物理键上是否绑着一个"当下可用"的技能
     *
     * @param key      GLFW 按键码
     * @param scanCode GLFW 扫描码
     * @return true=能力层授权放行此键；false=无绑定/技能不可用
     */
    public static boolean 是否有可用技能绑定(int key, int scanCode) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return false;
        }

        // 放行权交给技能本人，本类不替它做判断
        return 技能键解析器.解析(key, scanCode)
                .map(技能 -> 技能.可以使用(mc.player))
                .orElse(false);
    }
}
