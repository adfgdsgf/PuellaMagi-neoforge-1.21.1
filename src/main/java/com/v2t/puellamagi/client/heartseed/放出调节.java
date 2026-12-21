package com.v2t.puellamagi.client.heartseed;

import com.v2t.puellamagi.system.heartseed.放出节奏;
import com.v2t.puellamagi.system.heartseed.放出节奏.起手;
import net.minecraft.network.chat.Component;
import java.util.Arrays;
import java.util.function.ToIntFunction;
import com.v2t.puellamagi.foundation.client.ui.数值编辑器.刻度;
import java.util.List;
import static com.v2t.puellamagi.system.heartseed.放出节奏.*;

/** 只有改变当前施放方式时才收起无关的控制项，星位编辑始终独立。 */
enum 放出调节 {
    时机("trigger"),
    蓄量("charge",最短蓄积,最大蓄积,20/单位,放出节奏::蓄积),
    形式("form"),
    发数("count",1,最大次数,1,放出节奏::次数),
    重复("loop"),
    节拍("gap",单位,最大间隔,20,放出节奏::间隔),
    等候("delay",0,最长延迟,20,放出节奏::延迟),
    朝向("aim"),
    齐射("volley",1,com.v2t.puellamagi.system.heartseed.放出阵列.最大分支,1,放出节奏::齐射),
    散角("cone",0,最大散角,1,放出节奏::散角),
    弹速("speed",最低速度,最高速度,1,放出节奏::速度),
    远近("range",最短射程,100,1,放出节奏::射程),
    反弹("bounce",0,最多弹射,1,放出节奏::弹射);

    private final String 键;
    final 刻度 范围;
    final ToIntFunction<放出节奏> 读取;
    boolean 数值() {return 范围!=null;}
    boolean 弹道项() {return this==散角 || this==弹速 || this==远近 || this==反弹;}

    放出调节(String 键) {this.键=键;范围=null;读取=null;}
    放出调节(String 键,int 下限,int 上限,int 每单位,ToIntFunction<放出节奏> 读) {
        this.键=键;
        范围=new 刻度(下限,上限,每单位);
        读取=读;
    }
    private static Component 文(String 键,Object... 参数) {
        return Component.translatable("burst.flow."+键,参数);
    }

    Component 名称() {return 文(键);}
    Component 提示(放出节奏 r) {
        if(this==远近) {
            var 距离=java.math.BigDecimal.valueOf(r.实际射程()).setScale(1,java.math.RoundingMode.HALF_UP).stripTrailingZeros();
            return 文(r.持续()?"beam_range.hint":"range.hint",距离.toPlainString());
        }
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
            case 重复 -> 文(r.循环()?"repeat":"once");
            case 朝向 -> 文(r.随瞄()?"track":"lock");
            default -> Component.literal(范围.显示(读取.applyAsInt(r)));
        };
    }

    Component 单位名() {
        return switch(this) {
            case 蓄量,节拍,等候 -> 文("unit_s");
            case 散角 -> Component.literal("°");
            case 齐射 -> 文("unit_bolts");
            case 弹速,远近 -> Component.literal("%");
            case 反弹,发数 -> 文("unit_count");
            default -> Component.empty();
        };
    }

    private boolean 显示(放出节奏 r) {
        return switch(this) {
            case 齐射 -> r.能齐射();
            case 散角 -> r.每道弹数()>1;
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

    放出节奏 重置(放出节奏 r) {
        return 修改(r,数值()?读取.applyAsInt(放出节奏.默认):0,true);
    }

    /** 数值行传绝对刻度，枚举行传切换方向。重置与日常编辑共用同一组约束。 */
    放出节奏 调整(放出节奏 r,int 值) {return 修改(r,值,false);}

    private 放出节奏 修改(放出节奏 r,int 值,boolean 复原) {
        var 触发=r.触发();
        boolean 持续=r.持续(),循环=r.循环(),随瞄=r.随瞄();
        switch(this) {
            case 时机 -> {
                var 选项=持续?List.of(起手.按下,起手.蓄满):List.of(起手.values());
                触发=复原?放出节奏.默认.触发():选项.get(Math.floorMod(选项.indexOf(触发)+值,选项.size()));
                if(触发==起手.松开) 循环=false;
            }
            case 形式 -> {
                持续=复原?放出节奏.默认.持续():!持续;
                if(持续) 循环=false;
            }
            case 重复 -> 循环=复原?放出节奏.默认.循环():!循环;
            case 朝向 -> 随瞄=复原?放出节奏.默认.随瞄():!随瞄;
        }
        return new 放出节奏(触发,this==蓄量?值:r.蓄积(),持续,持续?1:this==发数?值:r.次数(),
                this==节拍?值:r.间隔(),循环,随瞄,this==弹速?值:r.速度(),this==远近?值:r.射程(),
                this==等候?值:r.延迟(),持续?0:this==反弹?值:r.弹射(),this==齐射?值:r.齐射(),
                this==散角?值:r.散角());
    }
}
