package com.v2t.puellamagi.system.heartseed;

import com.v2t.puellamagi.api.I技能;
import com.v2t.puellamagi.foundation.data.资源工具;
import com.v2t.puellamagi.system.heartseed.flow.魔力作用.种类;
import com.v2t.puellamagi.system.heartseed.flow.塑造过程;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import java.util.Optional;

/** 槽位提供操作意图。世界里产生的魔力仍由同一份魔力会话持有。 */
public enum 临场技能 implements I技能 {
    施力("mana_force",种类.施力),阻滞("mana_drag",种类.阻滞),
    约束("mana_constraint",种类.约束),感应("mana_sensor",种类.感应);

    private final ResourceLocation id;
    private final 种类 作用;
    临场技能(String 路径,种类 作用) {
        id=资源工具.本mod(路径);
        this.作用=作用;
    }

    public static Optional<种类> 解析(ResourceLocation id) {
        if(魔力技能.INSTANCE.获取ID().equals(id)) return Optional.of(种类.阻隔);
        for(var 技能:values()) if(技能.id.equals(id)) return Optional.of(技能.作用);
        return Optional.empty();
    }
    @Override public ResourceLocation 获取ID() {return id;}
    @Override public ResourceLocation 获取图标() {return 魔力技能.INSTANCE.获取图标();}
    @Override public Component 获取名称() {return Component.translatable(id.toLanguageKey("skill"));}
    static Component 操作说明(ResourceLocation 技能,String 选取操作) {
        var 修饰键=Component.keybind(com.v2t.puellamagi.常量.技能修饰键标识);
        return Component.translatable(技能.toLanguageKey("skill")+".desc").append("\n")
                .append(Component.translatable("mana_flow.controls",修饰键)).append("\n")
                .append(Component.translatable(选取操作,修饰键));
    }

    @Override public Component 获取描述() {return 操作说明(id,"mana_flow.effect");}
    @Override public int 获取冷却时间() {return 0;}
    @Override public 按键类型 获取按键类型() {return 按键类型.瞬发;}
    @Override public boolean 支持修饰键() {return true;}
    @Override public boolean 支持面板修饰() {return false;}
    @Override public boolean 可以使用(Player 人) {return 魔力技能.INSTANCE.可以使用(人);}
    @Override public void 执行(Player 人,Level 世界) {
        if(人 instanceof ServerPlayer p) 塑造过程.点按(p,id,false);
    }
    @Override public void 修饰键按下时(Player 人,Level 世界) {
        if(人 instanceof ServerPlayer p) 塑造过程.点按(p,id,true);
    }
}
