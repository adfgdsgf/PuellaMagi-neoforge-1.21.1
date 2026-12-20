package com.v2t.puellamagi.client.gui.component;

import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.client.heartseed.flow.临场塑造;
import com.v2t.puellamagi.client.技能条目状态;
import com.v2t.puellamagi.system.heartseed.临场技能;
import com.v2t.puellamagi.system.heartseed.flow.魔力作用;
import com.v2t.puellamagi.system.skill.技能条目;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;


/** 同一条目在技能栏与面板用同一份简记和强调色。只决定显示，不改变技能会话。 */
public record 技能槽反馈(String 简记,boolean 点亮,技能条目状态 状态) {

    public static 技能槽反馈 读取(Player 玩家,I技能 技能,ResourceLocation 条目) {
        if(玩家==null || 技能==null) return new 技能槽反馈("?",false,技能条目状态.空);
        var 工具=临场技能.解析(条目).orElse(null);
        var 选中=临场塑造.选中();
        var 状态=技能条目状态.读取(玩家,技能,条目);
        boolean 亮=工具==null?状态.开启():选中!=null && (工具==魔力作用.种类.阻隔 || 选中.项().作用().有(工具));
        return new 技能槽反馈(技能条目.简记(玩家,技能,条目),亮,状态);
    }

    public int 字色() {return 点亮?0xFF86E5FF:0xFFFFFFFF;}
}
