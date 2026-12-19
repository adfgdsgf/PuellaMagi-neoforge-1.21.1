package com.v2t.puellamagi.system.heartseed.flow;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.v2t.puellamagi.foundation.geometry.相对布置;
import com.v2t.puellamagi.常量;
import com.v2t.puellamagi.foundation.input.技能交互;
import com.v2t.puellamagi.foundation.operation.选择名单;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/** 作品保存选取、输入和可选的相对布置。世界对象与施放坐标只在使用时解析。 */
public record 魔力构思(Optional<选择名单<对象>> 目标, 选择名单<来源> 控制, Optional<相对布置> 布置) {
    public 魔力构思(Optional<选择名单<对象>> 目标, 选择名单<来源> 控制) {
        this(目标,控制,Optional.empty());
    }

    public enum 对象 implements StringRepresentable {
        自身("self"), 生物("living"), 物品("item");
        private final String 键;
        对象(String 键) { this.键=键; }
        @Override public String getSerializedName() { return 键; }
        public static final Set<对象> 非自身=Set.copyOf(EnumSet.complementOf(EnumSet.of(自身)));
    }
    public enum 来源 implements StringRepresentable {
        视线("look"), 移动("motion"), 手势("gesture"), 准星("aim");
        private final String 键;
        来源(String 键) { this.键=键; }
        @Override public String getSerializedName() { return 键; }
    }

    public static final 魔力构思 默认=new 魔力构思(Optional.empty(),
            new 选择名单<>(false,Set.of(来源.视线,来源.手势,来源.准星)));
    public static final Codec<魔力构思> 编码=RecordCodecBuilder.create(i->i.group(
            选择名单.编码(StringRepresentable.fromEnum(对象::values),对象.values())
                    .optionalFieldOf("target").forGetter(魔力构思::目标),
            选择名单.编码(StringRepresentable.fromEnum(来源::values),来源.values())
                    .fieldOf("control").forGetter(魔力构思::控制),
            相对布置.编码.optionalFieldOf("placement").forGetter(魔力构思::布置)).apply(i,魔力构思::new));

    private static <E extends Enum<E> & StringRepresentable> Component 列出(选择名单<E> 规则,E[] 选项,String 空白键) {
        var 生效=Arrays.stream(选项).filter(规则::允许).toList();
        if(生效.isEmpty()) return Component.translatable("mana_design."+空白键);
        var 摘要=Component.empty();
        for (var 项:生效) {
            if(!摘要.getSiblings().isEmpty()) 摘要.append(" · ");
            摘要.append(Component.translatable("mana_design."+项.getSerializedName()));
        }
        return 摘要;
    }

    public Component 对象摘要() {
        return 目标.map(v->列出(v,对象.values(),"empty")).orElseGet(()->Component.translatable("mana_design.free"));
    }
    public Component 来源摘要() {return 列出(控制,来源.values(),"still");}

    public static double 半径() { return 在场魔力团.半径; }

    public boolean 使用视线() { return 控制.允许(来源.视线); }

    public boolean 跟随位置() {
        return 目标.isPresent() && 布置.map(相对布置::随位置).orElse(true);
    }

    public boolean 跟随转身() {
        return 目标.isPresent() && !使用视线() && 布置.map(相对布置::随方向).orElse(false);
    }

    public Component 布置摘要() {
        if (布置.isEmpty()) return Component.translatable("mana_layout.auto");
        var 位置=跟随位置() ? "follow" : "fixed";
        var 方向=使用视线() ? "look" : 跟随转身() ? "turn" : "initial";
        var 标签=Component.translatable("mana_layout."+位置).append(" · ").append(Component.translatable("mana_layout."+方向));
        if (布置.get().贴面()) 标签.append(" · ").append(Component.translatable("mana_layout.surface"));
        return 标签;
    }

    public static Component 停驻键() {
        return Component.keybind(常量.技能修饰键标识)
                .withStyle(net.minecraft.ChatFormatting.AQUA);
    }

    public Component 说明() {
        var 文本=Component.empty()
                .append(对象摘要().copy().withStyle(net.minecraft.ChatFormatting.GOLD)).append("\n")
                .append(来源摘要().copy().withStyle(net.minecraft.ChatFormatting.AQUA)).append("\n");
        if (布置.isPresent()) 文本.append(布置摘要()).append("\n");
        if (控制.允许(来源.移动)) 文本.append(Component.translatable("mana_design.keys.motion")).append(" ");
        if (控制.允许(来源.手势)) 文本.append(Component.translatable("mana_design.keys.gesture")).append(" ");
        if (控制.允许(来源.准星)) 文本.append(Component.translatable("mana_design.keys.aim")).append(" ");
        return 文本.append(Component.translatable("mana_design.keys.common",停驻键()));
    }

    public boolean 有效() {
        return 目标.map(名单->名单.有可用项(对象.values())).orElse(true);
    }

    public boolean 接收(技能交互 操作) {
        return switch(操作) {
            case 左键按下,左键松开 -> 控制.允许(来源.手势);
            case 中键按下 -> 控制.允许(来源.准星);
            case 拖动 -> 控制.允许(来源.移动);
            default -> true;
        };
    }
}
