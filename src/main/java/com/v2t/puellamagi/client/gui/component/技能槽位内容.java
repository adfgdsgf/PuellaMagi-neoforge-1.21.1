// 文件路径: src/main/java/com/v2t/puellamagi/client/gui/component/技能槽位内容.java

package com.v2t.puellamagi.client.gui.component;

import com.v2t.puellamagi.foundation.client.ui.界面字体;
import com.v2t.puellamagi.foundation.client.ui.I槽位内容;
import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.system.skill.技能注册表;
import com.v2t.puellamagi.system.skill.技能条目;
import com.v2t.puellamagi.client.蓄力状态管理;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 技能的槽位内容实现
 */
public class 技能槽位内容 implements I槽位内容 {

    private final ResourceLocation 技能ID;

    // 缓存的技能实例
    @Nullable
    private I技能 缓存技能 = null;
    private boolean 已加载 = false;

    public 技能槽位内容(ResourceLocation skillId) {
        this.技能ID = skillId;
    }

    public I技能 获取技能() {
        if (!已加载) {
            缓存技能 = 技能条目.基础(Minecraft.getInstance().player,技能ID).flatMap(技能注册表::创建实例).orElse(null);
            已加载 = true;
        }
        return 缓存技能;
    }

    @Override
    public ResourceLocation 获取ID() {
        return 技能ID;
    }

    @Override
    public Component 获取名称() {
        I技能 skill = 获取技能();
        if (skill == null) return Component.literal(技能ID.getPath());
        var name = 技能条目.名称(Minecraft.getInstance().player,skill,技能ID);
        return name == null ? skill.获取名称() : Component.literal(name);
    }

    @Override
    @Nullable
    public ResourceLocation 获取图标() {
        I技能 skill = 获取技能();
        return skill != null ? skill.获取图标() : null;
    }

    @Override
    public void 绘制(GuiGraphics graphics, int x, int y, int size) {
        I技能 skill = 获取技能();

        var player = Minecraft.getInstance().player;
        boolean active = skill != null && player != null &&
                蓄力状态管理.技能是否开启(player, skill) && 技能条目.当前(player,skill,技能ID);
        String initial = skill == null || player == null ? "?" : 技能条目.简记(player,skill,技能ID);
        graphics.drawCenteredString(
                界面字体.获取(),
                initial,
                x + size / 2,
                y + (size - 8) / 2,
                active ? 0x79FBCD : 0xFFFFFF
        );
    }

    @Override
    public List<Component> 获取详情() {
        List<Component> details = new ArrayList<>();

        I技能 skill = 获取技能();
        if (skill == null) {
            details.add(Component.literal(技能ID.toString()));
            return details;
        }

        // 名称
        details.add(获取名称());
        if (skill instanceof com.v2t.puellamagi.api.可定制技能 方案 && 方案.基础跟随选用()
                && 技能ID.equals(skill.获取ID())) {
            var p = Minecraft.getInstance().player;
            var 名称 = 方案.变体(p).get(方案.当前变体(p));
            if (名称 != null) details.add(Component.literal(名称).withStyle(net.minecraft.ChatFormatting.AQUA));
        }

        int cd = skill.获取冷却时间();
        if (cd > 0) {
            details.add(Component.translatable("gui.puellamagi.skill.stats", skill.获取按键类型().name(),
                    String.format(java.util.Locale.ROOT, "%.1f", cd / 20f)).withStyle(net.minecraft.ChatFormatting.GRAY));
        }

        // 描述
        Component slot = com.v2t.puellamagi.client.keybind.技能键解析器.绑定(技能ID)
                .map(net.minecraft.client.KeyMapping::getTranslatedKeyMessage)
                .orElseGet(() -> Component.translatable("gui.puellamagi.slot_key"));
        var player = Minecraft.getInstance().player;
        Component desc = player!=null && skill instanceof com.v2t.puellamagi.api.可定制技能 作品
                ? 作品.变体描述(player,技能ID,slot) : skill.获取描述(slot);
        if (desc != null && !desc.getString().isEmpty()) {
            details.add(desc);
        }

        return details;
    }

    // ==================== 工具方法 ====================

    /**
     * 从技能ID创建槽位内容
     */
    public static 技能槽位内容 从ID创建(ResourceLocation skillId) {
        return new 技能槽位内容(skillId);
    }

    /**
     * 获取技能类型（用于类型判断）
     */
    @Nullable
    public I技能.按键类型 获取按键类型() {
        I技能 skill = 获取技能();
        return skill != null ? skill.获取按键类型() : null;
    }
}
