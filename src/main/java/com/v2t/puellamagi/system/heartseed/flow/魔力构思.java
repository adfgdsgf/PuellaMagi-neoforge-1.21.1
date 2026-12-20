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
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** 作品保存作用、选取、输入和可选的相对布置。世界对象与施放坐标只在使用时解析。 */
public record 魔力构思(Optional<选择名单<对象>> 目标, 选择名单<来源> 控制, Optional<相对布置> 布置, 魔力造型 造型, 魔力作用 作用) {
    public 魔力构思(Optional<选择名单<对象>> 目标,选择名单<来源> 控制,Optional<相对布置> 布置,魔力造型 造型) {
        this(目标,控制,布置,造型,魔力作用.普通);
    }
    public 魔力构思(Optional<选择名单<对象>> 目标,选择名单<来源> 控制,Optional<相对布置> 布置) {
        this(目标,控制,布置,魔力造型.初始);
    }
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
    /** 每个输入只由一个来源授权。没有声明归属的输入一律不接管。 */
    public enum 来源 implements StringRepresentable {
        视线("look"),
        移动("motion",技能交互.拖动),
        手势("gesture",技能交互.左键按下,技能交互.左键松开),
        准星("aim",技能交互.中键按下),
        调距("range",技能交互.滚轮向前,技能交互.滚轮向后),
        停驻("park",技能交互.使用);

        private final String 键;
        private final Set<技能交互> 输入;
        来源(String 键,技能交互... 输入) {
            this.键=键;
            this.输入=Set.of(输入);
        }

        @Override public String getSerializedName() { return 键; }

        private static final Map<技能交互,来源> 归属=Arrays.stream(values())
                .flatMap(源->源.输入.stream().map(键->Map.entry(键,源)))
                .collect(java.util.stream.Collectors.toUnmodifiableMap(Map.Entry::getKey,Map.Entry::getValue));

        public Component 用法() {
            return Component.translatable("mana_design.keys."+键,Component.keybind(常量.技能修饰键标识)
                    .withStyle(net.minecraft.ChatFormatting.AQUA));
        }
    }

    public static final 魔力构思 空白=new 魔力构思(Optional.empty(),new 选择名单<来源>(false,Set.of()));
    public static final 魔力构思 引导预设=new 魔力构思(Optional.empty(),
            new 选择名单<>(false,Set.of(来源.视线,来源.手势,来源.准星,来源.调距,来源.停驻)));

    private static final Codec<来源> 来源编码=StringRepresentable.fromEnum(来源::values);
    // 原四项的排除模式也只对当时可见的来源生效。
    private static final Codec<选择名单<来源>> 控制编码=Codec.withAlternative(
            选择名单.按生效项编码(来源编码,来源.class),
            选择名单.编码(来源编码,来源.values()),
            旧->{
                if (!旧.排除()) return 旧;
                var 排除=EnumSet.complementOf(EnumSet.of(来源.视线,来源.移动,来源.手势,来源.准星));
                排除.addAll(旧.标记());
                return new 选择名单<>(true,排除);
            });

    public static final Codec<魔力构思> 编码=RecordCodecBuilder.create(i->i.group(
            选择名单.编码(StringRepresentable.fromEnum(对象::values),对象.values())
                    .optionalFieldOf("target").forGetter(魔力构思::目标),
            控制编码.fieldOf("control").forGetter(魔力构思::控制),
            相对布置.编码.optionalFieldOf("placement").forGetter(魔力构思::布置),
            魔力造型.编码.optionalFieldOf("shape",魔力造型.初始).forGetter(魔力构思::造型),
            魔力作用.编码.optionalFieldOf("effects",魔力作用.普通).forGetter(魔力构思::作用)).apply(i,魔力构思::new));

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

    public 魔力构思 采用(魔力作用 选择) {
        return 作用.equals(选择)?this:new 魔力构思(目标,控制,布置,造型,选择);
    }

    public static double 半径() { return 在场魔力团.半径; }

    public boolean 使用视线() { return 控制.允许(来源.视线); }

    /** 明确布置在空间里的作品只在落点成形。随行、视线引导以及未摆放的自由魔力保留移动过程。 */
    public boolean 定点布置() {
        return 布置.isPresent() && !跟随位置() && !跟随转身() && !使用视线();
    }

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

    public Component 说明() {
        var 文本=作用.摘要().copy().append("\n")
                .append(对象摘要().copy().withStyle(net.minecraft.ChatFormatting.GOLD)).append("\n")
                .append(来源摘要().copy().withStyle(net.minecraft.ChatFormatting.AQUA));
        if (布置.isPresent()) 文本.append("\n").append(布置摘要());
        var 操作=Component.empty();
        for (var 源:来源.values()) {
            if (!控制.允许(源) || 源.输入.isEmpty()) continue;
            if (!操作.getSiblings().isEmpty()) 操作.append(" ");
            操作.append(源.用法());
        }
        if (!操作.getSiblings().isEmpty()) 文本.append("\n").append(操作);
        return 文本;
    }

    public boolean 有效() {
        return !作用.各项().isEmpty() && 目标.map(名单->名单.有可用项(对象.values())).orElse(true)
                && 造型.适合构思() && (布置.isPresent() || 造型.equals(魔力造型.初始))
                && (!造型.沿面() || 布置.filter(相对布置::贴面).isPresent());
    }

    public boolean 接收(技能交互 操作) {
        var 所属=来源.归属.get(操作);
        return 所属!=null && 控制.允许(所属);
    }
}
