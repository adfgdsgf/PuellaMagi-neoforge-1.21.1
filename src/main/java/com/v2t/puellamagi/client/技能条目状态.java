package com.v2t.puellamagi.client;

import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.system.ability.玩家能力;
import com.v2t.puellamagi.system.skill.技能条目;
import com.v2t.puellamagi.system.skill.技能能力.冷却条目;
import com.v2t.puellamagi.system.skill.技能注册表;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import java.util.Optional;

/** 开启状态属于当前条目，冷却属于其基础技能。输入、技能栏和面板都读服务端同步值。 */
public record 技能条目状态(boolean 开启,冷却条目 冷却) {
    public static final 技能条目状态 空=new 技能条目状态(false,冷却条目.就绪);

    public static Optional<I技能> 解析(Player 人,ResourceLocation 条目) {
        return 技能条目.基础(人,条目).flatMap(技能注册表::创建实例);
    }

    public static boolean 技能开启(Player 人,I技能 技能) {
        return 技能.支持开关状态() && 客户端技能开启缓存.是否开启(人.getUUID(),技能.获取ID());
    }

    public static boolean 条目开启(Player 人,I技能 技能,ResourceLocation 条目) {
        return 技能开启(人,技能) && 技能条目.当前(人,技能,条目);
    }

    public static 技能条目状态 读取(Player 人,I技能 技能,ResourceLocation 条目) {
        if(人==null || 技能==null) return 空;
        boolean 开启=条目开启(人,技能,条目);
        var 能力=玩家能力.获取技能能力(人).orElse(null);
        var 冷却=能力==null || 玩家能力.应该跳过限制(人)?冷却条目.就绪:能力.获取冷却(技能.获取ID());
        return new 技能条目状态(开启,冷却);
    }

    public boolean 等待开启() {return !开启 && 冷却.剩余()>0;}
}
