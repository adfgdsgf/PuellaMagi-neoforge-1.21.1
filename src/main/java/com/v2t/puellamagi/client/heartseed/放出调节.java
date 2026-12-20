package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.放出节奏;
import com.v2t.puellamagi.system.heartseed.放出节奏.起手;
import net.minecraft.network.chat.Component;
import java.util.Arrays;
import java.util.List;
import static com.v2t.puellamagi.system.heartseed.放出节奏.*;

/** 只有改变当前施放方式时才收起无关的控制项，星位编辑始终独立。 */
enum 放出调节 {
    时机("trigger"), 蓄量("charge"), 形式("form"), 发数("count"), 重复("loop"),
    节拍("gap"), 等候("delay"), 朝向("aim"), 弹速("speed"), 远近("range"), 反弹("bounce");

    boolean 数值() {
        return switch(this) {
            case 蓄量,发数,节拍,等候,弹速,远近,反弹 -> true;
            default -> false;
        };
    }

    boolean 弹道项() {return this==弹速 || this==远近 || this==反弹;}
    private final String 键;

    放出调节(String 键) {this.键=键;}
    private static Component 文(String 键,Object... 参数) {
        return Component.translatable("burst.flow."+键,参数);
    }

    Component 名称() {return 文(键);}
    Component 提示(放出节奏 r) {
        if(this==时机) return 文(r.触发().getSerializedName()+".hint");
        if(this==蓄量 && r.持续()) return 文("beam_charge.hint");
        if(this==朝向 && !r.随瞄()) return 文("lock.hint");
        if(this==等候 && r.持续()) return 文("beam_delay.hint");
        if(this==发数 && r.要蓄力()) return 文("share.hint");
        return 文(键+".hint");
    }

    Component 值(放出节奏 r) {
        return switch(this) {
            case 时机 -> r.触发().名称();
            case 形式 -> 文(r.持续()?"beam":"pulse");
            case 蓄量 -> 秒(r.蓄力刻数());
            case 发数 -> 文("shots",r.次数());
            case 重复 -> 文(r.循环()?"repeat":"once");
            case 节拍 -> 秒(r.间隔());
            case 等候 -> 秒(r.延迟());
            case 反弹 -> 文("shots",r.弹射());
            case 朝向 -> 文(r.随瞄()?"track":"lock");
            case 弹速 -> Component.literal(r.速度()+"%");
            case 远近 -> Component.literal(r.射程()+"%");
        };
    }
    private static Component 秒(int 刻) {
        return 文("seconds",Float.toString(刻/20f));
    }
    private boolean 显示(放出节奏 r) {
        return switch(this) {
            case 蓄量 -> r.要蓄力();
            case 发数,弹速,反弹 -> !r.持续();
            case 形式 -> r.触发()!=起手.松开;
            case 重复 -> !r.持续() && r.触发()!=起手.松开;
            case 节拍 -> r.有间隔();
            case 朝向 -> !r.即发单次();
            default -> true;
        };
    }
    static List<放出调节> 列表(放出节奏 r) {
        return Arrays.stream(values()).filter(项->项.显示(r)).toList();
    }

    放出节奏 调整(放出节奏 r,int 步) {
        var 触发=r.触发();
        int 蓄积=r.蓄积(),次数=r.次数(),间隔=r.间隔(),速度=r.速度(),射程=r.射程();
        int 延迟=r.延迟(),弹射=r.弹射();
        boolean 持续=r.持续(),循环=r.循环(),随瞄=r.随瞄();
        switch(this) {
            case 时机 -> {
                var 选项=持续?List.of(起手.按下,起手.蓄满):List.of(起手.values());
                触发=选项.get(Math.floorMod(选项.indexOf(触发)+步,选项.size()));
                if(触发==起手.松开) 循环=false;
            }
            case 形式 -> {
                持续=!持续;
                if(持续) {次数=1;循环=false;弹射=0;}
            }
            case 蓄量 -> 蓄积=Math.clamp(蓄积+步,1,最大蓄积);
            case 发数 -> 次数=Math.clamp(次数+步,1,最大次数);
            case 重复 -> 循环=!循环;
            case 节拍 -> 间隔=Math.clamp(间隔+步,单位,最大间隔);
            case 等候 -> 延迟=Math.clamp(延迟+步,0,最长延迟);
            case 反弹 -> 弹射=Math.clamp(弹射+步,0,最多弹射);
            case 朝向 -> 随瞄=!随瞄;
            case 弹速 -> 速度=Math.clamp(速度+步*10,最低速度,最高速度);
            case 远近 -> 射程=Math.clamp(射程+步*5,最短射程,100);
        }
        return new 放出节奏(触发,蓄积,持续,次数,间隔,循环,随瞄,速度,射程,延迟,弹射);
    }
}
