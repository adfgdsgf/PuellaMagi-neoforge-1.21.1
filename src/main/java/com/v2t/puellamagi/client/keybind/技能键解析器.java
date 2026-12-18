package com.v2t.puellamagi.client.keybind;

import com.v2t.puellamagi.system.skill.技能管理器;
import net.minecraft.resources.ResourceLocation;
import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.system.skill.技能注册表;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.Optional;

/**
 * 技能键解析器 — 「一个物理键当前绑着哪个技能」的<b>唯一查询处</b>
 *
 * <p>纯查询、无判断、无副作用。回答"是哪个技能"，不回答"这个技能怎样"——
 * 后者归各判定类（{@link 技能按键授权} 问能不能用、{@link 技能剧本归属} 问是否入剧本）。</p>
 *
 * <p><b>为什么单独抽出来</b>：多个判定都需要同一条查找链
 * （物理键 → 技能槽位下标 → 当前预设的该槽位 → 技能ID → 技能实例）。
 * 这条链一旦复制两份，改按键槽位机制时就会漏改一处。</p>
 *
 * <p><b>改键自动跟随</b>：用 {@link KeyMapping#matches} 实时比对当前绑定，
 * 不缓存键码，玩家在设置里改键立即生效。</p>
 */
@OnlyIn(Dist.CLIENT)
public final class 技能键解析器 {

    private 技能键解析器() {}

    /**
     * 解析一个物理键绑定的技能
     *
     * @param key      GLFW 按键码
     * @param scanCode GLFW 扫描码
     * @return 该键对应槽位当前配置的技能；无绑定 / 槽位空 / 无技能能力时为空
     */
    public static Optional<I技能> 解析(int key, int scanCode) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return Optional.empty();
        }

        for (int i = 0; i < 按键绑定.技能键.length; i++) {
            KeyMapping 技能键 = 按键绑定.技能键[i];

            if (!技能键.matches(key, scanCode)) {
                continue;
            }

            var skill = 技能管理器.槽位技能(mc.player,i);
            if (skill.isPresent()) return skill.flatMap(id -> com.v2t.puellamagi.system.skill.技能条目.基础(mc.player,id)).flatMap(技能注册表::创建实例);
        }
        return Optional.empty();
    }

    public static Optional<KeyMapping> 绑定(ResourceLocation id) {
        var player = Minecraft.getInstance().player;
        if (player == null) return Optional.empty();
        for (int i = 0; i < 按键绑定.技能键.length; i++)
            if (技能管理器.槽位技能(player,i).filter(id::equals).isPresent()) return Optional.of(按键绑定.技能键[i]);
        return Optional.empty();
    }
}
