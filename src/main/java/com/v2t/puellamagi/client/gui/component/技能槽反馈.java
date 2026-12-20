package com.v2t.puellamagi.client.gui.component;

import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.client.heartseed.flow.临场塑造;
import com.v2t.puellamagi.client.技能条目状态;
import com.v2t.puellamagi.system.heartseed.魔力技能;
import com.v2t.puellamagi.system.skill.技能条目;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import java.util.Map;
import java.util.function.BooleanSupplier;

/** 同一条目在技能栏与面板用同一份简记和强调色。只决定显示，不改变技能会话。 */
public record 技能槽反馈(String 简记,boolean 点亮,技能条目状态 状态) {
    private static final Map<ResourceLocation,BooleanSupplier> 目标提示=Map.of(
            魔力技能.INSTANCE.获取ID(),()->临场塑造.选中()!=null);

    public static 技能槽反馈 读取(Player 玩家,I技能 技能,ResourceLocation 条目) {
        if(玩家==null || 技能==null) return new 技能槽反馈("?",false,技能条目状态.空);
        var 选中=目标提示.get(条目);
        var 状态=技能条目状态.读取(玩家,技能,条目);
        boolean 亮=选中!=null ? 选中.getAsBoolean() : 状态.开启();
        return new 技能槽反馈(技能条目.简记(玩家,技能,条目),亮,状态);
    }

    public int 字色() {return 点亮?0xFF86E5FF:0xFFFFFFFF;}
}
