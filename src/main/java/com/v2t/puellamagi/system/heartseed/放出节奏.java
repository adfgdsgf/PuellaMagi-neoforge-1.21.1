package com.v2t.puellamagi.system.heartseed;

import com.mojang.serialization.Codec;
import com.v2t.puellamagi.core.config.心之种配置;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;

/** 一轮可以有多发，每发再由星位分流。节奏只规定何时放出，实际份量来自供能。 */
public record 放出节奏(起手 触发, int 蓄积, boolean 持续, int 次数, int 间隔, boolean 循环,
                   boolean 随瞄, int 速度, int 射程, int 延迟, int 弹射, int 齐射, int 散角) {
    public 放出节奏(起手 触发,int 蓄积,boolean 持续,int 次数,int 间隔,boolean 循环,boolean 随瞄,int 速度,int 射程,int 延迟,int 弹射) {
        this(触发,蓄积,持续,次数,间隔,循环,随瞄,速度,射程,延迟,弹射,1,默认散角);
    }
    public 放出节奏(起手 触发,int 蓄积,boolean 持续,int 次数,int 间隔,boolean 循环,boolean 随瞄,int 速度,int 射程) {
        this(触发,蓄积,持续,次数,间隔,循环,随瞄,速度,射程,0,0);
    }
    public enum 起手 implements StringRepresentable {
        按下("press"), 松开("release"), 蓄满("full");
        private final String id;
        起手(String id) {this.id=id;}
        @Override public String getSerializedName() {return id;}
        public Component 名称() {return Component.translatable("burst.flow."+id);}
    }
    public static final int 单位=魔力弹道.凝聚时间;
    public static final int 最长延迟=100,最多弹射=8;
    public static final int 最短蓄积=5,默认散角=12,最大散角=60;
    public static final int 最大蓄积=30,最大次数=16,最大间隔=40,最低速度=50,最高速度=150,最短射程=25;
    public static final 放出节奏 默认=new 放出节奏(起手.按下,10,false,1,4,false,true,100,100);
    public static final Codec<放出节奏> 编码=RecordCodecBuilder.<放出节奏>create(i->i.group(
            StringRepresentable.fromEnum(起手::values).fieldOf("trigger").forGetter(放出节奏::触发),
            Codec.intRange(1,最大蓄积).xmap(v->Math.max(最短蓄积,v),v->v).fieldOf("charge").forGetter(放出节奏::蓄积),
            Codec.BOOL.fieldOf("beam").forGetter(放出节奏::持续),
            Codec.intRange(1,最大次数).fieldOf("count").forGetter(放出节奏::次数),
            Codec.intRange(单位,最大间隔).fieldOf("interval").forGetter(放出节奏::间隔),
            Codec.BOOL.fieldOf("repeat").forGetter(放出节奏::循环),
            Codec.BOOL.fieldOf("track").forGetter(放出节奏::随瞄),
            Codec.intRange(最低速度,最高速度).fieldOf("speed").forGetter(放出节奏::速度),
            Codec.intRange(最短射程,100).fieldOf("range").forGetter(放出节奏::射程),
            Codec.intRange(0,最长延迟).optionalFieldOf("delay",0).forGetter(放出节奏::延迟),
            Codec.intRange(0,最多弹射).optionalFieldOf("bounces",0).forGetter(放出节奏::弹射),
            // 保留旧方案的存档键与枚数。齐射所需份量始终由本次放出计算。
            Codec.intRange(1,放出阵列.最大分支).optionalFieldOf("split",1).forGetter(放出节奏::齐射),
            Codec.intRange(0,最大散角).optionalFieldOf("cone",默认散角).forGetter(放出节奏::散角)
    ).apply(i,放出节奏::new)).validate(v->v.触发==起手.松开 && (v.持续||v.循环) || v.持续 && (v.次数!=1||v.循环||v.弹射!=0)
            ?DataResult.error(()->"松手后不能继续引导，持续放出不能重复起手或弹射"):DataResult.success(v));

    // 切换形式时保留编辑值，未使用的参数不会进入弹道或结算。
    public boolean 能齐射() {return !持续 && !要蓄力();}
    public int 每道弹数() {return 能齐射()?齐射:1;}
    public double 射程比例() {return 射程/100.;}
    public double 弹速比例() {return 持续?1:速度/100.;}

    public double 实际射程() {
        return 可达距离(心之种配置.射程.get(),心之种配置.光束射程倍率.get());
    }
    double 可达距离(double 基础射程,double 光束倍率) {
        return 基础射程*(持续?光束倍率:1)*射程比例();
    }

    public boolean 要蓄力() {return 触发!=起手.按下;}
    public int 蓄力刻数() {return 要蓄力()?蓄积*单位:0;}
    public boolean 有间隔() {return !持续 && (次数>1 || 循环);}
    public int 首发刻数() {return 蓄力刻数()+延迟;}
    public boolean 即发单次() {return 首发刻数()==0 && !持续 && !有间隔();}
    public Component 说明() {
        var 文=触发.名称().copy();
        if(持续) 文.append(Component.translatable("burst.flow.beam_desc"));
        else if(每道弹数()>1) 文.append(Component.translatable("burst.flow.volley_desc",每道弹数(),次数));
        else 文.append(Component.translatable("burst.flow.pulse_desc",次数));
        if(循环) 文.append(Component.translatable("burst.flow.repeat_desc"));
        return 文;
    }
}
